@file:Suppress("unused")

package io.legado.app.utils

import android.icu.text.CollationKey
import android.icu.text.Collator
import android.icu.util.ULocale
import android.net.Uri
import android.text.Editable
import androidx.core.net.toUri
import io.legado.app.constant.AppPattern
import io.legado.app.constant.AppPattern.dataUriRegex
import java.io.File
import java.lang.Character.codePointCount
import java.lang.Character.offsetByCodePoints
import java.net.InetAddress


fun String?.safeTrim() = if (this.isNullOrBlank()) null else this.trim()

fun String?.isContentScheme(): Boolean = this?.startsWith("content://") == true

fun String.toEditable(): Editable = Editable.Factory.getInstance().newEditable(this)

fun String.parseToUri(): Uri {
    return if (isUri()) this.toUri() else {
        Uri.fromFile(File(this))
    }
}

fun String?.isUri(): Boolean {
    this ?: return false
    return this.startsWith("file://", true) || isContentScheme()
}

fun String?.isAbsUrl() =
    this?.let {
        it.startsWith("http://", true) || it.startsWith("https://", true)
    } ?: false

fun String?.isDataUrl() =
    this?.let {
        dataUriRegex.matches(it)
    } ?: false

fun String?.isJson(): Boolean =
    this?.run {
        val str = this.trim()
        when {
            str.startsWith("{") && str.endsWith("}") -> true
            str.startsWith("[") && str.endsWith("]") -> true
            else -> false
        }
    } ?: false

fun String?.isJsonObject(): Boolean =
    this?.run {
        val str = this.trim()
        str.startsWith("{") && str.endsWith("}")
    } ?: false

fun String?.isJsonArray(): Boolean =
    this?.run {
        val str = this.trim()
        str.startsWith("[") && str.endsWith("]")
    } ?: false

fun String?.isXml(): Boolean =
    this?.run {
        val str = this.trim()
        str.startsWith("<") && str.endsWith(">")
    } ?: false

fun String?.isTrue(nullIsTrue: Boolean = false): Boolean {
    if (this.isNullOrBlank() || this == "null") {
        return nullIsTrue
    }
    return !this.trim().matches("(?i)^(?:false|no|not|0|0.0)$".toRegex())
}

fun String.isHex(): Boolean {
    return all {c ->
        c in '0'..'9' || c in 'A'..'F' || c in 'a'..'f'
    }
}

fun String.splitNotBlank(vararg delimiter: String, limit: Int = 0): Array<String> = run {
    this.split(*delimiter, limit = limit).map { it.trim() }.filterNot { it.isBlank() }
        .toTypedArray()
}

fun String.splitNotBlank(regex: Regex, limit: Int = 0): Array<String> = run {
    this.split(regex, limit).map { it.trim() }.filterNot { it.isBlank() }.toTypedArray()
}

/**
 * 复用的中文 Collator（minSdk 26，ICU 一定可用）。
 *
 * 构造一个 RuleBasedCollator 要解析整套汉字排序规则，代价是微秒到几十微秒级，
 * 而且对象本身不小。而 [cnCompare] 处在排序热路径上：书架 1495 本书按书名排一次
 * 就是约 1.5 万次比较——原实现每次比较都 `Collator.getInstance()` 一遍，
 * 单次排序会新建上万个 Collator（合计数百 MB 垃圾）。现场证据：
 * 翻页时 4 个协程线程同时停在 cnCompare，进程 RSS 1.1GB，累计 GC 354s，
 * 主线程最终因等 GC 被判 ANR（Waited 5002ms for MotionEvent）。
 *
 * Collator 不是线程安全的，而排序并发跑在 Dispatchers.Default 的多个线程上，
 * 所以这里一线程一份，既不共享状态也不重复构造。
 */
private val cnCollatorHolder = object : ThreadLocal<Collator>() {
    override fun initialValue(): Collator = Collator.getInstance(ULocale.SIMPLIFIED_CHINESE)
}

