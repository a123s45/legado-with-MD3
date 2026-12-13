package io.legado.app.data.entities

import android.os.Parcelable
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.parcelize.Parcelize

/**
 * 本地书库定制：文件夹（书库）。
 *
 * 刻意旁路现有 [BookGroup] 的位掩码模型：
 * - BookGroup 用 Long 位掩码，自定义分组上限 63 个，且没有 parentId，不支持嵌套。
 * - 本表用独立 id + parentId 支持无限层级，与现有分组功能零冲突、上游合并零冲突。
 */
@Parcelize
@Entity(
    tableName = "book_folders",
    indices = [Index(value = ["parentId"])]
)
data class BookFolder(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    /** 父文件夹 id，0 表示根目录 */
    var parentId: Long = 0,
    var name: String = "",
    /** 文件夹自定义图片（本地路径或 URL） */
    var cover: String? = null,
    var sortOrder: Int = 0,
    /**
     * 封面策略：0=四宫格拼贴（默认） 1=随机（稳定种子） 2=自定义图片 3=首本封面。
     *
     * 0 曾经是「首本封面」，导致所有文件夹的封面永远非空，
     * 把卡片上本来就在的 2x2 拼贴分支彻底挡死（用户抱怨"以前是四小格，怎么变成一本了"）。
     * 现在 0 回到拼贴，首本封面挪到 3；存量库里全是 0，改完立刻恢复四宫格，不需要数据库迁移。
     */
    var coverPolicy: Int = 0,
    var createdAt: Long = System.currentTimeMillis(),
) : Parcelable {

    companion object {
        const val ROOT_ID = 0L
        const val POLICY_COLLAGE = 0
        const val POLICY_RANDOM = 1
        const val POLICY_CUSTOM = 2
        const val POLICY_FIRST_BOOK = 3

        // 本地书库定制：两个默认常驻文件夹，用固定负数 id，避开 autoGenerate 的正数主键。
        // 已读：真完本读完后自动归入；网络源：从书源/发现/搜索加入书架的书自动归入。
        const val ID_READ = -101L
        const val ID_NETWORK = -102L
        const val NAME_READ = "已读"
        const val NAME_NETWORK = "网络源"
        val DEFAULT_FOLDER_IDS = longArrayOf(ID_READ, ID_NETWORK)
    }
}

/**
 * 书籍与文件夹的多对多关系。
 *
 * 一本书可以进多个库（需求：分类灵活），bookUrl 关联 Book 主键。
 */
@Parcelize
@Entity(
    tableName = "book_folder_refs",
    primaryKeys = ["bookUrl", "folderId"],
    foreignKeys = [
        ForeignKey(
            entity = BookFolder::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["folderId"])]
)
data class BookFolderRef(
    val bookUrl: String,
    val folderId: Long,
    val addedAt: Long = System.currentTimeMillis(),
) : Parcelable
