package io.legado.app.ui.book.folder

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as lazyListItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.base.BaseComposeActivity
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookFolder
import io.legado.app.data.repository.BookFolderRepository
import io.legado.app.data.repository.setRandomCoverOverride
import io.legado.app.data.repository.toShelfItem
import io.legado.app.domain.gateway.BookshelfSettingsGateway
import io.legado.app.domain.model.settings.BookshelfSettings
import io.legado.app.ui.main.MainIntent
import io.legado.app.ui.main.bookshelf.BookItem
import io.legado.app.ui.main.bookshelf.BookUiItem
import io.legado.app.ui.widget.components.image.cover.CoilBookCover
import io.legado.app.utils.CoverImageStore
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.android.ext.android.inject


/**
 * 本地书库定制：文件夹书库管理页。
 *
 * 覆盖需求：
 * - 文件夹分类 + 子库嵌套（点进去看子库）
 * - 整文件夹导入（右上角菜单）
 * - 拖拽归类：长按书籍直接拖到文件夹卡片上松手即归类（Compose 原生拖放）
 * - 文件夹改名 / 自定义图片 / 随机封面
 * - 已读完专库（一键收集）
 * - 本地搜索（只搜本地书，不动网络搜索）
 */
class BookFolderActivity : BaseComposeActivity() {

    private val repository by inject<BookFolderRepository>()
    private val bookshelfSettingsGateway by inject<BookshelfSettingsGateway>()

    @Composable
    override fun Content() {
        BookFolderScreen(
            repository = repository,
            bookshelfSettings = bookshelfSettingsGateway.currentSettings,
            openCreate = intent.getBooleanExtra("openCreate", false),
            initialFolderId = intent.getLongExtra("initialFolderId", BookFolder.ROOT_ID),
            onBack = { finish() }
        )
    }

    companion object {
        fun start(context: Context, openCreate: Boolean = false) {
            context.startActivity(
                Intent(context, BookFolderActivity::class.java)
                    .putExtra("openCreate", openCreate)
            )
        }

        /** 本地书库定制：直接打开指定文件夹（书架首页的「已读/网络源」卡片入口） */
        fun startFolder(context: Context, folderId: Long) {
            context.startActivity(
                Intent(context, BookFolderActivity::class.java)
                    .putExtra("initialFolderId", folderId)
            )
        }
    }
}

private data class FolderRow(
    val folder: BookFolder,
    val bookCount: Int,
    val cover: String?,
    /** 2×2 封面拼贴用的预览书 */
    val previewBooks: List<BookUiItem> = emptyList(),
)

