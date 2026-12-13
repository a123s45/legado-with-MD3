package io.legado.app.help.source

import android.content.Context
import io.legado.app.data.entities.RssSource
import io.legado.app.help.http.decompressed
import io.legado.app.help.http.newCallResponseBody
import io.legado.app.help.http.okHttpClient
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 一个订阅源条目（指向一份 RssSource JSON） */
data class BuiltinRssEntry(
    val name: String = "",
    val url: String = "",
    val remark: String = "",
    /** 联网失败时使用的内置快照（订阅源 JSON 原文） */
    val snapshot: String? = null,
)

/**
 * 本地书库定制：可选的内置订阅源。
 *
 * 这里管的是「订阅源」（`rssSources` 表），不是书源：
 * - 添加后到 App 的「订阅」页面点进去，就能从订阅源指向的网站拉取书源列表。
 * - 不会往书源表里写任何东西，也不碰用户已有的订阅源（除同 sourceUrl 覆盖）。
 * - 默认不添加，必须用户手动点「添加到订阅」。
 */
object BuiltinRssSourceRepo {

    private const val ASSET = "defaultData/rssSourceRepo.json"
    private const val PREFS = "builtin_rss_source_repo"
    private const val KEY_CUSTOM = "custom_entries"
    private const val KEY_ADDED = "added_map"

    /** 随 APK 附带的订阅源清单 */
    fun builtinEntries(context: Context): List<BuiltinRssEntry> = runCatching {
        context.assets.open(ASSET).bufferedReader().use { reader ->
            GSON.fromJson(reader, Array<BuiltinRssEntry>::class.java).toList()
        }.filter { it.name.isNotBlank() && it.url.isNotBlank() }
    }.getOrDefault(emptyList())

    /** 用户自己添加的订阅源地址 */
    fun customEntries(context: Context): List<BuiltinRssEntry> = runCatching {
        val text = prefs(context).getString(KEY_CUSTOM, null) ?: return@runCatching emptyList()
        GSON.fromJson(text, Array<BuiltinRssEntry>::class.java).toList()
    }.getOrDefault(emptyList())

    fun addCustom(context: Context, name: String, url: String) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank()) return
        val current = customEntries(context).toMutableList()
        if (current.any { it.url == trimmedUrl }) return
        current.add(BuiltinRssEntry(name = name.trim().ifBlank { trimmedUrl }, url = trimmedUrl))
        prefs(context).edit()
            .putString(KEY_CUSTOM, GSON.toJson(current))
            .apply()
    }

    fun removeCustom(context: Context, url: String) {
        val current = customEntries(context).filterNot { it.url == url }
        prefs(context).edit()
            .putString(KEY_CUSTOM, GSON.toJson(current))
            .apply()
        forgetAdded(context, url)
    }

    // ---------- 已添加记录（用于界面显示「已添加」与移除） ----------

    fun addedSourceUrls(context: Context, entryUrl: String): List<String> =
        addedMap(context)[entryUrl].orEmpty()

    fun rememberAdded(context: Context, entryUrl: String, sourceUrls: List<String>) {
        val map = addedMap(context).toMutableMap()
        map[entryUrl] = sourceUrls
        saveAdded(context, map)
    }

    fun forgetAdded(context: Context, entryUrl: String) {
        val map = addedMap(context).toMutableMap()
        map.remove(entryUrl)
        saveAdded(context, map)
    }

    private fun addedMap(context: Context): Map<String, List<String>> = runCatching {
        val text = prefs(context).getString(KEY_ADDED, null) ?: return@runCatching emptyMap()
        val type = object : com.google.gson.reflect.TypeToken<Map<String, List<String>>>() {}.type
        GSON.fromJson<Map<String, List<String>>>(text, type) ?: emptyMap()
    }.getOrDefault(emptyMap())

    private fun saveAdded(context: Context, map: Map<String, List<String>>) {
        prefs(context).edit().putString(KEY_ADDED, GSON.toJson(map)).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------- 读取与写入 ----------

    /** 读取订阅源 JSON：优先联网，失败回退到内置快照 */
    suspend fun read(entry: BuiltinRssEntry): List<RssSource> = withContext(Dispatchers.IO) {
        val text = runCatching {
            okHttpClient.newCallResponseBody { url(entry.url) }.decompressed().string()
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: entry.snapshot
            ?: throw IllegalStateException("无法读取订阅源，且没有内置快照")
        GSON.fromJsonArray<RssSource>(text).getOrThrow()
            .filter { it.sourceUrl.isNotBlank() }
    }

    /** 写入订阅源表，返回写入的条数；同 sourceUrl 会被覆盖 */
    suspend fun addToApp(entry: BuiltinRssEntry): List<String> = withContext(Dispatchers.IO) {
        val sources = read(entry)
        if (sources.isEmpty()) throw IllegalStateException("订阅源内容为空")
        SourceHelp.insertRssSource(*sources.toTypedArray())
        sources.map { it.sourceUrl }
    }

    /** 从订阅源表移除（只移除本功能加进去的那几条） */
    suspend fun removeFromApp(sourceUrls: List<String>) = withContext(Dispatchers.IO) {
        sourceUrls.forEach { SourceHelp.deleteRssSource(it) }
    }
}
