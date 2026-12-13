package io.legado.app.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 用户自选封面（相册图）的落盘：限边长 + 重编码，存到 `externalFiles/covers`。
 *
 * 为什么不直接存 `content://`：
 *  - 相册原图动辄 4000×6000、十几 MB。每次画封面都要让 ContentResolver 把原图重新读一遍
 *    再按控件尺寸采样，文件夹一多，进一次书架就是几十次大文件 IO。
 *  - `GetContent` 给的临时读权限在进程重启后可能失效，封面会变成空白。
 *  - 原图直接 `readBytes()` 进内存，选一张 50MB 的图就是 50MB 的字节数组，容易 OOM。
 *
 * 这里只保留长边 1440px：书架网格、文件夹拼贴、详情页封面都在 1000px 以内，
 * 4x 屏的详情页封面也才 800px 上下，1440 足够清晰，体积通常降到 200~400KB。
 *
 * 落盘目录是应用私有外部目录（Android/data/…/files/covers），系统相册不会扫描，
 * 不会在相册里冒出一堆小图。
 */
object CoverImageStore {

    private const val MAX_EDGE = 1440
    private const val JPEG_QUALITY = 90

    /**
     * 把相册选中的图片压成封面文件，返回私有目录里的绝对路径；失败返回 null。
     *
     * 调用方应把返回值写进 `BookFolder.cover` / `BookSeries.cover`，不要再存 content URI。
     */
    suspend fun saveFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            // SVG 是矢量图，没有"压缩"一说，原样存（限 2MB，防止异常大文件）
            if (resolver.getType(uri)?.contains("svg", ignoreCase = true) == true) {
                return@runCatching saveRaw(context, uri, "svg")
            }
            encodeToCovers(
                context = context,
                mimeType = resolver.getType(uri).orEmpty(),
                openStream = { resolver.openInputStream(uri) },
            )
        }.getOrNull()
    }

    /**
     * 已经在磁盘上的图片（封面图集里的图）压成封面文件。
     *
     * 「换封面 → 选图集图片」原本是 `File.copyTo` 原样搬运：图集里放的是 4000×6000 的原图，
     * 搬出来当封面的还是 4000×6000 十几 MB，书架每画一次就读一遍。这里和相册选图共用同一套限边。
     */
    suspend fun saveFromPath(context: Context, sourcePath: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val source = File(sourcePath)
                if (!source.isFile || source.length() == 0L) return@runCatching null
                val extension = source.extension.lowercase()
                if (extension == "svg") return@runCatching saveRawPath(context, source, "svg")
                encodeToCovers(
                    context = context,
                    mimeType = when (extension) {
                        "png" -> "image/png"
                        "webp" -> "image/webp"
                        else -> "image/jpeg"
                    },
                    openStream = { FileInputStream(source) },
                )
            }.getOrNull()
        }

    /** 相册选图与图集选图共用的编码链路：限边长 → 按 EXIF 转正 → 重编码 → 按内容 MD5 落盘。 */
    private fun encodeToCovers(
        context: Context,
        mimeType: String,
        openStream: () -> InputStream?,
    ): String? {
        // 1. 只读尺寸，先算采样率，避免整张原图进内存
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val srcWidth = bounds.outWidth
        val srcHeight = bounds.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) return null

        // 2. 采样解码（长边约 1.5×MAX_EDGE，再精确缩一次）
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(srcWidth, srcHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = openStream()?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null

        // 3. 先精确缩到长边 MAX_EDGE（缩小后再转方向，峰值内存只有一份小图）
        val scaled = scaleToMaxEdge(decoded)

        // 4. 相册图常带 EXIF 方向，不转的话封面会躺倒
        val oriented = applyExifRotation(scaled, openStream)

        // 只有本来就带透明的 PNG/WebP 才用 PNG 存，避免把照片压成十倍大的 PNG
        val keepAlpha = oriented.hasAlpha() &&
            (mimeType.contains("png", true) || mimeType.contains("webp", true))
        val format = if (keepAlpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val extension = if (keepAlpha) "png" else "jpg"

        val bytes = try {
            ByteArrayOutputStream().use { out ->
                oriented.compress(format, JPEG_QUALITY, out)
                out.toByteArray()
            }
        } finally {
            // createBitmap / createScaledBitmap 在尺寸不变时会返回原对象，去重后再回收
            listOf(decoded, scaled, oriented).distinct().forEach { it.recycle() }
        }
        if (bytes.isEmpty()) return null
        return writeCoverBytes(context, bytes, extension)
    }

    private fun writeCoverBytes(context: Context, bytes: ByteArray, extension: String): String {
        // 内容 MD5 命名：同一张图重复设置不会堆文件
        val fileName = MD5Utils.md5Encode(ByteArrayInputStream(bytes)) + ".$extension"
        val file = FileUtils.createFileIfNotExist(context.externalFiles, "covers", fileName)
        FileOutputStream(file).use { it.write(bytes) }
        return file.absolutePath
    }

    /** SVG 等无法用 BitmapFactory 处理的图：原样复制（限 2MB）。 */
    private fun saveRaw(context: Context, uri: Uri, extension: String): String? {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return null
        if (bytes.isEmpty() || bytes.size > 2 * 1024 * 1024) return null
        return writeCoverBytes(context, bytes, extension)
    }

    /** 磁盘上的 SVG：原样复制（限 2MB）。 */
    private fun saveRawPath(context: Context, source: File, extension: String): String? {
        if (source.length() > 2 * 1024 * 1024) return null
        val bytes = runCatching { source.readBytes() }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        return writeCoverBytes(context, bytes, extension)
    }

    /**
     * 存量封面「瘦身」：把 `covers` 目录里长边超过 [targetEdge] 的 jpg 原地重压一次。
     *
     * 老版本「换封面」是原样复制原图，用户几十张高清图塞进去之后书架又卡又吃内存；
     * 这里一次性把它们压回 [MAX_EDGE]。只处理 jpg（本地书提取的封面一律 .jpg，
     * 重压不会丢透明通道），png/webp/svg 直接跳过。先写临时文件再改名，
     * 中途杀进程最多少压一张，不会出现半截封面。
     *
     * @return 实际被压小的文件数
     */
    suspend fun shrinkExistingCovers(
        context: Context,
        targetEdge: Int = MAX_EDGE,
        onProgress: suspend (done: Int, total: Int, shrunk: Int) -> Unit = { _, _, _ -> },
    ): Int = withContext(Dispatchers.IO) {
        val dir = File(context.externalFiles, "covers")
        val files = dir.listFiles { f -> f.isFile && f.extension.equals("jpg", true) }
            ?.sortedByDescending { it.length() }
            ?: return@withContext 0
        var shrunk = 0
        files.forEachIndexed { index, file ->
            runCatching { if (rewriteCoverSmaller(file, targetEdge)) shrunk++ }
            onProgress(index + 1, files.size, shrunk)
        }
        shrunk
    }

    private fun rewriteCoverSmaller(file: File, targetEdge: Int): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val srcWidth = bounds.outWidth
        val srcHeight = bounds.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) return false
        if (max(srcWidth, srcHeight) <= targetEdge) return false

        var sample = 1
        val limit = targetEdge * 3 / 2
        while (srcWidth / sample > limit || srcHeight / sample > limit) sample *= 2
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return false

        val longest = max(decoded.width, decoded.height)
        val scaled = if (longest <= targetEdge) decoded else {
            val ratio = targetEdge.toFloat() / longest
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * ratio).roundToInt().coerceAtLeast(1),
                (decoded.height * ratio).roundToInt().coerceAtLeast(1),
                true,
            )
        }

        val tmp = File(file.parentFile, file.name + "." + System.nanoTime() + ".tmp")
        val written = runCatching {
            FileOutputStream(tmp).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            tmp.length() in 1L until file.length()
        }.getOrDefault(false)
        // createScaledBitmap 尺寸不变时会返回原对象，去重后再回收
        listOf(decoded, scaled).distinct().forEach { it.recycle() }
        if (!written) {
            tmp.delete()
            return false
        }
        // rename 在 Android 的 ext4/f2fs 上覆盖已有文件是原子的；失败就保留原图，绝不删数据
        return if (tmp.renameTo(file)) {
            true
        } else {
            tmp.delete()
            false
        }
    }

    /** 解码尺寸控制在长边 1.5×MAX_EDGE 附近，既不会 OOM，也不必解两次全图。 */
    private fun sampleSizeFor(width: Int, height: Int): Int {
        val limit = MAX_EDGE * 3 / 2
        var sample = 1
        while (width / sample > limit || height / sample > limit) {
            sample *= 2
        }
        return sample
    }

    private fun applyExifRotation(
        src: Bitmap,
        openStream: () -> InputStream?,
    ): Bitmap {
        val orientation = runCatching {
            openStream()?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }

            else -> return src
        }
        return runCatching {
            Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        }.getOrDefault(src)
    }

    private fun scaleToMaxEdge(src: Bitmap): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= MAX_EDGE) return src
        val ratio = MAX_EDGE.toFloat() / longest
        val width = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return runCatching { Bitmap.createScaledBitmap(src, width, height, true) }
            .getOrDefault(src)
    }
}