/** 书籍列表的三种来源 */
private enum class BooksMode { FOLDER, UNCLASSIFIED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookFolderScreen(
    repository: BookFolderRepository,
    bookshelfSettings: BookshelfSettings,
    openCreate: Boolean = false,
    initialFolderId: Long = BookFolder.ROOT_ID,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current

    var currentFolderId by remember { mutableStateOf(initialFolderId) }
    var pathStack by remember { mutableStateOf(listOf<Pair<Long, String>>()) }
    var loading by remember { mutableStateOf(true) }
    var folders by remember { mutableStateOf<List<FolderRow>>(emptyList()) }
    var books by remember { mutableStateOf<List<Book>>(emptyList()) }
    var booksMode by remember { mutableStateOf(BooksMode.FOLDER) }
    var searchKey by remember { mutableStateOf("") }
    var searchResult by remember { mutableStateOf<List<Book>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    // 防抖：旧查询后完成会覆盖新结果，先取消再发起，且只采纳最新关键词的结果
    var searchJob by remember { mutableStateOf<Job?>(null) }

    var showCreateDialog by remember { mutableStateOf(openCreate) }
    var renameTarget by remember { mutableStateOf<BookFolder?>(null) }
    var coverTarget by remember { mutableStateOf<BookFolder?>(null) }
    var importing by remember { mutableStateOf(false) }

    // 随机封面在本次会话内保持稳定；点「换一张」才重摇
    val coverOverrides = remember { mutableMapOf<Long, String>() }

    // 防竞态：reload 会被 LaunchedEffect / ON_RESUME / 操作回调并发触发。
    // 目录与视图没变时旧请求同样可能后完成——比如开场那次查询读到了空列表，
    // 新建文件夹后的 reload 已经读到新行，但慢的那次后落地把空列表盖回去，
    // 用户看到的就是「新建完没反应，导入后一起冒出来」。用递增序号只认最后一次。
    var reloadSeq by remember { mutableStateOf(0) }

    fun reload(showLoading: Boolean = false) {
        val queryFolderId = currentFolderId
        val queryMode = booksMode
        val seq = ++reloadSeq
        scope.launch {
            // 只有首屏 / 切换目录时才铺满屏的 loading。
            // 从阅读器、详情页返回触发的刷新必须静默：一旦 loading=true，网格会被
            // CircularProgressIndicator 整个替换掉，网格一销毁滚动状态跟着重置，
            // 回到本页就跳回顶部——"移动完书回来位置不对"的另一半原因在这里。
            if (showLoading || (books.isEmpty() && folders.isEmpty())) loading = true
            val loaded = withContext(Dispatchers.IO) {
                // 一次批量算卡片：旧写法是每个子文件夹各查一次「子树全部 url + 整库 Book 对象」，
                // 库里书一多，打开/切换目录就要等好几秒，期间阅读页也跟着卡。
                val rows = repository.folderShelfCards(
                    parentId = queryFolderId,
                    previewLimit = 4,
                ).map { card ->
                    val folder = card.folder
                    val cover = coverOverrides[folder.id]
                        ?: card.cover.also {
                            if (it != null) coverOverrides[folder.id] = it
                        }
                    FolderRow(
                        folder = folder,
                        bookCount = card.bookCount,
                        cover = cover,
                        previewBooks = card.previewBooks,
                    )
                }
                val list = if (queryMode == BooksMode.UNCLASSIFIED) {
                    repository.unclassifiedBooks()
                } else {
                    repository.booksIn(queryFolderId, includeDescendants = false)
                }
                rows to list
            }
            // 已有更新的请求在路上（或已切走目录/视图）：丢弃本次结果，绝不回写
            if (seq != reloadSeq) return@launch
            if (currentFolderId != queryFolderId || booksMode != queryMode) return@launch
            folders = loaded.first
            books = loaded.second
            loading = false
        }
    }

    LaunchedEffect(currentFolderId, booksMode) { reload(showLoading = true) }

    // 从别处（书架菜单）导入后再回到本页，页面可能还停在旧数据上，回到前台就重查一次
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                // 从阅读器退回时，Activity 的返回动画还在走。这会儿重查会让网格整体重排、
                // 每张封面重建请求，全压在动画上——等动画收尾再刷新。延迟期间界面保持原样，
                // 也不会出现"先闪一下旧列表再跳"。
                scope.launch {
                    delay(250)
                    reload()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun dropInto(folder: BookFolder, bookUrl: String) {
        scope.launch {
            // 拖放/弹窗里的文件夹可能是打开瞬间的快照，期间被删掉的话写入会抛外键异常，
            // rememberCoroutineScope 里未捕获会直接崩
            runCatching {
                withContext(Dispatchers.IO) {
                    repository.addBooksToFolder(listOf(bookUrl), folder.id)
                }
            }.onSuccess {
                coverOverrides.remove(folder.id)
                snackbar.showSnackbar("已放入「${folder.name}」")
            }.onFailure { e ->
                snackbar.showSnackbar("放入失败：「${folder.name}」（${e.message ?: e.javaClass.simpleName}）")
            }
            reload()
        }
    }

    // 整目录导入
    val dirLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            val result = withContext(Dispatchers.IO) {
                runCatching { repository.importDirectory(uri, currentFolderId) }
            }
            importing = false
            result.onSuccess { r ->
                val extra = buildString {
                    if (r.unreadableDirs > 0) append("，${r.unreadableDirs} 个目录无权限已跳过")
                    if (r.unclassified > 0) append("，${r.unclassified} 本未归入文件夹（书已在书架）")
                }
                val where = if (r.folderName.isNotBlank() && r.imported > 0) " → 书库「${r.folderName}」" else ""
                snackbar.showSnackbar(
                    "导入完成：成功 ${r.imported} 本$where，跳过 ${r.skipped}，失败 ${r.failed}$extra"
                )
                reload()
            }.onFailure {
                snackbar.showSnackbar("导入失败：${it.javaClass.simpleName} ${it.message ?: it.localizedMessage}")
            }
        }
    }

    // 文件夹图片选择
    val coverLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val target = coverTarget
        coverTarget = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        scope.launch {
            // 不把相册原图 URI 直接塞进数据库：原图动辄十几 MB，每次画封面都要整张读一遍，
            // 临时授权在进程重启后还会失效。先压成 1440px 的私有副本，存副本路径。
            val storedPath = io.legado.app.utils.CoverImageStore.saveFromUri(context, uri)
            if (storedPath == null) {
                snackbar.showSnackbar("封面读取失败，换一张图片试试")
                return@launch
            }
            withContext(Dispatchers.IO) {
                runCatching { repository.setCover(target.id, storedPath) }
            }
            coverOverrides.remove(target.id)
            snackbar.showSnackbar("已设置「${target.name}」的封面")
            reload()
        }
    }

