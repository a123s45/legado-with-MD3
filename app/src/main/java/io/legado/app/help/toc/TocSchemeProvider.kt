package io.legado.app.help.toc

import android.content.Context
import com.google.gson.reflect.TypeToken
import io.legado.app.data.entities.Book
import io.legado.app.model.localBook.LocalBook
import io.legado.app.utils.GSON
import splitties.init.appCtx
import kotlin.math.abs

/**
 * 本地书库定制：章节方案（TocScheme）可插拔接口。
 *
 * 设计约束：
 * - 规则存 Book.variable / variableMap，零 Room 迁移。
 * - 应用方案只设置 book.tocUrl（TextFile 检测到非空即直接使用，不走自动选型），
 *   不修改 TextFile.kt，避免与上游合并冲突。
 * - 误报防护（编号连续率 / 行长 / 长度稳定）在代码里做，JSON 表达不了。
 * - 规则锁定靠「标记 + 时间基线」实现，见 lockRule()。
 */
data class SchemeGuards(
    val minNumConsecutiveRatio: Float = 0.6f,
    val maxAvgLineLen: Int = 45,
    val minLenStableRatio: Float = 0.5f,
)

data class TocScheme(
    val id: String = "",
    val name: String = "",
    val rule: String = "",
    val enabled: Boolean = true,
    val scope: String = "global",
    val splitLongChapter: Boolean = false,
    val guards: SchemeGuards? = null,
    val source: String = "preset",
    val version: String = "1",
    val pushedAt: Long = 0L,
    val sampleTitles: List<String> = emptyList(),
)

data class GuardResult(
    val passed: Boolean,
    val reason: String = "",
    val numConsecutiveRatio: Float = 0f,
    val avgLineLen: Int = 0,
    val lenStableRatio: Float = 0f,
)

data class ApplyResult(
    val success: Boolean,
    val message: String = "",
)

object TocSchemeProvider {

    private const val KEY_SCHEMES = "_tocSchemes"
    private const val KEY_ACTIVE = "_tocActiveScheme"
    private const val KEY_LOCKED = "_tocRuleLocked"
    private const val KEY_LOCK_MTIME = "_tocLockMtime"
    private const val PREFS_NAME = "toc_schemes"
    private const val PREF_GLOBAL = "global_schemes_json"
    private const val FILE_NAME = "schemes.json"