fun cnCollator(): Collator = cnCollatorHolder.get()!!

fun String.cnCompare(other: String): Int = cnCollator().compare(this, other)

/**
 * 按中文规则排序，但先把排序键算一遍再用键比较。
 *
 * 与 `sortedWith { a, b -> a.cnCompare(b) }` 结果一致（同一个 Collator 派生键），
 * 区别是 ICU 只在建键时走 [size] 次，比较阶段退化成字节数组比较，不再进 ICU。
 * 同名文本只建一次键。
 */
fun <T> List<T>.sortedByCnKey(
    descending: Boolean = false,
    selector: (T) -> String?,
): List<T> {
    if (size < 2) return toList()
    val collator = cnCollator()
    val keyCache = HashMap<String, CollationKey>(size.coerceAtMost(4096))
    val decorated = ArrayList<Pair<CollationKey, T>>(size)
    for (item in this) {
        val text = selector(item) ?: ""
        val key = keyCache[text] ?: collator.getCollationKey(text).also { keyCache[text] = it }
        decorated.add(key to item)
    }
    val byKey = Comparator<Pair<CollationKey, T>> { a, b -> a.first.compareTo(b.first) }
    decorated.sortWith(if (descending) byKey.reversed() else byKey)
    return decorated.map { it.second }
}

/**
 * 字符串所占内存大小
 */
fun String?.memorySize(): Int {
    this ?: return 0
    return 40 + 2 * length
}

/**
 * 是否中文
 */
fun String.isChinese(): Boolean {
    return chineseCharRegex.containsMatchIn(this)
}

private val chineseCharRegex = Regex("[\u4e00-\u9fa5]")

/**
 * 将字符串拆分为单个字符,包含emoji
 */
fun CharSequence.toStringArray(): Array<String> {
    var codePointIndex = 0
    return try {
        Array(codePointCount(this, 0, length)) {
            val start = codePointIndex
            codePointIndex = offsetByCodePoints(this, start, 1)
            substring(start, codePointIndex)
        }
    } catch (e: Exception) {
        split("").toTypedArray()
    }
}

fun String.escapeRegex(): String {
    return replace(AppPattern.regexCharRegex, "\\\\$0")
}

fun String.encodeURI(): String {
    val builder = StringBuilder(length)
    for (c in this) {
        if (c.code < 128 && encodeQuerySafeChars[c.code]) {
            builder.append(c)
        } else {
            val bytes = c.toString().toByteArray(Charsets.UTF_8)
            for (b in bytes) {
                val v = b.toInt() and 0xFF
                builder.append('%')
                builder.append(ENCODE_HEX_UPPER[v ushr 4])
                builder.append(ENCODE_HEX_UPPER[v and 0x0F])
            }
        }
    }
    return builder.toString()
}

private const val ENCODE_HEX_UPPER = "0123456789ABCDEF"

private val encodeQuerySafeChars: BooleanArray = BooleanArray(128).apply {
    for (c in "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_.-~!$&'()*+,;=:@/?") {
        this[c.code] = true
    }
}

fun String.normalizeFileName(): String {
    return replace(AppPattern.fileNameRegex2, "_")
}

/**
 * 将字符串加上转义,方便传递字符串到浏览器
 */
fun String.escapeForJs(): String {
    return this.replace("\\", "\\\\")
        .replace("\"", "\\\"").replace("'", "\\'")
        .replace("\n", "\\n").replace("\r", "\\r")
        .replace("\t", "\\t")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")
}

/**
 * 将ip字符串转为InetAddress
 */
fun String.parseIpsFromString(): List<InetAddress>? =
    split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { it.runCatching { InetAddress.getByName(this) }.getOrNull() }
        .takeIf { it.isNotEmpty() }


fun String.quoteReplacementJs(): String {
    if (!this.contains('\\')) {
        return this
    }
    val sb = StringBuilder()
    for (c in this) {
        if (c == '\\') {
            sb.append("\\\\")
        } else {
            sb.append(c)
        }
    }
    return sb.toString()
}