package io.legado.app.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import io.legado.app.constant.AppLog
import io.legado.app.utils.takePersistablePermissionSafely
import io.legado.app.constant.AppPattern
import io.legado.app.constant.BookType
import io.legado.app.data.dao.BookDao
import io.legado.app.data.dao.BookFolderDao
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookFolder
import io.legado.app.data.entities.BookFolderRef
import io.legado.app.model.localBook.LocalBook
import io.legado.app.ui.main.bookshelf.BookShelfItem
import io.legado.app.ui.main.bookshelf.BookUiItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 本地书库定制：文件夹书库。
 *
 * 覆盖需求：文件夹分类、子库嵌套、整文件夹导入、拖拽归类、文件夹改名/图片/随机封面、
 * 已读完专库、本地搜索。
 */
class BookFolderRepository(
    private val bookFolderDao: BookFolderDao,
    private val bookDao: BookDao,
    private val context: Context,
) {

    // ---------- 文件夹 CRUD ----------

    suspend fun allFolders(): List<BookFolder> = withContext(Dispatchers.IO) {
        bookFolderDao.all()
    }

    suspend fun children(parentId: Long): List<BookFolder> = withContext(Dispatchers.IO) {
        bookFolderDao.children(parentId)
    }

    suspend fun get(id: Long): BookFolder? = withContext(Dispatchers.IO) {
        bookFolderDao.get(id)
    }

    /**
     * 新建文件夹；同级已有同名时抛 [IllegalArgumentException]。
     *
     * 旧实现遇到同名直接返回旧 id 且不提示，用户以为建了新文件夹。
     */
    suspend fun create(name: String, parentId: Long = BookFolder.ROOT_ID): Long =
        withContext(Dispatchers.IO) {
            val trimmed = name.trim()
            require(trimmed.isNotBlank()) { "文件夹名不能为空" }
            bookFolderDao.findByName(trimmed, parentId)?.let {
                throw IllegalArgumentException("同级已存在同名文件夹「$trimmed」")
            }
            bookFolderDao.insert(BookFolder(parentId = parentId, name = trimmed))
        }

    /** 需求 11：改应用内分组名（不涉及磁盘路径，bookUrl 主键不变，安全） */
    suspend fun rename(folderId: Long, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        require(trimmed.isNotBlank()) { "文件夹名不能为空" }
        val folder = bookFolderDao.get(folderId) ?: return@withContext
        // 同级重名检查
        bookFolderDao.findByName(trimmed, folder.parentId)?.let {
            if (it.id != folderId) throw IllegalArgumentException("同级已存在同名文件夹")
        }
        folder.name = trimmed
        bookFolderDao.update(folder)
    }

    /** 需求：文件夹可定义图片（自定义封面） */
    suspend fun setCover(folderId: Long, cover: String?) = withContext(Dispatchers.IO) {
        val folder = bookFolderDao.get(folderId) ?: return@withContext
        folder.cover = cover
        folder.coverPolicy = if (cover != null) BookFolder.POLICY_CUSTOM
        else BookFolder.POLICY_COLLAGE
        bookFolderDao.update(folder)
    }

    suspend fun setCoverPolicy(folderId: Long, policy: Int) = withContext(Dispatchers.IO) {
        val folder = bookFolderDao.get(folderId) ?: return@withContext
        // 只改策略，不动 cover：用户设了自定义图 → 切到「首本」看一眼 → 切回「自定义」，
        // 图必须还在。旧写法在切走时把 cover 清成 null，切回来要重新选图。
        folder.coverPolicy = policy
        bookFolderDao.update(folder)
    }

    /**
     * 需求：文件夹封面策略。
     * - POLICY_CUSTOM：用户自选图片
     * - POLICY_COLLAGE：不用单张，卡片自己拿 previewBooks 画 2x2 拼贴（默认）
     * - POLICY_FIRST_BOOK：库内第一本书的封面
     * - POLICY_RANDOM：库内随机一本书的封面，[exclude] 用于「换一张」时避开当前这张
     *
     * 随机结果由调用方（UI）缓存，避免每次刷新都换。
     */
    suspend fun resolveCover(folder: BookFolder, exclude: String? = null): String? =
        withContext(Dispatchers.IO) {
            if (folder.coverPolicy == BookFolder.POLICY_CUSTOM) return@withContext folder.cover
            // 拼贴策略不产出单张封面：返回 null，UI 侧的「cover 为空就走 2x2」分支才会生效。
            if (folder.coverPolicy == BookFolder.POLICY_COLLAGE) return@withContext null
            val urls = bookFolderDao.bookUrlsInTree(folder.id)
            if (urls.isEmpty()) return@withContext null
            val covers = urls.toSet().chunked(URL_QUERY_CHUNK)
                .flatMap { bookDao.getBooksByUrls(it.toSet()) }
                .sortedBy { it.bookUrl }
                .mapNotNull { it.getDisplayCover()?.takeIf(String::isNotBlank) }
            if (covers.isEmpty()) return@withContext null
            when (folder.coverPolicy) {
                BookFolder.POLICY_RANDOM -> {
                    val pool = if (exclude == null) covers else covers.filter { it != exclude }
                    (pool.ifEmpty { covers }).random()
                }

                else -> covers.first()
            }
        }

    /** 删除文件夹（递归删子孙）；书籍本身不动，只解除归属 */
    suspend fun delete(folderId: Long) = withContext(Dispatchers.IO) {
        bookFolderDao.deleteTree(folderId)
    }

    // ---------- 书籍归类 ----------

    suspend fun addBooksToFolder(bookUrls: List<String>, folderId: Long) =
        withContext(Dispatchers.IO) {
            if (bookUrls.isEmpty()) return@withContext
            // 根目录没有实体行，写 ref 会触发外键失败；
            // 语义上"放到根目录"等于移出所有文件夹（回到未分类）。
            // 注意：默认常驻文件夹用负数 id（ID_READ/ID_NETWORK），它们是真实存在的行，
            // 不能落到这个分支，只有 ROOT_ID(0) 才是逻辑根。
            if (folderId == BookFolder.ROOT_ID) {
                bookFolderDao.removeAllRefs(bookUrls)
            } else {
                bookFolderDao.addRefs(bookUrls.map { BookFolderRef(it, folderId) })
            }
        }

    suspend fun removeBooksFromFolder(bookUrls: List<String>, folderId: Long) =
        withContext(Dispatchers.IO) {
            if (bookUrls.isEmpty()) return@withContext
            bookFolderDao.removeRefs(bookUrls, folderId)
        }

    suspend fun folderIdsOf(bookUrl: String): List<Long> = withContext(Dispatchers.IO) {
        bookFolderDao.folderIdsOf(bookUrl)
    }

    suspend fun bookUrlsIn(folderId: Long, includeDescendants: Boolean): List<String> =
        withContext(Dispatchers.IO) {
            if (includeDescendants) bookFolderDao.bookUrlsInTree(folderId)
            else bookFolderDao.bookUrlsIn(folderId)
        }

    suspend fun bookCount(folderId: Long): Int = withContext(Dispatchers.IO) {
        bookFolderDao.bookCount(folderId)
    }

    /** 未归类书籍（导入后一眼能找到，需求：新增后快速定位） */
    suspend fun unclassifiedBookUrls(): List<String> = withContext(Dispatchers.IO) {
        bookFolderDao.unclassifiedBookUrls(BookType.local)
    }

    /**
     * 已归入任意文件夹的 bookUrl 集合。
     *
     * 书架首页据此把已归类的书排除掉——书进了文件夹就只在该文件夹里出现，
     * 不然同一本书会在首页和文件夹里各出现一次。
     */
    suspend fun classifiedBookUrls(): Set<String> = withContext(Dispatchers.IO) {
        bookFolderDao.classifiedBookUrls().toSet()
    }

    // ---------- 书籍实体（带书名/封面，供 UI 展示） ----------

    /**
     * 按 url 取书，保持传入顺序。
     *
     * [BookDao.getBooksByUrls] 会编译成 `WHERE bookUrl IN (?,?,…)`，SQLite 的绑定变量
     * 上限在多数 Android 版本是 999 —— 单个文件夹堆到一千本以上，不分批就是打开必崩。
     * 这里统一按 [URL_QUERY_CHUNK] 分批再合并。
     */
    suspend fun booksByUrls(urls: List<String>): List<Book> = withContext(Dispatchers.IO) {
        if (urls.isEmpty()) return@withContext emptyList()
        val map = HashMap<String, Book>(urls.size)
        urls.toSet().chunked(URL_QUERY_CHUNK).forEach { batch ->
            bookDao.getBooksByUrls(batch.toSet()).forEach { map[it.bookUrl] = it }
        }
        urls.mapNotNull { map[it] }
    }

    suspend fun booksIn(folderId: Long, includeDescendants: Boolean): List<Book> =
        booksByUrls(bookUrlsIn(folderId, includeDescendants))

    /**
     * 文件夹卡片封面拼贴用的预览书（最多 [limit] 本）。
     *
     * 书架首页的文件夹网格直接复用原版 [BookGroupItemGrid] 的 2×2 封面拼贴，
     * 这里只需按稳定顺序给出前几本。
     */
    suspend fun previewBooksIn(folderId: Long, limit: Int = 4): List<BookUiItem> =
        withContext(Dispatchers.IO) {
            val urls = bookFolderDao.bookUrlsInTree(folderId)
            if (urls.isEmpty()) return@withContext emptyList()
            // 按传入的 urls 顺序取，而不是 bookUrl 字典序：urls 来自 bookUrlsInTree，
            // 已经是用户看到的书架顺序，字典序排出来的是一串哈希串。
            val byUrl = urls.toSet().chunked(URL_QUERY_CHUNK)
                .flatMap { bookDao.getBooksByUrls(it.toSet()) }
                .associateBy { it.bookUrl }
            urls.asSequence().mapNotNull { byUrl[it] }.take(limit)
                .map { it.toShelfItem().toUiItem() }
                .toList()
        }


    suspend fun unclassifiedBooks(): List<Book> = booksByUrls(unclassifiedBookUrls())

    // ---------- 已读完专库 ----------

    /**
     * 需求 7/8：已读完的书。
     * 判定：durChapterIndex >= lastChapterIndex（最后一章）。
     * 只取本地书，方便从源头（NAS）删除。
     */
    suspend fun finishedBookUrls(): List<String> = withContext(Dispatchers.IO) {
        // SQL 侧筛完只返回 url：getLocal() 会把整张书表读成 Book 对象再在内存里过滤，
        // 书多时这条是纯浪费（首页每次同步都要跑）。
        bookFolderDao.finishedBookUrls(BookType.local)
    }

    suspend fun finishedBooks(): List<Book> = booksByUrls(finishedBookUrls())

    /** 把已读完的书批量移入指定文件夹 */
    suspend fun collectFinishedTo(folderId: Long): Int = withContext(Dispatchers.IO) {
        // 只挡逻辑根（0 上没有实体行）；常驻文件夹用负数 id（-101/-102），是真实存在的行，
        // 不能用 <= ROOT_ID 一刀切，否则「已读」收集会被静默吞掉
        if (folderId == BookFolder.ROOT_ID) return@withContext 0
        val urls = finishedBookUrls()
        if (urls.isEmpty()) return@withContext 0
        bookFolderDao.addRefs(urls.map { BookFolderRef(it, folderId) })
        urls.size
    }

    // ---------- 常驻文件夹（书架首页的「已读 / 网络源」卡片） ----------

    /**
     * 幂等补建两个常驻文件夹行。
     *
     * 它们用固定负数 id（-101/-102）避开 autoGenerate 的正数主键，
     * 但 book_folder_refs.folderId 有外键指向 book_folders.id——
     * 行不存在时任何写入都会触发 SQLITE_CONSTRAINT_FOREIGNKEY（Sqlite code 787）。
     * 所以写 ref 之前必须先确保这两行存在。
     */
    suspend fun ensureDefaultFolders() = withContext(Dispatchers.IO) {
        bookFolderDao.insertDefault(
            BookFolder(
                id = BookFolder.ID_READ,
                parentId = BookFolder.ROOT_ID,
                name = BookFolder.NAME_READ,
            )
        )
        bookFolderDao.insertDefault(
            BookFolder(
                id = BookFolder.ID_NETWORK,
                parentId = BookFolder.ROOT_ID,
                name = BookFolder.NAME_NETWORK,
            )
        )
    }

    /**
     * 刷新常驻文件夹内容：
     * - 已读：读完（最后一章）的本地书
     * - 网络源：书架上的非本地书（书源/发现/搜索加入的）
     */
    suspend fun refreshDefaultFolders() = withContext(Dispatchers.IO) {
        // ensureDefaultFolders 的两条 INSERT OR IGNORE 即使命中 IGNORE 也要拿写锁，
        // 回书架时它和「保存阅读进度」抢锁。常驻文件夹行由 App 启动时建一次即可，
        // 这里只做内容增量同步。
        // 只补「缺的」：原来是"取全部完本 / 网络书 → 整批 IGNORE 插入"，
        // 书多时每次都要构造几千个 ref、提交一次几千行的写事务，回一趟书架就写一次，
        // 还顺带把 WAL 撑大。改成 SQL 侧 NOT EXISTS 反查缺口，稳态下这两条查询都返回空，
        // 基本等于零开销。
        val finished = bookFolderDao.finishedBookUrlsNotIn(BookFolder.ID_READ, BookType.local)
        if (finished.isNotEmpty()) {
            bookFolderDao.addRefs(finished.map { BookFolderRef(it, BookFolder.ID_READ) })
        }
        val network = bookFolderDao.networkBookUrlsNotIn(
            folderId = BookFolder.ID_NETWORK,
            localType = BookType.local,
            notShelf = BookType.notShelf,
        )
        if (network.isNotEmpty()) {
            bookFolderDao.addRefs(network.map { BookFolderRef(it, BookFolder.ID_NETWORK) })
        }
    }

    /**
     * 书 → 所属文件夹名（含祖先链）。
     *
     * 管理页每行要显示「文件夹名 | 书源」：旧写法是遍历每个文件夹各查一次
     * `bookUrlsInTree`（递归 CTE + 全库 join），文件夹一多就是几十次全表查询。
     * 这里一次读全部关联，再在内存里沿 parentId 上溯。
     */
    suspend fun folderNamesByBook(): Map<String, List<String>> = withContext(Dispatchers.IO) {
        val folders = bookFolderDao.all()
        if (folders.isEmpty()) return@withContext emptyMap()
        val nameById = HashMap<Long, String>(folders.size)
        val parentById = HashMap<Long, Long>(folders.size)
        folders.forEach { folder ->
            nameById[folder.id] = folder.name
            parentById[folder.id] = folder.parentId
        }
        val result = HashMap<String, MutableList<String>>()
        bookFolderDao.allRefs().forEach { ref ->
            var folderId = ref.folderId
            val guard = HashSet<Long>()
            while (folderId != BookFolder.ROOT_ID && guard.add(folderId)) {
                nameById[folderId]?.takeIf(String::isNotBlank)?.let { name ->
                    result.getOrPut(ref.bookUrl) { mutableListOf() }.add(name)
                }
                folderId = parentById[folderId] ?: BookFolder.ROOT_ID
            }
        }
        result.mapValues { (_, names) -> names.distinct() }
    }

    /** 首页文件夹卡片的数据，一次批量算完 */
    data class FolderShelfCardData(
        val folder: BookFolder,
        val bookCount: Int,
        val previewBooks: List<BookUiItem>,
        val cover: String?,
    )

    /**
     * 一次算出全部文件夹卡片（数量 / 预览 / 封面）。
     *
     * 旧实现是「每个文件夹各跑一次 bookUrlsInTree + getBooksByUrls(该库全部 url)」，
     * 单库几千本、文件夹几十个的时候，就是几十次"把整库读成 Book 对象再排序"，
     * 全部挤在回书架那一刻并发跑——书越多越卡，阅读页也跟着排版卡顿。
     * 这里改成：一次读全部关联（只有两列）+ 一次读需要的少量书，内存里汇总，开销与库大小线性且很小。
     *
     * @param parentId 只取该目录下的文件夹；null = 全部
     * @param includeDescendants 计数/预览是否包含子文件夹里的书
     */
    suspend fun folderShelfCards(
        parentId: Long? = null,
        includeDescendants: Boolean = true,
        previewLimit: Int = 4,
    ): List<FolderShelfCardData> = withContext(Dispatchers.IO) {
        val allFolders = bookFolderDao.all()
        if (allFolders.isEmpty()) return@withContext emptyList()
        val targets = if (parentId == null) allFolders else allFolders.filter { it.parentId == parentId }
        if (targets.isEmpty()) return@withContext emptyList()

        val refsByFolder = bookFolderDao.allRefs()
            .groupBy({ it.folderId }, { it.bookUrl })
        val childrenByParent = allFolders.groupBy { it.parentId }

        // 每个文件夹 -> 自己（+ 子孙）的 url，去重并排序，保证预览与封面稳定
        val urlsByFolder = HashMap<Long, List<String>>(targets.size)
        targets.forEach { folder ->
            if (!includeDescendants) {
                urlsByFolder[folder.id] = refsByFolder[folder.id].orEmpty().distinct().sorted()
                return@forEach
            }
            val collected = LinkedHashSet<String>()
            val visited = HashSet<Long>()
            val stack = ArrayDeque<Long>()
            stack.addLast(folder.id)
            while (stack.isNotEmpty()) {
                val id = stack.removeLast()
                if (!visited.add(id)) continue
                refsByFolder[id]?.let(collected::addAll)
                childrenByParent[id]?.forEach { child -> stack.addLast(child.id) }
            }
            urlsByFolder[folder.id] = collected.sorted()
        }

        // 每库多取几个候选：前几本都没封面时，封面策略还能往后找一个有图的。
        //
        // 格式偏好：txt/pdf 等非 epub 本地书的封面多是「按书名生成的默认封面」，
        // 而 epub 取的是书内封图（常是灰底、内页插图，或干脆解析失败的黑块）。
        // 所以只要有非 epub 的书，就只在这些书里挑封面；整册都是 epub 时，才退回用 epub 的。
        val candidateLimit = previewLimit * 2
        val candidateUrls = HashSet<String>()
        val coverCandidateUrls = HashMap<Long, List<String>>(urlsByFolder.size)
        urlsByFolder.forEach { (folderId, urls) ->
            val nonEpubUrls = ArrayList<String>(candidateLimit)
            val epubUrls = ArrayList<String>(candidateLimit)
            for (url in urls) {
                if (url.isEpubBookUrl()) {
                    if (epubUrls.size < candidateLimit) epubUrls.add(url)
                } else {
                    if (nonEpubUrls.size < candidateLimit) nonEpubUrls.add(url)
                }
                if (nonEpubUrls.size >= candidateLimit && epubUrls.size >= candidateLimit) break
            }
            val preferred = if (nonEpubUrls.isNotEmpty()) nonEpubUrls else epubUrls
            coverCandidateUrls[folderId] = preferred
            candidateUrls.addAll(preferred)
        }
        val booksByUrl = if (candidateUrls.isEmpty()) {
            emptyMap()
        } else {
            candidateUrls.chunked(URL_QUERY_CHUNK)
                .flatMap { bookDao.getBooksByUrls(it.toSet()) }
                .associateBy { it.bookUrl }
        }

        targets.map { folder ->
            val urls = urlsByFolder[folder.id].orEmpty()
            val previews = urls.asSequence()
                .mapNotNull { booksByUrl[it] }
                .take(previewLimit)
                .map { it.toShelfItem().toUiItem() }
                .toList()
            // url 后缀判断不出来的（content:// 之类）在这里用书名/文件名再兜一次
            val candidateBooks = coverCandidateUrls[folder.id].orEmpty().mapNotNull { booksByUrl[it] }
            val nonEpubBooks = candidateBooks.filterNot { it.isEpubBook() }
            val candidates = (if (nonEpubBooks.isNotEmpty()) nonEpubBooks else candidateBooks)
                .mapNotNull { it.getDisplayCover()?.takeIf(String::isNotBlank) }
            // 随机策略：优先用 UI 侧「换一张」摇出来并缓存在 overrides 里的那张；
            // 没有就按 folder.id 取模给一个稳定初值（同一文件夹每次刷新都是同一张，
            // 不会刷新一次换一张）。旧实现只有取模，「换一张」写进 overrides 后
            // 会被这里的取模结果盖掉，按钮点了白点。
            val cover = when (folder.coverPolicy) {
                BookFolder.POLICY_CUSTOM -> folder.cover
                BookFolder.POLICY_COLLAGE -> null
                BookFolder.POLICY_RANDOM -> {
                    randomCoverOverrides[folder.id]?.takeIf { it in candidates }
                        ?: candidates.takeIf { it.isNotEmpty() }?.let {
                            it[Math.floorMod(folder.id, it.size.toLong()).toInt()]
                        }
                }

                else -> candidates.firstOrNull()
            }
            FolderShelfCardData(
                folder = folder,
                bookCount = urls.size,
                previewBooks = previews,
                cover = cover,
            )
        }
    }

    // ---------- 整文件夹导入 ----------

    data class ImportResult(
        val imported: Int,
        val skipped: Int,
        val failed: Int,
        val folderId: Long,
        /** 因权限/Provider 异常无法读取而被跳过的子目录数量 */
        val unreadableDirs: Int = 0,
        /** 导入到的顶层书库名（导入到根时自动创建） */
        val folderName: String = "",
        /** 书已进书架、但归类进文件夹失败的数量（书本身没丢） */
        val unclassified: Int = 0,
    )

    /**
     * 需求 10：整文件夹递归导入。
     *
     * - 递归扫描所有子目录（含嵌套），但只按所选顶层目录名建**一个**书库文件夹，
     *   所有匹配的文件（无论在哪层子目录）都归入这一个文件夹，不再逐层建同名子文件夹。
     * - 只导入匹配 bookFileRegex 的文件
     * - 惰性解析：导入只记路径，目录在首次打开时才解析（避免 1000 本书卡死）
     * - 同名同作者不冲突（上游已把 (name,author) 索引改为非唯一）
     */
    suspend fun importDirectory(
        treeUri: Uri,
        parentFolderId: Long = BookFolder.ROOT_ID,
        onProgress: ((done: Int, total: Int) -> Unit)? = null,
    ): ImportResult = withContext(Dispatchers.IO) {
        // SAF 返回的 tree Uri 必须在当前会话内及时持久化读权限，
        // 否则部分 ROM/Provider 在后续 listFiles/openInputStream 时抛
        // SecurityException（常见尾部带 "(code 787)"）。
        runCatching {
            treeUri.takePersistablePermissionSafely(context, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalArgumentException("无法读取所选目录")
        var imported = 0
        var skipped = 0
        var failed = 0
        var unclassified = 0
        var unreadableDirs = 0

        // 导入到根时，用所选目录名建一个顶层书库。
        // 这里必须"导入前就建"，不能懒创建：懒创建时若每本书都在建库前抛异常，
        // 就会出现"书进了书架、书库里却一个文件夹都没有"的假象。
        // 注意：常驻文件夹（已读/网络源）是负数 id 的真实行，用 != 判断而不是 >，
        // 否则在它们的页面里导入会忽略当前库、跑去根目录新建。
        val baseName = folderDisplayName(treeUri, root).ifBlank { "导入书库" }
        var createdBase = false
        val baseFolderId = if (parentFolderId != BookFolder.ROOT_ID) {
            parentFolderId
        } else {
            bookFolderDao.findByName(baseName, BookFolder.ROOT_ID)?.id ?: run {
                createdBase = true
                bookFolderDao.insert(BookFolder(parentId = BookFolder.ROOT_ID, name = baseName))
            }
        }

        val files = mutableListOf<DocumentFile>()
        collectFiles(root, files) { unreadableDirs++ }
        val total = files.size
        files.forEachIndexed { index, doc ->
            onProgress?.invoke(index + 1, total)
            if (!doc.name.orEmpty().matches(AppPattern.bookFileRegex)) {
                skipped++
                return@forEachIndexed
            }
            // 整个"导入 + 归类"必须放在同一个 runCatching 里。
            // 不能写成 runCatching{}.onSuccess{}：onSuccess 的 lambda 抛出的异常
            // 不会被 Result 捕获，会直接冒到调用方，导致单本书失败就中断整批导入。
            // 导入与归类分开计：importFile 成功后书已经在书架上了，
            // 这时 addRefs 抛异常不能算「失败」——用户会以为书没导进来，再导一遍就重复。
            val book = runCatching { LocalBook.importFile(doc.uri) }.getOrElse {
                failed++
                return@forEachIndexed
            }
            imported++
            // 本地书库定制：无论文件位于哪层子目录，统一归入顶层那一个书库文件夹。
            // 兜底：ROOT_ID(0) 只是逻辑根，book_folders 里不存在 id=0 的行，
            // 对它写 ref 会触发外键约束（Sqlite code 787 SQLITE_CONSTRAINT_FOREIGNKEY）。
            // 常驻文件夹是负数 id 的真实行，所以用 != 判断而不是 >。
            if (baseFolderId != BookFolder.ROOT_ID) {
                runCatching {
                    bookFolderDao.addRefs(listOf(BookFolderRef(book.bookUrl, baseFolderId)))
                }.onFailure {
                    AppLog.put("归类失败《${book.name}》（书已在书架）\n${it.localizedMessage}", it)
                    unclassified++
                }
            }
        }
        // 一本都没导进来就把临时建的空书库删掉，避免留下一堆空壳
        if (imported == 0 && createdBase) {
            runCatching { bookFolderDao.deleteById(baseFolderId) }
        }
        ImportResult(imported, skipped, failed, baseFolderId, unreadableDirs, baseName, unclassified)
    }

    /**
     * 取目录显示名。
     * SAF 的 tree Uri 在部分 Provider（NAS/SMB、USB 等）上 `DocumentFile.name` 会是 null，
     * 这时退化到解析 uri 路径末段（如 `primary:Books/玄幻` → `玄幻`）。
     */
    private fun folderDisplayName(uri: Uri, doc: DocumentFile?): String {
        doc?.name?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        val raw = uri.lastPathSegment.orEmpty()
        val path = raw.substringAfter(':', raw)
        return path.trim('/').substringAfterLast('/').trim()
    }

    private fun collectFiles(
        dir: DocumentFile,
        out: MutableList<DocumentFile>,
        onUnreadable: (() -> Unit)? = null,
    ) {
        val children = runCatching { dir.listFiles() }.getOrElse {
            // 单个子目录不可读（权限/Provider 异常）时跳过，不让整个导入失败
            onUnreadable?.invoke()
            return
        }
        children.forEach { child ->
            runCatching {
                when {
                    child.isDirectory -> collectFiles(child, out, onUnreadable)
                    child.isFile -> out.add(child)
                }
            }.onFailure { onUnreadable?.invoke() }
        }
    }

    // ---------- 本地搜索 ----------

    /**
     * 需求 9：本地书库搜索。
     * 只查本地书籍，不碰网络书源搜索链路。
     * 搜书名 / 作者 / 原始文件名 / 自定义标签。
     */
    suspend fun searchLocalBooks(key: String, limit: Int = 200): List<Book> =
        withContext(Dispatchers.IO) {
            val k = key.trim()
            if (k.isBlank()) return@withContext emptyList()
            // SQL 侧筛：getLocal() 会把整张书表序列化成 Book 对象，
            // 几千本书时每次搜索都要付这个成本。
            bookDao.searchLocal(k, limit)
        }
}

/**
 * [Book] → [BookShelfItem]。
 *
 * 上游只从 BookDao 的投影查询里构造 BookShelfItem，没有现成转换器；
 * 文件夹视图需要把完整 Book 实体喂给书架的网格组件，所以在这里补一份。
 */
fun Book.toShelfItem() = BookShelfItem(
    bookUrl = bookUrl,
    name = name,
    author = author,
    origin = origin,
    originName = originName,
    coverUrl = coverUrl,
    customCoverUrl = customCoverUrl,
    durChapterTitle = durChapterTitle,
    durChapterTime = durChapterTime,
    durChapterPos = durChapterPos,
    latestChapterTitle = latestChapterTitle,
    latestChapterTime = latestChapterTime,
    lastCheckCount = lastCheckCount,
    totalChapterNum = totalChapterNum,
    durChapterIndex = durChapterIndex,
    type = type,
    group = group,
    order = order,
    canUpdate = canUpdate,
    intro = customIntro ?: listIntro ?: intro,
    kind = kind,
    customTag = customTag,
    seriesId = seriesId,
    seriesOrder = seriesOrder,
    wordCount = wordCount,
)

/**
 * 本地书是否是 epub（只按 url 后缀判断）。
 *
 * 文件夹封面的格式偏好用它先粗筛，避免为了判断格式把整库 Book 读出来。
 */
private fun String.isEpubBookUrl(): Boolean {
    val path = substringBefore('?').substringBefore('#')
    return path.endsWith(".epub", ignoreCase = true)
}

/** url 后缀看不出来时（content:// 等），再用导入时记下的文件名兜一次。 */
private fun Book.isEpubBook(): Boolean =
    originName.endsWith(".epub", ignoreCase = true) || bookUrl.isEpubBookUrl()

/** 单次 IN 查询的 url 上限：SQLite 绑定变量上限在多数 Android 版本是 999，留足余量。 */
private const val URL_QUERY_CHUNK = 500

/**
 * 「换一张」摇出来的随机封面：folderId → 封面路径。
 *
 * 存在仓库层而不是 UI 层：书架首页与文件夹页是两套界面，各自的 remember 缓存
 * 不共享，用户在文件夹页摇过之后回书架看到的还是取模那张。
 */
private val randomCoverOverrides = java.util.concurrent.ConcurrentHashMap<Long, String>()

/** 记录「换一张」的结果；[path] 为 null 表示清掉覆盖，回到稳定初值。 */
fun setRandomCoverOverride(folderId: Long, path: String?) {
    if (path == null) randomCoverOverrides.remove(folderId) else randomCoverOverrides[folderId] = path
}