    private val prefs by lazy { appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    /** 取某本书可用方案：全局推送 + 书籍专属，按 id 去重 */
    fun schemesFor(book: Book): List<TocScheme> {
        val global = parseSchemes(prefs.getString(PREF_GLOBAL, null))
        val local = parseSchemes(book.variableMap[KEY_SCHEMES])
        return (global + local)
            .mapNotNull(::sanitize)
            .distinctBy { it.id }
            .filter { it.enabled }
    }

    /** 当前生效方案 id（存书内，零迁移） */
    fun activeSchemeId(book: Book): String? = book.variableMap[KEY_ACTIVE]

    /** 规则是否处于锁定状态（锁定后不受文件 mtime 变化影响） */
    fun isLocked(book: Book): Boolean = book.variableMap[KEY_LOCKED] == "1"

    /** 接收推送：JSON 存全局 SharedPreferences，下一本书打开即生效 */
    fun receivePush(json: String): Int {
        val schemes = parseSchemes(json).mapNotNull(::sanitize)
        prefs.edit().putString(PREF_GLOBAL, GSON.toJson(schemes)).apply()
        return schemes.size
    }

    /** 从 App filesDir/schemes.json 导入（本地文件通道） */
    fun importFromFile(): Int {
        val file = java.io.File(appCtx.filesDir, FILE_NAME)
        if (!file.exists()) return 0
        return receivePush(file.readText(Charsets.UTF_8))
    }

    /** 把推送 JSON 写到 filesDir，供 App 下次启动 importFromFile 读取 */
    fun writeSchemesFile(json: String): String {
        val file = java.io.File(appCtx.filesDir, FILE_NAME)
        file.writeText(json, Charsets.UTF_8)
        return file.absolutePath
    }

    /**
     * 应用方案到书：先跑 guard（若提供样本），通过后写 book.tocUrl 与 splitLongChapter。
     * 调用方负责 bookDao.update(book) 与清章节缓存。
     */
    fun applyScheme(book: Book, scheme: TocScheme, sampleContent: String? = null): ApplyResult {
        if (scheme.rule.isBlank()) return ApplyResult(false, "规则为空")
        scheme.guards?.let {
            if (sampleContent.isNullOrBlank()) {
                return ApplyResult(false, "该方案启用了误报防护，必须提供样本内容")
            }
            val result = validateGuards(scheme, sampleContent)
            if (!result.passed) return ApplyResult(false, "误报防护未通过：${result.reason}")
        }
        book.tocUrl = scheme.rule
        book.setSplitLongChapter(scheme.splitLongChapter)
        book.variableMap[KEY_ACTIVE] = scheme.id
        lockRule(book)
        return ApplyResult(true, "已应用方案：${scheme.name}")
    }

    /**
     * 规则锁定。
     *
     * TextFile.getChapterList() 的逻辑是 `if (book.tocUrl.isBlank() || modified)` 就重新自动选型，
     * 其中 modified = book.isLocalModified()，即 文件 mtime > latestChapterTime。
     * 所以这里把 latestChapterTime 推到当前文件 mtime，让 modified 判定为 false，
     * 锁定规则就不会被自动选型覆盖。
     *
     * 不改 TextFile.kt 一行代码。
     */
    fun lockRule(book: Book) {
        val mtime = LocalBook.getLastModified(book).getOrDefault(0L)
        book.latestChapterTime = maxOf(book.latestChapterTime, mtime)
        book.variableMap[KEY_LOCKED] = "1"
        book.variableMap[KEY_LOCK_MTIME] = mtime.toString()
        syncVariable(book)
    }

    /**
     * 解除锁定：清空 tocUrl，让 TextFile 回到自动选型。
     * 调用方负责 bookDao.update(book) 与清章节缓存。
     */
    fun unlockRule(book: Book) {
        book.tocUrl = ""
        book.variableMap.remove(KEY_ACTIVE)
        book.variableMap.remove(KEY_LOCKED)
        book.variableMap.remove(KEY_LOCK_MTIME)
        syncVariable(book)
    }

    /** 文件被重新整理过（mtime 变了），锁定基线需要刷新，否则下次打开会被自动选型覆盖 */
    fun refreshLockIfNeeded(book: Book): Boolean {
        if (!isLocked(book)) return false
        val current = LocalBook.getLastModified(book).getOrDefault(0L)
        val baseline = book.variableMap[KEY_LOCK_MTIME]?.toLongOrNull() ?: 0L
        if (current <= baseline) return false
        book.latestChapterTime = maxOf(book.latestChapterTime, current)
        book.variableMap[KEY_LOCK_MTIME] = current.toString()
        syncVariable(book)
        return true
    }

    /** 把 variableMap 序列化回 book.variable（variableMap 是 lazy 委托，改动不会自动回写） */
    fun syncVariable(book: Book) {
        book.variable = GSON.toJson(book.variableMap)
    }

    /**
     * 误报防护：编号连续率 + 平均行长 + 长度稳定率。
     * 核心判据是编号连续——正文误报的编号乱跳，真章节编号递增。
     */
    fun validateGuards(scheme: TocScheme, content: String): GuardResult {
        val guard = scheme.guards ?: return GuardResult(true)
        val pattern = try {
            Regex(scheme.rule, RegexOption.MULTILINE)
        } catch (e: Exception) {
            return GuardResult(false, "正则语法错误：${e.message}")
        }
        val lines = pattern.findAll(content).map { it.value }.toList()
        if (lines.size < 3) return GuardResult(false, "命中数 ${lines.size} < 3，样本不足")

        val nums = lines.mapNotNull { line -> extractChapterNum(line) }
        if (nums.size < 3) return GuardResult(false, "无法提取章节编号")
        var increasing = 0
        for (i in 1 until nums.size) {
            if (nums[i] > nums[i - 1]) increasing++
        }
        val ratio = increasing.toFloat() / (nums.size - 1)
        val lens = lines.map { it.length }
        val avg = lens.average().toInt()
        val stable = if (avg == 0) 0f
        else lens.count { abs(it - avg) <= avg * 0.5 }.toFloat() / lens.size

        val ok = ratio >= guard.minNumConsecutiveRatio &&
            avg <= guard.maxAvgLineLen &&
            stable >= guard.minLenStableRatio

        val reason = buildString {
            if (ratio < guard.minNumConsecutiveRatio) append("编号连续率 $ratio < ${guard.minNumConsecutiveRatio}; ")
            if (avg > guard.maxAvgLineLen) append("平均行长 $avg > ${guard.maxAvgLineLen}; ")
            if (stable < guard.minLenStableRatio) append("长度稳定率 $stable < ${guard.minLenStableRatio}; ")
        }.trim()

        return GuardResult(ok, reason, ratio, avg, stable)
    }

    /** 提取章节编号：优先取「第/第X章」结构里的数字，避免前缀里的年份等干扰 */
    private fun extractChapterNum(line: String): Int? {
        val cnChars = "0-9〇零一二两三四五六七八九十百千万廿卅卌壹贰叁肆伍陆柒捌玖拾佰仟"
        // 优先：第 <num> 章/回/话/部/节
        val anchored = Regex("第\\s*([$cnChars]{1,8})\\s*[章回话部节]")
            .find(line)?.groupValues?.getOrNull(1)
        val raw = anchored ?: Regex("[$cnChars]{1,8}").find(line)?.value
        return raw?.let { cnToInt(it) }?.takeIf { it > 0 }
    }

    private fun parseSchemes(json: String?): List<TocScheme> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val type = object : TypeToken<List<TocScheme>>() {}.type
            (GSON.fromJson<List<TocScheme>>(json, type) ?: emptyList())
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun sanitize(s: TocScheme): TocScheme? {
        if (s.rule.isBlank()) return null
        return s.copy(
            id = s.id.ifBlank { "rule_${s.rule.hashCode()}" },
            name = s.name.ifBlank { "未命名方案" },
            version = s.version.ifBlank { "1" },
        )
    }

    /** 中文数字转整数，支持廿/卅/卌 与大写数字 */
    private fun cnToInt(s: String): Int {
        val digitMap = mapOf(
            '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
            '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
            '壹' to 1, '贰' to 2, '叁' to 3, '肆' to 4, '伍' to 5,
            '陆' to 6, '柒' to 7, '捌' to 8, '玖' to 9,
        )
        if (s.all { it.isDigit() }) return s.toIntOrNull() ?: 0
        var total = 0
        var section = 0
        var number = 0
        var seen = false
        for (ch in s) {
            when (ch) {
                '十', '拾' -> {
                    section += (if (number == 0) 1 else number) * 10
                    number = 0
                    seen = true
                }
                '廿' -> {
                    section += 20
                    number = 0
                    seen = true
                }
                '卅' -> {
                    section += 30
                    number = 0
                    seen = true
                }
                '卌' -> {
                    section += 40
                    number = 0
                    seen = true
                }
                '百', '佰' -> {
                    section += (if (number == 0) 1 else number) * 100
                    number = 0
                    seen = true
                }
                '千', '仟' -> {
                    section += (if (number == 0) 1 else number) * 1000
                    number = 0
                    seen = true
                }
                '万' -> {
                    total += (section + number) * 10000
                    section = 0
                    number = 0
                    seen = true
                }
                else -> digitMap[ch]?.let {
                    number = it
                    seen = true
                }
            }
        }
        return if (seen) total + section + number else 0
    }
}
