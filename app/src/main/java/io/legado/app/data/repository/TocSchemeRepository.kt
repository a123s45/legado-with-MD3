package io.legado.app.data.repository

import io.legado.app.data.dao.BookChapterDao
import io.legado.app.data.dao.BookDao
import io.legado.app.data.entities.Book
import io.legado.app.help.toc.GuardResult
import io.legado.app.help.toc.TocScheme
import io.legado.app.help.toc.TocSchemeProvider
import io.legado.app.model.localBook.LocalBook

/**
 * 本地书库定制：章节方案数据访问。
 *
 * UI 层不允许直连 DAO（见 build.gradle.kts 的 verifyConfigArchitecture 护栏），
 * 书籍读写、章节缓存清理、样本读取全部收在这里。
 */
class TocSchemeRepository(
    private val bookDao: BookDao,
    private val bookChapterDao: BookChapterDao,
) {

    data class SchemeItem(
        val scheme: TocScheme,
        val guard: GuardResult?,
        val isActive: Boolean,
        val previewTitles: List<String>,
    )

    data class SchemePage(
        val bookName: String,
        val locked: Boolean,
        val items: List<SchemeItem>,
    )

    /** 加载某本书的方案列表（含 guard 校验与命中预览） */
    fun loadSchemes(bookUrl: String): SchemePage? {
        val book = bookDao.getBook(bookUrl) ?: return null
        // 规则锁定基线随文件变化刷新，避免被自动选型覆盖
        TocSchemeProvider.refreshLockIfNeeded(book)
        val sample = readSample(book)
        val activeId = TocSchemeProvider.activeSchemeId(book)
        val items = TocSchemeProvider.schemesFor(book).map { scheme ->
            SchemeItem(
                scheme = scheme,
                guard = scheme.guards?.let {
                    runCatching { TocSchemeProvider.validateGuards(scheme, sample) }.getOrNull()
                },
                isActive = scheme.id == activeId,
                previewTitles = previewTitles(scheme, sample),
            )
        }
        return SchemePage(
            bookName = book.name,
            locked = TocSchemeProvider.isLocked(book),
            items = items,
        )
    }

    /** 应用方案，成功返回提示文案，失败返回原因 */
    fun applyScheme(bookUrl: String, scheme: TocScheme): String {
        val book = bookDao.getBook(bookUrl) ?: return "书籍不存在"
        val sample = readSample(book)
        val result = TocSchemeProvider.applyScheme(book, scheme, sample)
        if (!result.success) return result.message
        bookDao.update(book)
        clearChapterCache(book)
        return result.message
    }

    /** 解除规则锁定，恢复自动分章 */
    fun unlock(bookUrl: String): Boolean {
        val book = bookDao.getBook(bookUrl) ?: return false
        TocSchemeProvider.unlockRule(book)
        bookDao.update(book)
        clearChapterCache(book)
        return true
    }

    private fun clearChapterCache(book: Book) {
        runCatching {
            bookChapterDao.delByBook(book.bookUrl)
            if (TocSchemeProvider.isLocked(book)) {
                // 重新压一次锁定基线，避免清缓存后被自动选型覆盖
                TocSchemeProvider.lockRule(book)
            } else {
                book.latestChapterTime = System.currentTimeMillis()
            }
            bookDao.update(book)
        }
    }

    /** 只读前 256KB 样本，避免大文件卡 UI */
    private fun readSample(book: Book): String {
        return runCatching {
            LocalBook.getBookInputStream(book).use { input ->
                val buffer = ByteArray(SAMPLE_BYTES)
                val length = input.read(buffer)
                if (length <= 0) return ""
                val charset = book.charset?.let { name ->
                    runCatching { charset(name) }.getOrNull()
                } ?: Charsets.UTF_8
                String(buffer, 0, length, charset)
            }
        }.getOrDefault("")
    }

    private fun previewTitles(scheme: TocScheme, sample: String): List<String> {
        if (sample.isBlank()) return scheme.sampleTitles.take(PREVIEW_LIMIT)
        return runCatching {
            Regex(scheme.rule, RegexOption.MULTILINE)
                .findAll(sample)
                .map { it.value.trim() }
                .filter { it.isNotBlank() }
                .take(PREVIEW_LIMIT)
                .toList()
        }.getOrDefault(scheme.sampleTitles.take(PREVIEW_LIMIT))
    }

    private companion object {
        const val SAMPLE_BYTES = 256 * 1024
        const val PREVIEW_LIMIT = 5
    }
}