    var menuExpanded by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }

    fun collectFinished() {
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                runCatching {
                    // 收进常驻的「已读」文件夹：手动按钮原本会另建一个「已读完」，
                    // 判定条件与常驻文件夹完全相同，结果同一批书被塞进两处。
                    repository.collectFinishedTo(BookFolder.ID_READ)
                }.getOrDefault(0)
            }
            snackbar.showSnackbar(
                if (count > 0) "已把 $count 本读完的书收进「已读完」"
                else "没有找到已读完的书"
            )
            reload()
        }
    }

    // 目标样式：顶部只有标题 + 搜索图标 + 更多菜单，下面直接是 3 列书籍网格。
    // 不再有搜索框、未分类行、空状态大卡片、分节标题和浮动按钮。
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        pathStack.lastOrNull()?.second ?: "我的书库",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (pathStack.isEmpty()) onBack()
                        else {
                            pathStack = pathStack.dropLast(1)
                            currentFolderId = pathStack.lastOrNull()?.first ?: BookFolder.ROOT_ID
                            booksMode = BooksMode.FOLDER
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { searchVisible = !searchVisible }) {
                        Icon(Icons.Default.Search, contentDescription = "搜索")
                    }
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "更多")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("新建文件夹") },
                            leadingIcon = { Icon(Icons.Default.CreateNewFolder, null) },
                            onClick = {
                                menuExpanded = false
                                showCreateDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("导入目录") },
                            leadingIcon = { Icon(Icons.Default.DriveFileMove, null) },
                            enabled = !importing,
                            onClick = {
                                menuExpanded = false
                                dirLauncher.launch(null)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("收集已读完") },
                            leadingIcon = { Icon(Icons.Default.DoneAll, null) },
                            onClick = {
                                menuExpanded = false
                                collectFinished()
                            },
                        )
                        // 存量封面瘦身：老版本「换封面」是原样复制原图，
                        // 用户塞进去的高清图会让每次画封面都读一遍十几 MB。
                        DropdownMenuItem(
                            text = { Text("压缩封面图") },
                            onClick = {
                                menuExpanded = false
                                scope.launch {
                                    launch { snackbar.showSnackbar("正在压缩封面，请稍候…") }
                                    val shrunk = CoverImageStore.shrinkExistingCovers(context)
                                    snackbar.showSnackbar(
                                        if (shrunk > 0) "已压小 $shrunk 张封面"
                                        else "封面已经是小图，无需压缩"
                                    )
                                }
                            },
                        )
                    }
                }
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // 搜索框只在点了搜索图标才出现，平时不占屏
            if (searchVisible) {
                OutlinedTextField(
                    value = searchKey,
                    onValueChange = { key ->
                        searchKey = key
                        searchJob?.cancel()
                        if (key.isBlank()) {
                            searchResult = emptyList()
                            searching = false
                        } else {
                            searching = true
                            searchJob = scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    repository.searchLocalBooks(key)
                                }
                                if (key == searchKey) {
                                    searchResult = result
                                    searching = false
                                }
                            }
                        }
                    },
                    label = { Text("搜索本地书库（书名/作者/文件名/标签）") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            if (importing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("正在导入目录，请稍候…")
                }
            }

            if (loading) {
                Box(Modifier.fillMaxSize()) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
            } else {
                val shownBooks = if (searching) searchResult else books
                // 本地书库定制：书被移走（移到别的文件夹 / 详情页删除）后按 key 重新对齐。
                // 网格的滚动位置是「index + 偏移」，列表少一本，同一个 index 就指到别人身上，
                // 返回本页时整屏错位。记住首可见项的 key 与偏移，增删后按 key 回到原位；
                // 若那本书自己没了，就退到它下面最近的一本还在的书。
                val gridState = rememberLazyGridState()
                val entryKeys = remember(folders, shownBooks, searching) {
                    (if (searching) emptyList() else folders.map { "folder_${it.folder.id}" }) +
                        shownBooks.map { "book_${it.bookUrl}" }
                }
                val scrollAnchor = remember { FolderScrollAnchor() }
                // 只在「滚动停止」时记一次锚点。旧写法用 snapshotFlow 盯着 layoutInfo，
                // 它在滚动时每帧都变，等于每帧在主线程遍历可见项并分配一个 Pair ——
                // 与书架第 22 轮修掉的是同一处开销，这里是漏网的那份。
                LaunchedEffect(gridState) {
                    snapshotFlow { gridState.isScrollInProgress }
                        .distinctUntilChanged()
                        .collect { scrolling ->
                            if (scrolling) return@collect
                            val first = gridState.layoutInfo.visibleItemsInfo.firstOrNull()
                            val key = first?.key as? String ?: return@collect
                            scrollAnchor.key = key
                            scrollAnchor.offset = -first.offset.y
                        }
                }
                LaunchedEffect(entryKeys) {
                    val previous = scrollAnchor.keys
                    scrollAnchor.keys = entryKeys
                    val anchorKey = scrollAnchor.key ?: return@LaunchedEffect
                    // 只处理增删，顺序调整不插手
                    if (previous.isEmpty() || previous.toSet() == entryKeys.toSet()) {
                        return@LaunchedEffect
                    }
                    // 先建索引再查：旧写法是 previous.drop().firstNotNullOfOrNull { entryKeys.indexOf(it) }
                    // 的嵌套线性查找，几千本书时是主线程几百毫秒的纯字符串比较。
                    val indexByKey = HashMap<String, Int>(entryKeys.size)
                    entryKeys.forEachIndexed { i, k -> indexByKey[k] = i }
                    val index = indexByKey[anchorKey]
                    if (index != null) {
                        gridState.scrollToItem(index, scrollAnchor.offset)
                    } else {
                        val oldIndex = previous.indexOf(anchorKey)
                        if (oldIndex >= 0) {
                            val neighbour = previous.asSequence()
                                .drop(oldIndex + 1)
                                .mapNotNull { indexByKey[it] }
                                .firstOrNull()
                            if (neighbour != null) gridState.scrollToItem(neighbour, 0)
                        }
                    }
                }
                // 文件夹与书籍统一网格排布；空态只给一行小字，不摆大卡片
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = gridState,
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (!searching) {
                        items(folders, key = { "folder_${it.folder.id}" }) { row ->
                            val folder = row.folder
                            FolderGridCard(
                                folder = folder,
                                bookCount = row.bookCount,
                                previewBooks = row.previewBooks,
                                cover = row.cover,
                                onClick = {
                                    pathStack = pathStack + (folder.id to folder.name)
                                    currentFolderId = folder.id
                                    booksMode = BooksMode.FOLDER
                                },
                                onRename = { renameTarget = folder },                                onSetCover = {
                                    coverTarget = folder
                                    coverLauncher.launch("image/*")
                                },
                                onCyclePolicy = {
                                    val next = when (folder.coverPolicy) {
                                        BookFolder.POLICY_COLLAGE -> BookFolder.POLICY_FIRST_BOOK
                                        BookFolder.POLICY_FIRST_BOOK -> BookFolder.POLICY_RANDOM
                                        BookFolder.POLICY_RANDOM -> BookFolder.POLICY_COLLAGE
                                        else -> BookFolder.POLICY_COLLAGE
                                    }
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            repository.setCoverPolicy(folder.id, next)
                                        }
                                        coverOverrides.remove(folder.id)
                                        reload()
                                    }
                                },
                                onShuffle = {
                                    scope.launch {
                                        val next = withContext(Dispatchers.IO) {
                                            repository.resolveCover(folder, exclude = row.cover)
                                        }
                                        if (next != null) {
                                            // 写进仓库层：书架首页与文件夹页各有一份 remember 缓存，
                                            // 只写本地 map 的话回书架就退回取模那张，「换一张」白点。
                                            setRandomCoverOverride(folder.id, next)
                                            coverOverrides[folder.id] = next
                                        }
                                        reload()
                                    }
                                },
                                onDelete = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            runCatching { repository.delete(folder.id) }
                                        }
                                        coverOverrides.remove(folder.id)
                                        snackbar.showSnackbar("已删除「${folder.name}」（书籍本身保留）")
                                        reload()
                                    }
                                }
                            )
                        }
                    }

                    items(shownBooks, key = { "book_${it.bookUrl}" }) { book ->
                        // 目标样式：与书架同款的封面 + 书名 + 未读角标。
                        // 长按进详情/归类，不再有拖拽——拖拽在实机上始终无法起拖，
                        // 归类统一走「归类」模式里的点选。
                        BookItem(
                            settings = bookshelfSettings,
                            customTagColors = persistentListOf(),
                            bookUi = book.toShelfItem().toUiItem(),
                            layoutMode = 1,
                            gridStyle = 0,
                            titleCenter = true,
                            titleMaxLines = 2,
                            onClick = {
                                context.startActivity(
                                    MainIntent.createReadBookIntent(context, bookUrl = book.bookUrl)
                                )
                            },
                            onLongClick = {
                                // 本地书库定制：与外层书架对齐——长按一律进详情页。
                                // 删除、移到文件夹都在详情页里做，文件夹内不再另开一套归类面板，
                                // 否则「书架长按进详情、文件夹长按弹归类」两套心智模型互相打架。
                                context.startActivity(
                                    MainIntent.createBookInfoIntent(
                                        context = context,
                                        name = book.name,
                                        author = book.author,
                                        bookUrl = book.bookUrl,
                                        origin = book.origin,
                                        coverPath = book.coverUrl,
                                    )
                                )
                            },
                        )
                    }

                    if (folders.isEmpty() && shownBooks.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                if (searching) "没有匹配的书" else "这里还没有内容",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }


    if (showCreateDialog) {
        NameDialog(
            title = "新建文件夹",
            initial = "",
            onConfirm = { name ->
                showCreateDialog = false
                scope.launch {
                    val err = withContext(Dispatchers.IO) {
                        runCatching { repository.create(name, currentFolderId) }.exceptionOrNull()
                    }
                    if (err != null) snackbar.showSnackbar("新建失败：${err.message}")
                    reload()
                }
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    renameTarget?.let { target ->
        NameDialog(
            title = "重命名文件夹",
            initial = target.name,
            onConfirm = { name ->
                renameTarget = null
                scope.launch {
                    val err = withContext(Dispatchers.IO) {
                        runCatching { repository.rename(target.id, name) }.exceptionOrNull()
                    }
                    if (err != null) snackbar.showSnackbar("改名失败：${err.message}")
                    reload()
                }
            },
            onDismiss = { renameTarget = null }
        )
    }

}

private fun policyLabel(policy: Int): String = when (policy) {
    BookFolder.POLICY_COLLAGE -> "四宫格"
    BookFolder.POLICY_RANDOM -> "随机"
    BookFolder.POLICY_CUSTOM -> "自定义"
    else -> "首本"
}

@Composable
private fun SearchResultList(
    books: List<Book>,
    onClear: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "找到 ${books.size} 本",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onClear) { Text("清除") }
        }
        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            lazyListItems(books, key = { it.bookUrl }) { book ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CoilBookCover(
                            name = book.name,
                            author = book.author,
                            path = book.getDisplayCover(),
                            radius = 4.dp,
                            modifier = Modifier
                                .width(40.dp)
                                .height(56.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                book.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                book.author.ifBlank { book.originName },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("名称") }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank()
            ) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

/**
 * 本地书库定制：文件夹网格卡片（目标样式）。
 *
 * 2x2 封面拼贴 + 组名 + 左下角数量角标，与书架首页的文件夹卡片观感一致；
 * 长按弹出改名 / 图片 / 封面策略 / 删除菜单。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderGridCard(
    folder: BookFolder,
    bookCount: Int,
    previewBooks: List<BookUiItem>,
    cover: String?,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onSetCover: () -> Unit,
    onCyclePolicy: () -> Unit,
    onShuffle: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { menuExpanded = true }
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.7f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (cover != null) {
                    CoilBookCover(
                        name = folder.name,
                        author = null,
                        path = cover,
                        radius = 8.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    // 2x2 拼贴：与书架首页文件夹卡片一致
                    Column(Modifier.fillMaxSize()) {
                        Row(Modifier.weight(1f)) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(1.dp)
                            ) {
                                previewBooks.getOrNull(0)?.let {
                                    CoilBookCover(
                                        name = it.book.name,
                                        author = it.book.author,
                                        path = it.book.getDisplayCover(),
                                        radius = 0.dp,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(1.dp)
                            ) {
                                previewBooks.getOrNull(1)?.let {
                                    CoilBookCover(
                                        name = it.book.name,
                                        author = it.book.author,
                                        path = it.book.getDisplayCover(),
                                        radius = 0.dp,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                        Row(Modifier.weight(1f)) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(1.dp)
                            ) {
                                previewBooks.getOrNull(2)?.let {
                                    CoilBookCover(
                                        name = it.book.name,
                                        author = it.book.author,
                                        path = it.book.getDisplayCover(),
                                        radius = 0.dp,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(1.dp)
                            ) {
                                previewBooks.getOrNull(3)?.let {
                                    CoilBookCover(
                                        name = it.book.name,
                                        author = it.book.author,
                                        path = it.book.getDisplayCover(),
                                        radius = 0.dp,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                }
                // 左下角数量角标
                Text(
                    text = "$bookCount 本",
                    style = MaterialTheme.typography.labelSmall,
                    color = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .background(
                            androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f),
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
            Text(
                text = folder.name,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            )
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("改名") },
                leadingIcon = { Icon(Icons.Default.Edit, null) },
                onClick = { menuExpanded = false; onRename() },
            )
            DropdownMenuItem(
                text = { Text("设置图片") },
                leadingIcon = { Icon(Icons.Default.Image, null) },
                onClick = { menuExpanded = false; onSetCover() },
            )
            DropdownMenuItem(
                text = { Text("封面：${policyLabel(folder.coverPolicy)}") },
                leadingIcon = { Icon(Icons.Default.Folder, null) },
                onClick = { menuExpanded = false; onCyclePolicy() },
            )
            if (folder.coverPolicy == BookFolder.POLICY_RANDOM) {
                DropdownMenuItem(
                    text = { Text("换一张封面") },
                    leadingIcon = { Icon(Icons.Default.Casino, null) },
                    onClick = { menuExpanded = false; onShuffle() },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("删除文件夹") },
                leadingIcon = { Icon(Icons.Default.Delete, null) },
                onClick = { menuExpanded = false; onDelete() },
            )
        }
    }
}


/**
 * 文件夹内网格的滚动锚点：首可见项的 key、它的顶部偏移（px），以及上一轮的完整 key 序列。
 *
 * 网格按 index 恢复滚动位置，书被移走一本就会整体错位；本类只服务于「列表增删后按 key 纠正」。
 */
private class FolderScrollAnchor {
    var key: String? = null
    var offset: Int = 0
    var keys: List<String> = emptyList()
}
