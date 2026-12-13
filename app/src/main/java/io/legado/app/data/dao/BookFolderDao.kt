package io.legado.app.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.legado.app.data.entities.BookFolder
import io.legado.app.data.entities.BookFolderRef
import kotlinx.coroutines.flow.Flow

/**
 * 本地书库定制：文件夹 DAO。
 */
@Dao
interface BookFolderDao {

    @Query("SELECT * FROM book_folders ORDER BY sortOrder ASC, id ASC")
    fun flowAll(): Flow<List<BookFolder>>

    @Query("SELECT * FROM book_folders ORDER BY sortOrder ASC, id ASC")
    suspend fun all(): List<BookFolder>

    @Query("SELECT * FROM book_folders WHERE parentId = :parentId ORDER BY sortOrder ASC, id ASC")
    suspend fun children(parentId: Long): List<BookFolder>

    @Query("SELECT * FROM book_folders WHERE id = :id")
    suspend fun get(id: Long): BookFolder?

    @Query("SELECT * FROM book_folders WHERE name = :name AND parentId = :parentId LIMIT 1")
    suspend fun findByName(name: String, parentId: Long): BookFolder?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(folder: BookFolder): Long

    /** 书架布局导入：整表清空（外键 CASCADE 会连带清空 book_folder_refs）。 */
    @Query("DELETE FROM book_folders")
    suspend fun deleteAll()

    /** 书架布局导入：批量插入文件夹，保留导出时的原始 id / parentId。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(folders: List<BookFolder>)

    /** 常驻文件夹（固定负数 id）幂等插入：已存在则忽略，不会重复 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDefault(folder: BookFolder)

    @Update
    suspend fun update(folder: BookFolder)

    @Delete
    suspend fun delete(folder: BookFolder)

    @Query("DELETE FROM book_folders WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** 递归删除：先删所有子孙，再删自己 */
    @Query(
        """
        WITH RECURSIVE tree(id) AS (
            SELECT id FROM book_folders WHERE id = :rootId
            UNION ALL
            SELECT f.id FROM book_folders f JOIN tree t ON f.parentId = t.id
        )
        DELETE FROM book_folders WHERE id IN (SELECT id FROM tree)
        """
    )
    suspend fun deleteTree(rootId: Long)

    /** 取某文件夹及其所有子孙的 id（用于"库内搜索"与统计） */
    @Query(
        """
        WITH RECURSIVE tree(id) AS (
            SELECT id FROM book_folders WHERE id = :rootId
            UNION ALL
            SELECT f.id FROM book_folders f JOIN tree t ON f.parentId = t.id
        )
        SELECT id FROM tree
        """
    )
    suspend fun descendantIds(rootId: Long): List<Long>

    // ---- 书籍关联 ----

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addRefs(refs: List<BookFolderRef>)

    @Query("DELETE FROM book_folder_refs WHERE bookUrl IN (:bookUrls) AND folderId = :folderId")
    suspend fun removeRefs(bookUrls: List<String>, folderId: Long)

    @Query("DELETE FROM book_folder_refs WHERE bookUrl IN (:bookUrls)")
    suspend fun removeAllRefs(bookUrls: List<String>)

    @Query("SELECT folderId FROM book_folder_refs WHERE bookUrl = :bookUrl")
    suspend fun folderIdsOf(bookUrl: String): List<Long>

    @Query("SELECT bookUrl FROM book_folder_refs WHERE folderId = :folderId")
    suspend fun bookUrlsIn(folderId: Long): List<String>

    @Query("SELECT COUNT(*) FROM book_folder_refs WHERE folderId = :folderId")
    suspend fun bookCount(folderId: Long): Int

    /** 某文件夹及其子孙下的全部 bookUrl（用于子库聚合显示） */
    @Query(
        """
        WITH RECURSIVE tree(id) AS (
            SELECT id FROM book_folders WHERE id = :rootId
            UNION ALL
            SELECT f.id FROM book_folders f JOIN tree t ON f.parentId = t.id
        )
        SELECT DISTINCT r.bookUrl FROM book_folder_refs r
        WHERE r.folderId IN (SELECT id FROM tree)
        """
    )
    suspend fun bookUrlsInTree(rootId: Long): List<String>

    /** 未归入任何文件夹的书（"未分类"视图） */
    @Query(
        """
        SELECT b.bookUrl FROM books b
        WHERE b.type & :localType > 0
          AND NOT EXISTS (SELECT 1 FROM book_folder_refs r WHERE r.bookUrl = b.bookUrl)
        """
    )
    suspend fun unclassifiedBookUrls(localType: Int): List<String>

    /**
     * 已归入任意文件夹的 bookUrl。
     *
     * 书架首页只展示「未归类」的书：书一旦进了文件夹就只在该文件夹里出现，
     * 否则同一本书会在首页和文件夹里各出现一次，文件夹就失去意义。
     * 不限书籍类型——网络书同样适用。
     */
    @Query("SELECT DISTINCT bookUrl FROM book_folder_refs")
    suspend fun classifiedBookUrls(): List<String>

    // ---------- 首页卡片 / 批量同步用的轻查询 ----------
    //
    // 书架首页每张文件夹卡片原本各跑一次「bookUrlsInTree + getBooksByUrls(全部 url)」，
    // 文件夹一多、单库书一多，就是 N 次全量查询，回一趟书架卡一次。改成一次取全量关联、
    // 在内存里汇总，所有卡片的数量与预览共用同一份数据。

    /** 全部「文件夹-书籍」关联，仅两列，几千行也只有几十 KB */
    @Query("SELECT folderId, bookUrl FROM book_folder_refs")
    suspend fun allRefs(): List<FolderRefRow>

    /** 已完本（读到最后一章）的本地书 */
    @Query(
        """
        SELECT bookUrl FROM books
        WHERE type & :localType > 0
          AND totalChapterNum > 0
          AND durChapterIndex >= totalChapterNum - 1
          AND durChapterTime > 0
        """
    )
    suspend fun finishedBookUrls(localType: Int): List<String>

    /** 已完本、但还没进指定文件夹的书（用于「已读」增量同步，避免整批冲突插入） */
    @Query(
        """
        SELECT bookUrl FROM books
        WHERE type & :localType > 0
          AND totalChapterNum > 0
          AND durChapterIndex >= totalChapterNum - 1
          AND durChapterTime > 0
          AND NOT EXISTS (
              SELECT 1 FROM book_folder_refs r
              WHERE r.bookUrl = books.bookUrl AND r.folderId = :folderId
          )
        """
    )
    suspend fun finishedBookUrlsNotIn(folderId: Long, localType: Int): List<String>

    /** 网络书、但还没进指定文件夹的书（用于「网络源」增量同步） */
    @Query(
        """
        SELECT bookUrl FROM books
        WHERE type & :localType = 0
          AND type & :notShelf = 0
          AND NOT EXISTS (
              SELECT 1 FROM book_folder_refs r
              WHERE r.bookUrl = books.bookUrl AND r.folderId = :folderId
          )
        """
    )
    suspend fun networkBookUrlsNotIn(
        folderId: Long,
        localType: Int,
        notShelf: Int,
    ): List<String>
}

/** [BookFolderDao.allRefs] 的投影：只带关联的两个键，不加载整行 */
data class FolderRefRow(
    val folderId: Long,
    val bookUrl: String,
)
