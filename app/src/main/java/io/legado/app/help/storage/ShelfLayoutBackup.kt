package io.legado.app.help.storage

import android.net.Uri
import androidx.room.withTransaction
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookFolder
import io.legado.app.data.entities.BookFolderRef
import io.legado.app.help.book.isLocal
import io.legado.app.model.localBook.LocalBook
import io.legado.app.utils.GSON
import io.legado.app.utils.isContentScheme
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.io.File

/**
 * 书架布局导出 / 导入（本地书库定制的「文件夹」体系）。
 *
 * 定制版早就不走 BookGroup 位掩码分组了，书架的真实结构是：
 * - [BookFolder]      `book_folders`      文件夹树（id / parentId / name / sortOrder / cover）
 * - [BookFolderRef]   `book_folder_refs`  书与文件夹的多对多归属
 * - [Book]            `books`             书籍元数据（bookUrl 是关联主键）
 *
 * 本对象把这三张表打包成一个 JSON，用于「彻底清数据、卸载重装」后把整理好的
 * 书库原样拉回。不搬书文件本身（本地 txt / 封面仍在原 SD 卡路径，卸载不删），
 * 只恢复「书架的布局 + 书在哪个文件夹里」。
 *
 * 导入策略：整表覆盖 book_folders（外键 CASCADE 会清掉旧 refs），再写入 refs 与 books。
 * 保留导出时的原始 id / parentId，因此文件夹层级、顺序、默认文件夹（已读 / 网络源）都能原样还原。
 */
object ShelfLayoutBackup {

    private const val TAG = "ShelfLayoutBackup"
    private const val JSON_VERSION = 1

    /** 导出的 JSON 根结构。字段可空以兼容 Gson 反序列化时缺字段注入 null。 */
    private data class ShelfLayout(
        val version: Int = JSON_VERSION,
        val exportedAt: Long = System.currentTimeMillis(),
        val folderCount: Int = 0,
        val refCount: Int = 0,
        val bookCount: Int = 0,
        val folders: List<BookFolder>? = emptyList(),
        val refs: List<BookFolderRef>? = emptyList(),
        val books: List<Book>? = emptyList(),
    )

    /**
     * 导出书架布局到 [uri]。必须在 IO 调度器调用。
     */
    suspend fun exportToUri(uri: Uri) = withContext(IO) {
        val folders = appDb.bookFolderDao.all()
        val refs = appDb.bookFolderDao.allRefs().map { BookFolderRef(it.bookUrl, it.folderId) }
        val books = appDb.bookDao.all
        val layout = ShelfLayout(
            folderCount = folders.size,
            refCount = refs.size,
            bookCount = books.size,
            folders = folders,
            refs = refs,
            books = books,
        )
        val json = GSON.toJson(layout)
        writeText(uri, json)
        AppLog.put(
            "$TAG 导出书架布局完成：${folders.size} 个文件夹 / ${refs.size} 条归属 / ${books.size} 本书"
        )
    }

    /**
     * 从 [uri] 导入书架布局。必须在 IO 调度器调用。
     *
     * 顺序很重要：先清空 book_folders（CASCADE 清 refs），再按原 id 插回文件夹，
     * 最后才写 refs —— 否则外键约束会拒绝指向尚不存在的 folderId。
     */
    suspend fun importFromUri(uri: Uri) = withContext(IO) {
        val json = readText(uri)
        require(json.isNotBlank()) { "文件为空" }
        val layout = runCatching { GSON.fromJson(json, ShelfLayout::class.java) }
            .getOrNull()
            ?: throw IllegalArgumentException("不是有效的书架布局文件")

        val folders = layout.folders.orEmpty()
        val refs = layout.refs.orEmpty()
        val books = layout.books.orEmpty()
        require(folders.isNotEmpty() || refs.isNotEmpty() || books.isNotEmpty()) {
            "文件里没有书架数据"
        }

        // 本地书若封面路径为空，交回统一的封面路径计算，避免自定义封面库路径丢失。
        books.filter { it.isLocal }.forEach { book ->
            if (book.coverUrl.isNullOrBlank()) {
                book.coverUrl = LocalBook.getCoverPath(book)
            }
        }

        appDb.withTransaction {
            // 1) 清空文件夹（外键 CASCADE 连带清空 book_folder_refs）
            appDb.bookFolderDao.deleteAll()
            // 2) 按原 id / parentId 插回文件夹树
            if (folders.isNotEmpty()) {
                appDb.bookFolderDao.insertAll(folders)
            }
            // 3) 恢复书↔文件夹归属
            if (refs.isNotEmpty()) {
                appDb.bookFolderDao.addRefs(refs)
            }
            // 4) upsert 书籍元数据（bookDao.insert 对已存在主键是 REPLACE）
            if (books.isNotEmpty()) {
                appDb.bookDao.insert(*books.toTypedArray())
            }
        }
        AppLog.put(
            "$TAG 导入书架布局完成：${folders.size} 个文件夹 / ${refs.size} 条归属 / ${books.size} 本书"
        )
    }

    private fun writeText(uri: Uri, text: String) {
        if (uri.isContentScheme()) {
            appCtx.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            } ?: error("无法打开目标文件输出流")
        } else {
            val file = File(uri.path ?: error("目标路径为空"))
            file.parentFile?.mkdirs()
            file.writeText(text, Charsets.UTF_8)
        }
    }

    private fun readText(uri: Uri): String {
        return if (uri.isContentScheme()) {
            appCtx.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            } ?: error("无法打开文件输入流")
        } else {
            File(uri.path ?: error("文件路径为空")).readText(Charsets.UTF_8)
        }
    }
}
