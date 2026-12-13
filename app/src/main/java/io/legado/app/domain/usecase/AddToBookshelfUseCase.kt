package io.legado.app.domain.usecase

import io.legado.app.constant.BookType
import io.legado.app.data.entities.BookFolder
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.repository.BookFolderRepository
import io.legado.app.data.repository.BookRepository
import io.legado.app.domain.model.BookshelfConflict
import io.legado.app.help.book.VideoBookPreloader
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.removeType

sealed interface AddToBookshelfResult {
    /** 已直接加入书架。 */
    data object Added : AddToBookshelfResult

    /** 发现疑似同一作品，需要用户先选择共存还是迁移。 */
    data class Conflict(val conflict: BookshelfConflict) : AddToBookshelfResult
}

class AddToBookshelfUseCase(
    private val bookRepository: BookRepository,
    private val findBookshelfConflictUseCase: FindBookshelfConflictUseCase,
    private val bookFolderRepository: BookFolderRepository,
) {

    suspend fun execute(book: SearchBook): AddToBookshelfResult {
        val b = book.toBook()
        b.removeType(BookType.notShelf)
        val conflict = findBookshelfConflictUseCase.execute(b)
        if (conflict != null) {
            return AddToBookshelfResult.Conflict(conflict)
        }
        if (b.order == 0) {
            b.order = bookRepository.getMinOrder() - 1
        }
        bookRepository.insert(b)
        // 本地书库定制：从书源/发现/搜索加入的书自动归入「网络源」文件夹。
        // 这样书架首页平铺区只留本地书，网络书统一在「网络源」文件夹里管理。
        bookFolderRepository.addBooksToFolder(listOf(b.bookUrl), BookFolder.ID_NETWORK)
        if (b.isVideo) {
            // 视频书加入书架后先把详情/目录补齐，播放页打开时就不必再等
            VideoBookPreloader.preload(b.bookUrl)
        }
        return AddToBookshelfResult.Added
    }
}
