package io.legado.app.ui.main.bookshelf

import android.content.ClipData
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.core.ui.bookshelf.BookshelfHeader
import io.legado.app.core.ui.bookshelf.BookshelfHeaderBook
import io.legado.app.core.ui.bookshelf.diagonalBookshelfHeaderHeight
import io.legado.app.core.ui.bookshelf.dimensionalBookshelfHeight
import io.legado.app.core.ui.bookshelf.rememberDiagonalHeaderViewportHeight
import io.legado.app.data.entities.BookGroup
import io.legado.app.domain.model.PrivateUnlockTarget
import io.legado.app.domain.model.settings.BookshelfHeaderStyle
import io.legado.app.domain.model.settings.BookshelfSettings
import io.legado.app.help.security.BiometricUnlockLauncher
import io.legado.app.ui.main.bookCoverSharedElementKey
import io.legado.app.ui.theme.ComposeEngine
import io.legado.app.ui.main.LocalMainPageIndex
import io.legado.app.ui.main.LocalMainPagerBottomBarState
import io.legado.app.ui.main.LocalMainPagerTopBarHost
import io.legado.app.ui.main.MainPagerBottomTabBar
import io.legado.app.ui.main.MainPagerPageChromeEffect
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.LocalBottomOverlayPadding
import io.legado.app.ui.theme.adaptiveContentPaddingBookshelf
import io.legado.app.ui.theme.adaptiveContentPaddingBookshelfCoverGrid
import io.legado.app.ui.theme.adaptiveHorizontalPadding
import io.legado.app.ui.theme.bookshelfCoverGridSidePadding
import io.legado.app.ui.theme.extendIntoHorizontalPadding
import io.legado.app.ui.widget.components.ActionItem
import io.legado.app.ui.widget.components.AppPullToRefresh
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.AppTextField
import io.legado.app.ui.widget.components.EmptyMessage
import io.legado.app.ui.widget.components.SearchBar
import io.legado.app.data.entities.BookFolder
import io.legado.app.data.repository.BookFolderRepository
import io.legado.app.ui.book.folder.BookFolderActivity
import io.legado.app.ui.widget.components.SelectionBottomBar
import io.legado.app.ui.widget.components.alert.AppAlertDialog
import io.legado.app.ui.widget.components.card.NormalCard
import io.legado.app.ui.widget.components.card.TextCard
import io.legado.app.ui.widget.components.checkBox.AppCheckbox

import io.legado.app.ui.widget.components.filePicker.FilePickerSheet
import io.legado.app.ui.widget.components.icon.AppIcon
import io.legado.app.ui.widget.components.icon.AppIcons
import io.legado.app.ui.widget.components.image.cover.bookshelfSharedCoverSourceId
import io.legado.app.ui.widget.components.importComponents.SourceInputDialog
import io.legado.app.ui.widget.components.lazylist.FastScrollLazyVerticalGrid
import io.legado.app.ui.widget.components.list.TopFloatingStickyItem
import io.legado.app.ui.widget.components.log.AppLogSheet
import io.legado.app.ui.widget.components.privacy.PrivateLockedPage
import io.legado.app.ui.widget.components.privacy.findFragmentActivity
import io.legado.app.ui.widget.components.progressIndicator.AppCircularProgressIndicator
import io.legado.app.ui.widget.components.reorderAccessibility
import io.legado.app.ui.widget.components.tabRow.AppTabRow
import io.legado.app.ui.widget.components.tabRow.AppTabRowIconButton
import io.legado.app.ui.widget.components.text.AppText
import io.legado.app.ui.widget.components.topbar.GlassMediumFlexibleTopAppBar
import io.legado.app.ui.widget.components.topbar.GlassTopAppBarDefaults
import io.legado.app.ui.widget.components.topbar.GlassTopAppBarScrollBehavior
import io.legado.app.ui.widget.components.menu.AppAction
import io.legado.app.ui.widget.components.menu.AppActionGroup
import io.legado.app.ui.widget.components.menu.AppActionMenu
import io.legado.app.ui.widget.components.topbar.TopBarActionButton
import io.legado.app.ui.theme.isMiuixHyperOs4Enabled
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import org.koin.androidx.compose.koinViewModel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

@OptIn(
    ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class,
    ExperimentalAnimationApi::class
)
@Composable
fun BookshelfRouteScreen(
    viewModel: BookshelfViewModel = koinViewModel(),
    scrollToTopRequest: Long = 0L,
    onScrollToTopRequestHandled: (Long) -> Unit = {},
    onBookClick: (BookShelfItem, String?) -> Unit,
    onBookLongClick: (book: BookShelfItem, sharedCoverKey: String?) -> Unit,
    onNavigateToSearch: (String) -> Unit,
    onNavigateToLocalImport: () -> Unit,
    onNavigateToCache: (Long) -> Unit,
    onNavigateToSettings: () -> Unit = {},
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val allGroups by viewModel.allGroupsFlow.collectAsStateWithLifecycle()
    // 打开书籍会立刻把最后阅读时间落库，排序随之变化：退场动画期间若让书架跟着重排，
    // 正参与共享转场的封面会和它所在的格子错位。因此只在「转场目标是离开书架」时渲染
    // 离开前那一版列表；目标一旦回到可见（正常返回、预测性返回都算），立刻恢复用最新
    // 排序 —— 重排发生在书架不可见的时候，回到书架时看到的已经是排好的结果。
    val transition = animatedVisibilityScope?.transition
    // 判据是「目标不再是可见」而不是「已经退完」：打开书会立刻落库最后阅读时间，列表 Flow
    // 在**动画进行中**就重发一次。用 PostExit 的话整块网格正好在动画那 420ms 里跟着重排、
    // 每张封面重建 Coil 请求——用户看到的「从书架打开卡、从详情页打开丝滑」差的就是这一条。
    val isLeavingShelf = transition != null && transition.targetState != EnterExitState.Visible
    // 返回方向同理：从阅读页退回时有一段 600ms 的交叉淡入，这段时间书架正在被画。
    // 阅读进度落库会让列表重排、封面请求重建，全挤在淡入里就成了「退出很卡」。
    // 所以淡入期间也沿用离开前那一版，等转场彻底结束再切到最新状态。
    val isEnteringShelf = transition != null && transition.currentState != EnterExitState.Visible
    val isShelfTransitioning = isLeavingShelf || isEnteringShelf
    LaunchedEffect(isShelfTransitioning) {
        if (isShelfTransitioning) return@LaunchedEffect
        // 可见期间持续跟随最新状态，快照因此不会残留成过期版本（例如点了私密书但没跳转）
        snapshotFlow { state }.collect { BookshelfStateSnapshot.state = it }
    }
    val shelfSnapshot = BookshelfStateSnapshot.state
    BookshelfScreen(
        uiState = if (isShelfTransitioning && shelfSnapshot != null) shelfSnapshot else state,
        shelfTransitionSettled = !isShelfTransitioning,
        onIntent = viewModel::onIntent,
        effects = viewModel.effects,
        allGroups = allGroups,
        scrollToTopRequest = scrollToTopRequest,
        onScrollToTopRequestHandled = onScrollToTopRequestHandled,
        onBookClick = onBookClick,
        onBookLongClick = onBookLongClick,
        onNavigateToSearch = onNavigateToSearch,
        onNavigateToLocalImport = onNavigateToLocalImport,
        onNavigateToCache = onNavigateToCache,
        onNavigateToSettings = onNavigateToSettings,
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
    )
}

@OptIn(
    ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class,
    ExperimentalAnimationApi::class
)
@Composable
fun BookshelfScreen(
    uiState: BookshelfUiState,
    onIntent: (BookshelfIntent) -> Unit,
    effects: kotlinx.coroutines.flow.Flow<BookshelfEffect>,
    allGroups: List<io.legado.app.data.entities.BookGroup>,
    // 转场（从阅读页/详情页返回）是否已经结束。没结束时先别拉文件夹/归类状态：
    // 结果一回来就会换 key 重排网格，正好撞在淡入动画上。
    shelfTransitionSettled: Boolean = true,
    scrollToTopRequest: Long = 0L,
    onScrollToTopRequestHandled: (Long) -> Unit = {},
    onBookClick: (BookShelfItem, String?) -> Unit,
    onBookLongClick: (book: BookShelfItem, sharedCoverKey: String?) -> Unit,
    onNavigateToSearch: (String) -> Unit,
    onNavigateToLocalImport: () -> Unit,
    onNavigateToCache: (Long) -> Unit,
    // 私密功能需要本地密码，未设置时引导去设置页
    onNavigateToSettings: () -> Unit = {},
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val scope = rememberCoroutineScope()

    ReportDrawnWhen { !uiState.isInitialLoading }

    val clipboardManager = LocalClipboard.current
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // ---- 本地书库定制：拖拽归类模式 ----
    val bookFolderRepository = koinInject<BookFolderRepository>()
    val libraryPrefs = context.getSharedPreferences(
        "local_library", android.content.Context.MODE_PRIVATE
    )
    var dragClassifyMode by remember {
        mutableStateOf(libraryPrefs.getBoolean("drag_classify_mode", false))
    }
    var classifyTargetBookUrl by remember { mutableStateOf<String?>(null) }
    var folderImportRunning by remember { mutableStateOf(false) }
    // 导入/归类成功后自增，驱动首页文件夹卡片重新加载计数
    var libraryTick by remember { mutableStateOf(0) }
    // 已归入任意文件夹的 bookUrl。首页只展示未归类的书——书进了文件夹就只在该文件夹里出现，
    // 否则同一本书会在首页和文件夹里各出现一次，文件夹就失去意义。
    // 初值取上次的结果：否则回到书架的第一帧会把已归类的书也画出来，等查询回来再抽走，
    // 下面的内容整体上移一截——从详情页/文件夹页返回时的"位置不对"有相当一部分来自这里。
    var classifiedUrls by remember { mutableStateOf(ClassifiedBookUrlsCache.urls) }
    LaunchedEffect(libraryTick, shelfTransitionSettled) {
        // 返回时的淡入没走完先不查：结果回来会抽走刚归类的书、让整屏上移，
        // 正好叠在转场动画上。等 settled 再一次性对齐。
        if (!shelfTransitionSettled) return@LaunchedEffect
        val fresh = withContext(Dispatchers.IO) {
            runCatching { bookFolderRepository.classifiedBookUrls() }.getOrDefault(emptySet())
        }
        classifiedUrls = fresh
        ClassifiedBookUrlsCache.urls = fresh
    }
    // 从阅读页 / 文件夹内页返回时，首页要反映最新的归类状态；但同样要等转场结束，
    // 否则会在淡入过程中重排网格。
    var shelfResumeTick by remember { mutableStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        shelfResumeTick++
    }
    LaunchedEffect(shelfResumeTick, shelfTransitionSettled) {
        if (shelfResumeTick == 0 || !shelfTransitionSettled) return@LaunchedEffect
        // 从文件夹页这类 Activity 返回时没有 Nav3 转场可作为判据，让出一小段时间再刷新，
        // 别让重查结果正好落在返回动画的第一帧上
        delay(180)
        libraryTick++
    }
    val folderImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            folderImportRunning = true
            val result = runCatching { bookFolderRepository.importDirectory(uri) }
            folderImportRunning = false
            result.onSuccess {
                val extra = buildString {
                    if (it.unreadableDirs > 0) append("，${it.unreadableDirs} 个目录无权限已跳过")
                    if (it.unclassified > 0) append("，${it.unclassified} 本未归入文件夹（书已在书架）")
                }
                val where = if (it.folderName.isNotBlank() && it.imported > 0) " → 书库「${it.folderName}」" else ""
                snackbarHostState.showSnackbar(
                    "导入完成：成功 ${it.imported} 本$where，跳过 ${it.skipped}，失败 ${it.failed}$extra"
                )
                if (it.imported > 0) libraryTick++
            }.onFailure {
                snackbarHostState.showSnackbar("导入失败：${it.javaClass.simpleName} ${it.message ?: it.localizedMessage}")
            }
        }
    }

    fun setDragClassifyMode(enabled: Boolean) {
        dragClassifyMode = enabled
        libraryPrefs.edit().putBoolean("drag_classify_mode", enabled).apply()
    }

    // 资源串在 composable 作用域内解析：LocalContext.current.getString 不感知配置变化，
    // 语言/字体缩放切换后可能拿到过期值（LocalContextGetResourceValueCall）。
    val unlockTitle = stringResource(R.string.private_unlock_title)
    val unlockSubtitle = stringResource(R.string.private_unlock_subtitle)
    val unlockUsePassword = stringResource(R.string.private_unlock_use_password)

    /** 系统生物验证框必须由 FragmentActivity 承载；拿不到宿主就直接用应用内密码 */
    fun launchBiometricUnlock(target: PrivateUnlockTarget) {
        val activity = context.findFragmentActivity()
        if (activity == null) {
            onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.PrivatePassword(target)))
            return
        }
        BiometricUnlockLauncher.launch(
            activity = activity,
            title = unlockTitle,
            subtitle = unlockSubtitle,
            negativeButtonText = unlockUsePassword,
            onPassword = { password ->
                onIntent(BookshelfIntent.UnlockPrivateWithBiometricPassword(target, password))
            },
            onFallback = {
                onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.PrivatePassword(target)))
            },
            onError = { message ->
                scope.launch { snackbarHostState.showSnackbar(message) }
            },
        )
    }

    /**
     * 点击脱敏的私密书籍：等同于点了一次"验证"。
     *
     * 验证通过后由 ViewModel 打开阅读，而不是在这里直接调 onBookClick——解锁是异步的，
     * 要等列表重新包含这本书再打开，否则事件会早于状态更新而丢失。
     */
    val requestBookUnlock: (String) -> Unit = { bookUrl ->
        onIntent(BookshelfIntent.RequestPrivateUnlock(PrivateUnlockTarget.Book(bookUrl)))
    }

    /**
     * 打开书籍的统一出口。
     *
     * 不在这里撤销授权：撤销的所有权已经移到阅读器入口的私密闸门——
     * 它是"授权存活到离开阅读器为止"的唯一事实来源。在这里提前撤销会让紧随其后的
     * 闸门把刚验证过的用户再拦一次。
     */
    val openBook: (BookShelfItem, String?) -> Unit = { book, sharedCoverKey ->
        // 归类模式下点书弹出「放入文件夹」选择框，不打开阅读器
        if (dragClassifyMode) {
            classifyTargetBookUrl = book.bookUrl
        } else {
            onBookClick(book, sharedCoverKey)
        }
    }

    LaunchedEffect(Unit) {
        effects.collect { effect ->
            when (effect) {
                is BookshelfEffect.ShowSnackbar -> {
                    val result = snackbarHostState.showSnackbar(
                        message = effect.message,
                        actionLabel = effect.actionLabel,
                        withDismissAction = true
                    )
                    if (result == SnackbarResult.ActionPerformed && effect.url != null) {
                        clipboardManager.setClipEntry(
                            ClipEntry(
                                ClipData.newPlainText(
                                    "url",
                                    effect.url
                                )
                            )
                        )
                    }
                }

                is BookshelfEffect.RequestBiometricUnlock -> launchBiometricUnlock(effect.target)

                BookshelfEffect.NavigateToLocalPasswordSettings -> onNavigateToSettings()
            }
        }
    }

    // 解锁是"一致性关键"的动作：等这本书不再是锁定态、且重新出现在列表里之后再打开，
    // 否则事件会早于状态更新而丢失。
    //
    // 两个坑都在 key 与判定上：
    // 1. privateAccess 必须进 key。"每次都要验证"频率下，验证成功只把目标写进
    //    grantedBookUrls，列表内容一眼不变——只拿列表当 key 的话这次授权压根不会触发重启；
    // 2. 判定用"这本书还锁不锁"而不是 privateAccess.isUnlocked，后者的只在
    //    "本次进程验证一次"频率下才置位，用它当门槛会让"每次都要验证"的用户永远打不开。
    LaunchedEffect(
        uiState.pendingOpenBookUrl,
        uiState.privateAccess,
        uiState.items,
        uiState.visibleGroupBooks
    ) {
        val url = uiState.pendingOpenBookUrl ?: return@LaunchedEffect
        val bookUi = uiState.items.firstOrNull { it.book.bookUrl == url }
            ?: uiState.visibleGroupBooks[uiState.selectedGroupId]
                ?.firstOrNull { it.book.bookUrl == url }
            ?: return@LaunchedEffect
        if (uiState.isBookLocked(bookUi)) return@LaunchedEffect
        onIntent(BookshelfIntent.ConsumePendingOpenBook)
        openBook(bookUi.book, null)
    }

    LaunchedEffect(uiState.pendingUploadUrl) {
        val url = uiState.pendingUploadUrl ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = "上传成功: $url",
            actionLabel = "复制链接",
            withDismissAction = true,
        )
        if (result == SnackbarResult.ActionPerformed) {
            clipboardManager.setClipEntry(
                ClipEntry(ClipData.newPlainText("url", url))
            )
        }
        onIntent(BookshelfIntent.UploadResultConsumed)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            uri?.let {
                val groupId = uiState.groups.getOrNull(uiState.selectedGroupIndex)?.groupId ?: -1L
                onIntent(BookshelfIntent.ImportFromUri(it, groupId))
            }
        }
    )

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = { uri ->
            uri?.let { onIntent(BookshelfIntent.ExportToUri(it, uiState.items)) }
        }
    )

    val activeOverlay = uiState.activeOverlay
    val showGroupMenu = activeOverlay == BookshelfOverlay.GroupMenu
    val isEditMode = uiState.isEditMode
    val selectedBookUrls = uiState.selectedBookUrls
    val isInFolderRoot = uiState.isInFolderRoot
    val bookGroupStyle = uiState.bookGroupStyle

    val transitionState = remember { SeekableTransitionState(isInFolderRoot) }
    val folderTransition = rememberTransition(transitionState, label = "FolderTransition")
    LaunchedEffect(isInFolderRoot) {
        if (transitionState.targetState != isInFolderRoot) {
            transitionState.animateTo(isInFolderRoot)
        }
    }

    val groupOrderKey = remember(uiState.groups) { uiState.groups.map { it.groupId } }
    val pagerState = key(groupOrderKey) {
        rememberPagerState(
            initialPage = uiState.selectedGroupIndex.coerceAtLeast(0),
            pageCount = { uiState.groups.size }
        )
    }
    val folderGridState = rememberLazyGridState()
    val standaloneSearchGridState = rememberLazyGridState()
    val groupGridStates = mutableMapOf<Long, LazyGridState>()
    uiState.groups.forEach { group ->
        key(group.groupId) {
            groupGridStates[group.groupId] = rememberLazyGridState()
        }
    }
    var revealHeaderForGroup by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(revealHeaderForGroup, uiState.settings.headerStyle) {
        val groupId = revealHeaderForGroup ?: return@LaunchedEffect
        if (uiState.settings.headerStyle == BookshelfHeaderStyle.Hidden) return@LaunchedEffect
        val grid = groupGridStates[groupId]
        if (grid != null && grid.firstVisibleItemIndex <= 1 && grid.firstVisibleItemScrollOffset == 0) {
            grid.requestScrollToItem(0)
        }
        revealHeaderForGroup = null
    }
    val latestGroups by rememberUpdatedState(uiState.groups)
    val latestSelectedGroupId by rememberUpdatedState(uiState.selectedGroupId)

    LaunchedEffect(uiState.selectedGroupIndex, uiState.groups.size) {
        if (uiState.groups.isNotEmpty()
            && uiState.selectedGroupIndex in uiState.groups.indices
            && pagerState.currentPage != uiState.selectedGroupIndex
        ) {
            pagerState.scrollToPage(uiState.selectedGroupIndex)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val groups = latestGroups
                if (groups.isNotEmpty() && page in groups.indices) {
                    val targetGroupId = groups[page].groupId
                    if (latestSelectedGroupId != targetGroupId) {
                        onIntent(BookshelfIntent.ChangeGroup(targetGroupId))
                    }
                }
            }
    }

    // pagerState.settledPage 是高频快照读，留在 derivedStateOf 内以免扩散到整个 Screen 作用域；
    // remember 的 key 必须覆盖 lambda 读到的 uiState 字段，否则会永久缓存首次组合的 uiState。
    val currentTabGroupId by remember(uiState.groups) {
        derivedStateOf {
            uiState.groups.getOrNull(pagerState.settledPage)?.groupId ?: BookGroup.IdAll
        }
    }
    val searchGroupExists =
        uiState.allGroups.any { it.groupId == uiState.selectedGroupId }
    val currentGroupId by remember(uiState.isSearch, uiState.selectedGroupId, searchGroupExists) {
        derivedStateOf {
            if (uiState.isSearch && searchGroupExists) {
                uiState.selectedGroupId
            } else {
                currentTabGroupId
            }
        }
    }
    val isUsingStandaloneSearchGroup by remember(uiState.isSearch, uiState.groups) {
        derivedStateOf {
            uiState.isSearch && uiState.groups.none { it.groupId == currentGroupId }
        }
    }
    val isShowingFolderRoot =
        bookGroupStyle == 2 && isInFolderRoot && !isUsingStandaloneSearchGroup
    LaunchedEffect(scrollToTopRequest) {
        if (scrollToTopRequest > 0L) {
            val targetGridState = when {
                isShowingFolderRoot -> folderGridState
                isUsingStandaloneSearchGroup -> standaloneSearchGridState
                else -> groupGridStates[currentGroupId]
            }
            try {
                targetGridState?.animateScrollToItem(0)
            } finally {
                onScrollToTopRequestHandled(scrollToTopRequest)
            }
        }
    }
    val currentGroupBookCount = uiState.currentGroupBookCount

    val clearSelection = {
        onIntent(BookshelfIntent.ClearSelection)
    }
    val exitEditMode = {
        onIntent(BookshelfIntent.ExitEditMode)
    }
    val toggleBookSelection: (String) -> Unit = { bookUrl ->
        onIntent(BookshelfIntent.ToggleBookSelection(bookUrl))
    }

    LaunchedEffect(pagerState.currentPage, isInFolderRoot) {
        clearSelection()
    }

    BackHandler(enabled = isEditMode) {
        if (selectedBookUrls.isNotEmpty()) {
            clearSelection()
        } else {
            exitEditMode()
        }
    }

    val currentGroupName = uiState.currentGroupName

    PredictiveBackHandler(enabled = bookGroupStyle == 2 && !isInFolderRoot && !isEditMode) { progress ->
        try {
            progress.collect { backEvent ->
                transitionState.seekTo(backEvent.progress, targetState = true)
            }
            onIntent(BookshelfIntent.SetInFolderRoot(true))
            transitionState.animateTo(true)
        } catch (e: CancellationException) {
            transitionState.animateTo(false)
        }
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val bookshelfFolderLayoutMode = if (isLandscape) {
        uiState.settings.bookshelfFolderLayoutModeLandscape
    } else {
        uiState.settings.bookshelfFolderLayoutModePortrait
    }
    val bookshelfFolderLayoutGrid = if (isLandscape) {
        uiState.settings.bookshelfFolderLayoutGridLandscape
    } else {
        uiState.settings.bookshelfFolderLayoutGridPortrait
    }
    val bookshelfFolderLayoutList = if (isLandscape) {
        uiState.settings.bookshelfFolderLayoutListLandscape
    } else {
        uiState.settings.bookshelfFolderLayoutListPortrait
    }
    val currentMenuGroupId by remember(uiState.isSearch, uiState.selectedGroupId) {
        derivedStateOf { if (uiState.isSearch) uiState.selectedGroupId else currentTabGroupId }
    }
    // 分组标签栏只在 bookGroupStyle == 0（Tab）时展示，见下方 AppTabRow。标签可见时，
    // 编辑态的「已选 / 共」已在 TopBar subtitle，切分组也有标签栏入口，吸顶条是冗余的；
    // 标签隐藏（Hide Tab / Folder）时才由它补上组名与分组菜单。
    val editStickySummary = buildBookshelfEditSticky(
        isEditMode = uiState.isEditMode,
        bookGroupStyle = uiState.bookGroupStyle,
        selectedCount = uiState.selectedBookUrls.size,
        currentGroupTotalCount = currentGroupBookCount,
        groupName = currentGroupName,
    )

    val scrollBehavior = GlassTopAppBarDefaults.defaultScrollBehavior()
    val pagerTopBarHost = LocalMainPagerTopBarHost.current
    val pagerBottomBarState = LocalMainPagerBottomBarState.current
    val mainPageIndex = LocalMainPageIndex.current
    // 切换分组后重新露出底部页签，否则用户要先下拉一次才能看到导航。
    LaunchedEffect(pagerState.currentPage) {
        pagerBottomBarState?.reveal()
    }
    val showAlternateSearchInMenu = LegadoTheme.composeEngine == ComposeEngine.Coui ||
            isMiuixHyperOs4Enabled()
    val toggleShelfFilter = {
        toggleBookshelfFilter(
            isSearch = uiState.isSearch,
            selectedGroupId = uiState.selectedGroupId,
            currentTabGroupId = currentTabGroupId,
            onIntent = onIntent,
        )
    }
    val onSearchClick = {
        if (uiState.settings.bookshelfSearchActionDirectToSearch) {
            onNavigateToSearch(uiState.searchKey.trim())
        } else {
            toggleShelfFilter()
        }
    }
    val onAlternateSearch = {
        if (uiState.settings.bookshelfSearchActionDirectToSearch) {
            toggleShelfFilter()
        } else {
            onNavigateToSearch(uiState.searchKey.trim())
        }
    }
    val hostBottomOverlayPadding = LocalBottomOverlayPadding.current
    val density = LocalDensity.current
    var selectionOverlayHeight by remember { mutableStateOf(0.dp) }
    val bookshelfGroupTabs: @Composable () -> Unit = {
        if (bookGroupStyle == 0 && uiState.groups.isNotEmpty()) {
            val selectedTabIndex = pagerState.currentPage.coerceIn(uiState.groups.indices)
            val tabTitles = remember(uiState.groups) { uiState.groups.map { it.groupName } }
            AppTabRow(
                tabTitles = tabTitles,
                selectedTabIndex = selectedTabIndex,
                onTabSelected = { index ->
                    scope.launch { pagerState.animateScrollToPage(index) }
                },
                horizontalPadding = 12.dp,
                trailingAction = if (uiState.settings.shouldShowExpandButton) {
                    {
                        val pagerGroups = uiState.groups
                        Box {
                            AppTabRowIconButton(
                                checked = showGroupMenu,
                                onClick = {
                                    if (showGroupMenu) {
                                        onIntent(BookshelfIntent.DismissOverlay)
                                    } else {
                                        onIntent(
                                            BookshelfIntent.ShowOverlay(BookshelfOverlay.GroupMenu)
                                        )
                                    }
                                },
                                icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                                contentDescription = stringResource(R.string.group_manage),
                            )
                            BookshelfGroupMenu(
                                groups = pagerGroups,
                                currentGroupId = currentMenuGroupId,
                                expanded = showGroupMenu,
                                modifier = Modifier.matchParentSize(),
                                onDismiss = {
                                    onIntent(BookshelfIntent.DismissOverlay)
                                },
                                onSelect = { group ->
                                    val index = pagerGroups.indexOfFirst {
                                        it.groupId == group.groupId
                                    }
                                    if (uiState.isSearch) {
                                        onIntent(
                                            BookshelfIntent.ChangeGroup(group.groupId)
                                        )
                                    }
                                    if (index >= 0) {
                                        scope.launch {
                                            pagerState.animateScrollToPage(index)
                                        }
                                    }
                                },
                                extraGroups = if (uiState.isSearch) {
                                    bookshelfSearchMenuGroups(uiState.allGroups)
                                } else {
                                    emptyList()
                                },
                            )
                        }
                    }
                } else null,
            )
        }
    }
    // 旧顶栏模式仍把分组页签挂在顶栏下方；横划模式改由页面底部承载。
    val bookshelfTopBarBottom: @Composable ColumnScope.() -> Unit = {
        AnimatedVisibility(
            visible = bookGroupStyle == 0 && uiState.groups.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            bookshelfGroupTabs()
        }
    }

    AppScaffold(
        modifier = if (pagerTopBarHost != null) {
            Modifier
        } else {
            Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
        },
        contentWindowInsets = WindowInsets(0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .padding(bottom = 72.dp.coerceAtLeast(selectionOverlayHeight))
            )
        },
        topBar = {
            val bookshelfTopBarActions: @Composable RowScope.() -> Unit = {
                    if (!isEditMode) {
                        val moreActions = buildList {
                            if (showAlternateSearchInMenu) {
                                val searchFirst = uiState.settings.bookshelfSearchActionDirectToSearch
                                add(
                                    AppAction(
                                        id = "alternate_search",
                                        label = stringResource(
                                            if (searchFirst) R.string.bookshelf_filter else R.string.search
                                        ),
                                        icon = AppIcons.leadingOrNull(
                                            if (searchFirst) AppIcons.Filter else AppIcons.Search
                                        ),
                                    )
                                )
                            }
                            add(AppAction("add_local", stringResource(R.string.book_local), icon = AppIcons.leadingOrNull(Icons.Default.Save)))
                            add(AppAction("update_toc", stringResource(R.string.update_toc), icon = AppIcons.leadingOrNull(Icons.Default.Refresh)))
                            add(AppAction("layout", stringResource(R.string.layout_setting), icon = AppIcons.leadingOrNull(Icons.Default.GridView)))
                            add(AppAction("add_url", stringResource(R.string.add_url), icon = AppIcons.leadingOrNull(Icons.Default.Link)))
                            add(AppAction("bookshelf_management", stringResource(R.string.bookshelf_management), icon = AppIcons.leadingOrNull(Icons.Default.Bookmarks)))
                            add(AppAction("export", stringResource(R.string.export_bookshelf), icon = AppIcons.leadingOrNull(Icons.Default.UploadFile)))
                            add(AppAction("import", stringResource(R.string.import_bookshelf), icon = AppIcons.leadingOrNull(Icons.Default.CloudDownload)))
                            add(AppAction("create_folder", "新建书库文件夹", icon = AppIcons.leadingOrNull(Icons.Default.Folder)))
                            add(AppAction("import_folder", "导入文件夹", icon = AppIcons.leadingOrNull(Icons.Default.CloudDownload)))
                            add(
                                AppAction(
                                    id = "drag_classify_mode",
                                    label = if (dragClassifyMode) "退出归类" else "归类",
                                    icon = AppIcons.leadingOrNull(Icons.Default.Edit),
                                )
                            )
                            add(AppAction("rssRepo", "内置订阅源", icon = AppIcons.leadingOrNull(Icons.Default.RssFeed)))
                            add(AppAction("log", stringResource(R.string.log), icon = AppIcons.leadingOrNull(Icons.Default.History)))
                        }.toImmutableList()
                        AppActionMenu(
                            groups = persistentListOf(
                                AppActionGroup(id = "bookshelf_more", actions = moreActions)
                            ),
                            onAction = { id ->
                                when (id) {
                                    "alternate_search" -> onAlternateSearch()
                                    "add_local" -> onNavigateToLocalImport()
                                    "update_toc" -> onIntent(BookshelfIntent.RefreshToc(uiState.items))
                                    "layout" -> onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.ConfigSheet))
                                    "add_url" -> onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.AddUrlDialog))
                                    "bookshelf_management" -> {
                                        val groupId =
                                            uiState.groups.getOrNull(uiState.selectedGroupIndex)?.groupId ?: -1L
                                        onNavigateToCache(groupId)
                                    }
                                    "export" -> onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.ExportSheet))
                                    "import" -> onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.ImportSheet))
                                    "create_folder" -> BookFolderActivity.start(context, openCreate = true)
                                    "import_folder" -> folderImportLauncher.launch(null)
                                    "drag_classify_mode" -> setDragClassifyMode(!dragClassifyMode)
                                    "rssRepo" -> io.legado.app.ui.rss.repo.BuiltinRssSourceActivity.start(context)
                                    "log" -> onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.LogSheet))
                                }
                            },
                        ) {
                            AppIcon(
                                imageVector = AppIcons.MoreVert,
                                contentDescription = stringResource(R.string.more_menu),
                                modifier = this.modifier,
                            )
                        }
                    }
            }
            if (pagerTopBarHost != null) {
                val searchFirst = uiState.settings.bookshelfSearchActionDirectToSearch
                val searchContentDescription = stringResource(R.string.search)
                val filterContentDescription = stringResource(R.string.bookshelf_filter)
                MainPagerPageChromeEffect(
                    host = pagerTopBarHost,
                    pageIndex = mainPageIndex,
                    subtitle = uiState.subtitle,
                    actions = {
                        TopBarActionButton(
                            onClick = onSearchClick,
                            onLongClick = onAlternateSearch.takeUnless { showAlternateSearchInMenu },
                            onLongClickLabel = if (searchFirst) filterContentDescription else searchContentDescription,
                            imageVector = AppIcons.Search,
                            contentDescription = if (searchFirst) searchContentDescription else filterContentDescription,
                        )
                        bookshelfTopBarActions()
                    },
                    bottomContent = {
                        // 内联搜索栏留在顶栏下方；分组页签改由页面底部承载。
                        AnimatedVisibility(
                            modifier = Modifier.adaptiveHorizontalPadding(),
                            visible = uiState.isSearch,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            SearchBar(
                                query = uiState.searchKey,
                                onQueryChange = { onIntent(BookshelfIntent.SetSearchKey(it)) },
                                onSearch = { rawQuery ->
                                    rawQuery.trim()
                                        .takeIf { it.isNotEmpty() }
                                        ?.let(onNavigateToSearch)
                                },
                                onClear = { onIntent(BookshelfIntent.SetSearchKey("")) },
                            )
                        }
                    },
                )
            } else {
                // 只有旧顶栏需要滚动状态；横划模式下不读网格滚动状态，避免每帧把新 chrome
                // 推给主壳顶栏造成全量重组。
                val visibleGroup = uiState.groups.getOrNull(pagerState.currentPage)
                val isContentScrolled = when {
                    uiState.groups.isEmpty() && !uiState.isSearch -> false
                    isShowingFolderRoot -> folderGridState.canScrollBackward
                    isUsingStandaloneSearchGroup ->
                        !uiState.selectedGroupLocked && standaloneSearchGridState.canScrollBackward
                    visibleGroup != null && !uiState.isGroupLocked(visibleGroup) ->
                        groupGridStates[visibleGroup.groupId]?.canScrollBackward == true
                    else -> false
                }
                BookshelfTopBar(
                    uiState = uiState,
                    scrollBehavior = scrollBehavior,
                    isContentScrolled = isContentScrolled,
                    onSearchClick = onSearchClick,
                    onSearchLongClick = onAlternateSearch.takeUnless { showAlternateSearchInMenu },
                    onSearchQueryChange = { onIntent(BookshelfIntent.SetSearchKey(it)) },
                    onSearchSubmit = { rawQuery ->
                        rawQuery.trim()
                            .takeIf { it.isNotEmpty() }
                            ?.let(onNavigateToSearch)
                    },
                    onClearSearch = { onIntent(BookshelfIntent.SetSearchKey("")) },
                    actions = bookshelfTopBarActions,
                    bottomContent = bookshelfTopBarBottom,
                )
            }
        },
        bottomBar = {
            // 横划模式把分组页签移到页面底部；没有分组或处于多选时按需隐藏。
            if (pagerTopBarHost != null) {
                MainPagerBottomTabBar(
                    visible = bookGroupStyle == 0 &&
                        uiState.groups.isNotEmpty() &&
                        !uiState.isEditMode &&
                        pagerBottomBarState?.hidden != true,
                ) {
                    bookshelfGroupTabs()
                }
            }
        },
        overlay = {
            BookshelfSelectionOverlay(
                uiState = uiState,
                onIntent = onIntent,
                onExitEditMode = exitEditMode,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { selectionOverlayHeight = with(density) { it.height.toDp() } },
            )
            // 本地书库定制：归类开启后不再显示底部托盘框体，
            // 改为首页文件夹卡片本身直接接收拖放（见 FolderCardGridItem）。
            // 本地书库定制：导入/归类开关统一收敛到右上角三个点菜单，
            // 不在页面右下角堆叠悬浮按钮，避免遮挡阅读。
        },
    ) { paddingValues ->
        val bottomOverlayPadding = hostBottomOverlayPadding.coerceAtLeast(selectionOverlayHeight + 8.dp)
        // uiState 是普通参数而不是快照状态：用 remember { derivedStateOf { … } } 会把首次
        // 组合时的 uiState 永久缓存下来，之后分组开关（enableRefresh）改了也读不到，
        // 于是"允许下拉刷新"关掉后依然能下拉。这里直接读取，随重组刷新即可。
        val currentGroup = if (uiState.isSearch) {
            uiState.allGroups.firstOrNull { it.groupId == currentGroupId }
        } else {
            uiState.groups.getOrNull(pagerState.settledPage)
        }
        val pullToRefreshEnabled = (currentGroup?.enableRefresh ?: true) && !isEditMode

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val pagePadding = adaptiveContentPaddingBookshelfCoverGrid(
                top = paddingValues.calculateTopPadding(),
                bottom = bookshelfPageBottomPadding(uiState.useRaisedBottomInset, bottomOverlayPadding),
            )
            val diagonalViewportHeight = rememberDiagonalHeaderViewportHeight(
                maxHeight - pagePadding.calculateTopPadding(),
            ) - pagePadding.calculateBottomPadding()
            AppPullToRefresh(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { onIntent(BookshelfIntent.RefreshBooks(uiState.items)) },
                enabled = pullToRefreshEnabled,
                topPadding = paddingValues.calculateTopPadding(),
                scrollBehavior = if (pagerTopBarHost != null) null else scrollBehavior,
            ) {
                folderTransition.AnimatedContent(
                transitionSpec = {
                    val easing = FastOutSlowInEasing
                    val duration = 480
                    if (targetState) {
                        (fadeIn(animationSpec = tween(duration, easing = easing)) +
                                scaleIn(
                                    initialScale = 1.2f,
                                    animationSpec = tween(duration, easing = easing)
                                ))
                            .togetherWith(fadeOut(animationSpec = tween(duration, easing = easing)) +
                                    scaleOut(
                                        targetScale = 0.8f,
                                        animationSpec = tween(duration, easing = easing)
                                    )
                            )
                    } else {
                        (fadeIn(animationSpec = tween(duration, easing = easing)) +
                                scaleIn(
                                    initialScale = 0.8f,
                                    animationSpec = tween(duration, easing = easing)
                                ))
                            .togetherWith(fadeOut(animationSpec = tween(duration, easing = easing)) +
                                    scaleOut(
                                        targetScale = 1.2f,
                                        animationSpec = tween(duration, easing = easing)
                                    )
                            )
                    }
                }
            ) { isRoot ->
                // 本地书库定制：空态判定不能只看 groups。
                // 预设分组系统下线后 groups 恒为空，原实现会整页显示「书架为空」，
                // 于是单本添加的书「凭空消失」。改为：真的没有任何书才算空。
                val rootAllBooks = uiState.visibleGroupBooks[BookGroup.IdAll]
                    ?: uiState.items.takeIf { uiState.selectedGroupId == BookGroup.IdAll }
                    ?: persistentListOf()
                val shelfReallyEmpty = uiState.groups.isEmpty() &&
                    rootAllBooks.isEmpty() &&
                    !uiState.isSearch
                if (shelfReallyEmpty) {
                    if (!uiState.isInitialLoading) {
                        EmptyMessage(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    top = paddingValues.calculateTopPadding(),
                                    bottom = 120.dp.coerceAtLeast(bottomOverlayPadding)
                                ),
                            messageResId = R.string.bookshelf_empty
                        )
                    }
                } else if (bookGroupStyle == 2 && isRoot && !isUsingStandaloneSearchGroup) {
                    // 本地书库定制：首页 = 文件夹网格 + 未归类的书，二者在同一个网格里一起滚动。
                    // 已进文件夹的书不再出现在首页——否则同一本书会在首页和文件夹里各出现一次，
                    // 文件夹就完全没有意义了。
                    val allBooks = remember(IdentityKey(rootAllBooks), IdentityKey(classifiedUrls)) {
                        rootAllBooks.filter { it.book.bookUrl !in classifiedUrls }.toImmutableList()
                    }
                    BookshelfPage(
                        gridState = folderGridState,
                        paddingValues = paddingValues,
                        bottomOverlayPadding = bottomOverlayPadding,
                        diagonalViewportHeight = diagonalViewportHeight,
                        books = allBooks,
                        uiState = uiState,
                        selectedBookUrls = selectedBookUrls,
                        canReorderBooks = false,
                        dragClassifyMode = dragClassifyMode,
                        onToggleBookSelection = { toggleBookSelection(it.book.bookUrl) },
                        draggingBooks = null,
                        pendingSavedBooks = null,
                        onDragStarted = {},
                        onMoveBook = { _, _, _ -> },
                        onDragFinished = {},
                        onGlobalSearch = { onNavigateToSearch(uiState.searchKey.trim()) },
                        onBookClick = openBook,
                        onBookLongClick = onBookLongClick,
                        onSeriesRename = {
                            onIntent(
                                BookshelfIntent.ShowOverlay(
                                    BookshelfOverlay.SeriesRename(it)
                                )
                            )
                        },
                        onSeriesManage = { urls -> onIntent(BookshelfIntent.EditSeries(urls)) },
                        onSeriesSetCover = { name, cover ->
                            onIntent(BookshelfIntent.SetSeriesCover(name, cover))
                        },
                        onSeriesExpandChange = { name ->
                            onIntent(BookshelfIntent.SetExpandedSeries(name))
                        },
                        onSeriesDissolve = { name, count ->
                            onIntent(
                                BookshelfIntent.ShowOverlay(
                                    BookshelfOverlay.SeriesDissolve(name, count)
                                )
                            )
                        },
                        onLockedBookClick = requestBookUnlock,
                        isCurrentPage = true,
                        sharedCoverGroupId = BookGroup.IdAll,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        folderSlot = {
                            FolderGridOnShelf(
                                bookFolderRepository = bookFolderRepository,
                                settings = uiState.settings,
                                refreshKey = libraryTick,
                                enabled = shelfTransitionSettled,
                                onOpen = { fid -> BookFolderActivity.startFolder(context, fid) },
                            )
                        },
                    )
                } else {
                    // 注意：锁定态只替换"某个分组自己的内容区"，不能替换整个分页容器，
                    // 否则用户会被卡在锁定页里、连相邻分组都切不过去。
                    if (isUsingStandaloneSearchGroup) {
                        if (uiState.selectedGroupLocked) {
                            PrivateGroupLockedPage(
                                groupId = uiState.selectedGroupId,
                                uiState = uiState,
                                onIntent = onIntent
                            )
                        } else {
                            BookshelfPage(
                                gridState = standaloneSearchGridState,
                                paddingValues = paddingValues,
                                bottomOverlayPadding = bottomOverlayPadding,
                                diagonalViewportHeight = diagonalViewportHeight,
                                books = uiState.items,
                                uiState = uiState,
                                selectedBookUrls = selectedBookUrls,
                                canReorderBooks = false,
                                dragClassifyMode = dragClassifyMode,
                                onToggleBookSelection = { toggleBookSelection(it.book.bookUrl) },
                                draggingBooks = null,
                                pendingSavedBooks = null,
                                onDragStarted = {},
                                onMoveBook = { _, _, _ -> },
                                onDragFinished = {},
                                onGlobalSearch = { onNavigateToSearch(uiState.searchKey.trim()) },
                                onBookClick = openBook,
                                onBookLongClick = onBookLongClick,
                                onSeriesRename = {
                                    onIntent(
                                        BookshelfIntent.ShowOverlay(
                                            BookshelfOverlay.SeriesRename(it)
                                        )
                                    )
                                },
                                onSeriesManage = { urls ->
                                    onIntent(BookshelfIntent.EditSeries(urls))
                                },
                                onSeriesSetCover = { name, cover ->
                                    onIntent(BookshelfIntent.SetSeriesCover(name, cover))
                                },
                                onSeriesExpandChange = { name ->
                                    onIntent(BookshelfIntent.SetExpandedSeries(name))
                                },
                                onSeriesDissolve = { name, count ->
                                    onIntent(
                                        BookshelfIntent.ShowOverlay(
                                            BookshelfOverlay.SeriesDissolve(name, count)
                                        )
                                    )
                                },
                                onLockedBookClick = requestBookUnlock,
                                isCurrentPage = true,
                                sharedCoverGroupId = currentGroupId,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope,
                            )
                        }
                    } else {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    with(sharedTransitionScope) {
                                        if (this != null) Modifier.skipToLookaheadSize() else Modifier
                                    }
                                ),
                            beyondViewportPageCount = 0,
                            key = { if (it < uiState.groups.size) uiState.groups[it].groupId else it }
                        ) { pageIndex ->
                            val group = uiState.groups.getOrNull(pageIndex)
                            if (group != null) {
                                // 锁定 ↔ 解锁之间交叉淡化。只锁这个分组的内容区，
                                // 左右相邻分组仍可正常滑动切换。
                                Crossfade(
                                    targetState = uiState.isGroupLocked(group),
                                    animationSpec = tween(220),
                                ) { locked ->
                                    if (locked) {
                                        PrivateGroupLockedPage(
                                            groupId = group.groupId,
                                            uiState = uiState,
                                            onIntent = onIntent
                                        )
                                    } else {
                                        val isSelectedGroup =
                                            group.groupId == uiState.selectedGroupId
                                        val books = uiState.visibleGroupBooks[group.groupId]
                                            ?: persistentListOf()
                                        val canReorderBooks = isEditMode &&
                                                !uiState.isSearch &&
                                                (group.bookSort.takeIf { it >= 0 }
                                                    ?: uiState.bookshelfSort) == 3 &&
                                                isSelectedGroup
                                        BookshelfPage(
                                            gridState = groupGridStates.getValue(group.groupId),
                                            paddingValues = paddingValues,
                                            bottomOverlayPadding = bottomOverlayPadding,
                                            diagonalViewportHeight = diagonalViewportHeight,
                                            books = books,
                                            uiState = uiState,
                                            selectedBookUrls = selectedBookUrls,
                                            canReorderBooks = canReorderBooks,
                                            dragClassifyMode = dragClassifyMode,
                                            onToggleBookSelection = { toggleBookSelection(it.book.bookUrl) },
                                            draggingBooks = if (isSelectedGroup) {
                                                uiState.draggingBooks
                                            } else {
                                                null
                                            },
                                            pendingSavedBooks = if (isSelectedGroup) {
                                                uiState.pendingSavedBooks
                                            } else {
                                                null
                                            },
                                            onDragStarted = {
                                                if (isSelectedGroup) onIntent(
                                                    BookshelfIntent.StartDragging(
                                                        it
                                                    )
                                                )
                                            },
                                            onMoveBook = { from, to, currentBooks ->
                                                if (isSelectedGroup) {
                                                    onIntent(
                                                        BookshelfIntent.MoveDragging(
                                                            from,
                                                            to,
                                                            currentBooks
                                                        )
                                                    )
                                                }
                                            },
                                            onDragFinished = {
                                                if (isSelectedGroup) onIntent(BookshelfIntent.FinishDragging)
                                            },
                                            onGlobalSearch = { onNavigateToSearch(uiState.searchKey.trim()) },
                                            onBookClick = openBook,
                                            onBookLongClick = onBookLongClick,
                                            onSeriesRename = {
                                                onIntent(
                                                    BookshelfIntent.ShowOverlay(
                                                        BookshelfOverlay.SeriesRename(it)
                                                    )
                                                )
                                            },
                                            onSeriesManage = { urls ->
                                                onIntent(BookshelfIntent.EditSeries(urls))
                                            },
                                            onSeriesSetCover = { name, cover ->
                                                onIntent(BookshelfIntent.SetSeriesCover(name, cover))
                                            },
                                            onSeriesExpandChange = { name ->
                                                onIntent(BookshelfIntent.SetExpandedSeries(name))
                                            },
                                            onSeriesDissolve = { name, count ->
                                                onIntent(
                                                    BookshelfIntent.ShowOverlay(
                                                        BookshelfOverlay.SeriesDissolve(name, count)
                                                    )
                                                )
                                            },
                                            onLockedBookClick = requestBookUnlock,
                                            isCurrentPage = isSelectedGroup,
                                            sharedCoverGroupId = group.groupId,
                                            sharedTransitionScope = sharedTransitionScope,
                                            animatedVisibilityScope = animatedVisibilityScope,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }

            TopFloatingStickyItem(
                item = editStickySummary,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = paddingValues.calculateTopPadding() + 6.dp),
            ) { summary ->
                Box {
                    NormalCard(
                        cornerRadius = 32.dp,
                        containerColor = LegadoTheme.colorScheme.surfaceContainer,
                        contentColor = LegadoTheme.colorScheme.onCardContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppText(
                                text = stringResource(
                                    R.string.bookshelf_selected_count,
                                    summary.selectedCount
                                ),
                                style = LegadoTheme.typography.labelSmallEmphasized
                            )
                            AppText(
                                text = " · ${
                                    stringResource(
                                        R.string.bookshelf_total_count,
                                        summary.currentGroupTotalCount
                                    )
                                }",
                                style = LegadoTheme.typography.labelSmallEmphasized
                            )
                            if (!summary.groupName.isNullOrBlank()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                TextCard(
                                    text = summary.groupName,
                                    textStyle = LegadoTheme.typography.labelSmallEmphasized,
                                    backgroundColor = LegadoTheme.colorScheme.surfaceContainerHighest,
                                    cornerRadius = 16.dp,
                                    verticalPadding = 8.dp,
                                    horizontalPadding = 12.dp,
                                    modifier = Modifier.semantics {
                                        role = Role.Button
                                    },
                                    onClick = {
                                        onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.GroupMenu))
                                    }
                                )
                            }
                        }
                    }


                    BookshelfGroupMenu(
                        groups = uiState.groups,
                        currentGroupId = currentMenuGroupId,
                        expanded = showGroupMenu,
                        modifier = Modifier.matchParentSize(),
                        onDismiss = { onIntent(BookshelfIntent.DismissOverlay) },
                        onSelect = { group ->
                            val targetIndex =
                                uiState.groups.indexOfFirst { it.groupId == group.groupId }
                            if (targetIndex >= 0) {
                                scope.launch {
                                    if (pagerState.currentPage != targetIndex) {
                                        pagerState.animateScrollToPage(targetIndex)
                                    }
                                }
                            }
                            if (uiState.isSearch ||
                                uiState.selectedGroupId != group.groupId
                            ) {
                                onIntent(BookshelfIntent.ChangeGroup(group.groupId))
                            }
                            if (bookGroupStyle == 2) {
                                onIntent(BookshelfIntent.SetInFolderRoot(false))
                            }
                        },
                    )
                }
            }

        }
    }

    BookshelfOverlays(
        activeOverlay = activeOverlay,
        uiState = uiState,
        onIntent = onIntent,
        allGroups = allGroups,
        selectedBookUrls = selectedBookUrls,
        importLauncher = importLauncher,
        exportLauncher = exportLauncher,
        onHeaderStyleChange = { style ->
            val groupId = uiState.selectedGroupId
            val grid = groupGridStates[groupId]
            revealHeaderForGroup = groupId.takeIf {
                style != BookshelfHeaderStyle.Hidden &&
                    uiState.settings.headerStyle == BookshelfHeaderStyle.Hidden &&
                    grid?.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0
            }
            onIntent(BookshelfIntent.UpdateSetting { it.copy(headerStyle = style) })
        },
        clearSelection = clearSelection
    )

    classifyTargetBookUrl?.let { bookUrl ->
        BookshelfFolderClassifyDialog(
            repository = bookFolderRepository,
            onPick = { folder ->
                classifyTargetBookUrl = null
                scope.launch {
                    // 弹窗里的文件夹列表是打开那一刻的快照，期间文件夹可能已被删除；
                    // 直接写入会因外键约束抛异常，rememberCoroutineScope 里未捕获会崩
                    runCatching {
                        bookFolderRepository.addBooksToFolder(listOf(bookUrl), folder.id)
                    }.onSuccess {
                        libraryTick++
                        snackbarHostState.showSnackbar("已放入「${folder.name}」")
                    }.onFailure { e ->
                        snackbarHostState.showSnackbar(
                            "放入失败：${folder.name}（${e.message ?: e.javaClass.simpleName}）"
                        )
                    }
                }
            },
            onDismiss = { classifyTargetBookUrl = null },
        )
    }
}

/**
 * 首页文件夹卡片的进程内缓存。
 *
 * 数据查询本身不慢，慢在"先空后满"：首次组合时 `folders` 为空，folderSlot 这个
 * LazyGrid item 高度是 0，等查询回来才长成几行——下面的书整体被顶下去。
 * 从详情页返回时这个时序正好撞上滚动位置恢复，就成了"回来还得往下滑才找到刚才那本"。
 * 记住上一次的结果，首帧高度即正确。
 */
private object FolderShelfCardCache {
    var cards: List<FolderShelfCard> = emptyList()
}

/**
 * 首页「已被归入文件夹的书籍」集合的进程内缓存。
 *
 * 与 [FolderShelfCardCache] 同一个道理：回到书架的第一帧如果拿到的是空集合，
 * 已归类的书会先被画出来、查询回来再抽走，内容整体上移；配合滚动位置恢复，
 * 就成了"从详情页返回后位置不对"。缓存上一轮结果，首帧就是最终布局。
 */
private object ClassifiedBookUrlsCache {
    var urls: Set<String> = emptySet()
}

/**
 * 只按引用比较的 `remember` 键。
 *
 * 书架首页的未归类列表原来直接拿 [ImmutableList] 当 `remember` 的键，而
 * [BookUiItem] 内含的 [BookShelfItem] 是 28 个字段的 data class —— 列表相等要逐元素
 * 深比较，一屏几千本书时每次重组都要把整表比一遍（实测在主线程上占 3.2s）。
 * 改成引用比较后：列表实例没换就跳过，换了才重新过滤（过滤本身只是 O(n) 次集合查找）。
 */
private class IdentityKey<T>(val value: T) {
    override fun equals(other: Any?) = other is IdentityKey<*> && other.value === value
    override fun hashCode() = System.identityHashCode(value)
}

/**
 * 书架最近一次「静止可见」的 UI 状态。
 *
 * 放在进程里而不是 remember：从阅读页退回时 Nav3 会重建 home 这一屏，
 * remember 里的快照随旧 composition 一起没了，冻结就形同虚设。
 * 只留一份引用，转场结束后立刻被最新状态覆盖，不会长期占住旧列表。
 */
private object BookshelfStateSnapshot {
    var state: BookshelfUiState? = null
}

/**
 * 书架网格的滚动锚点：首屏第一本书的 key、它的顶部偏移（px），以及上一轮的完整 key 序列。
 *
 * 页面返回时的 index/偏移由 [LazyGridState] 自己恢复，本类只负责「列表增删后按 key 纠正」——
 * 因为框架的恢复是按 index 来的，列表少一本就会指到别人身上。
 */
private class BookshelfBookAnchor {
    var key: String? = null
    var offset: Int = 0
    var keys: List<String> = emptyList()
}

/**
 * 本地书库定制：书架首页的文件夹网格。
 *
 * 放在 BookshelfPage 的 folderSlot 里，与书籍同处一个 LazyVerticalGrid，
 * 文件夹卡片和书一起滚动——文件夹再多也不会把书挤出屏幕。
 * 点击打开文件夹；归类走「归类」模式（点书 → 选文件夹）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderGridOnShelf(
    bookFolderRepository: BookFolderRepository,
    settings: BookshelfSettings,
    refreshKey: Int = 0,
    enabled: Boolean = true,
    onOpen: (Long) -> Unit,
) {
    // 首帧直接用上次查到的卡片：文件夹插件的 item 高度从 0 变成几行会把下面的书整体顶下去，
    // 而 LazyGrid 的滚动位置早已按"没有文件夹"的布局恢复完毕——从详情页返回时看到的偏移
    // 就是这么来的。有缓存时首帧高度就是对的，滚动位置才站得住。
    var folders by remember { mutableStateOf(FolderShelfCardCache.cards) }

    LaunchedEffect(refreshKey, enabled) {
        // 转场没结束先不查：卡片数量/封面一变，下面的书就要重排，正好撞在淡入上
        if (!enabled) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            // 先补建常驻文件夹行并做增量同步（稳态下只是两条返回空的反查，几乎零开销）
            runCatching { bookFolderRepository.refreshDefaultFolders() }
            runCatching {
                // 一次算出所有卡片：数量 / 预览 / 封面共用同一份关联数据。
                // 旧写法是每个文件夹各跑「bookUrlsInTree + 把整库读成 Book 对象」，
                // 库里书一多、文件夹一多，回一趟书架就是几十次全量查询——
                // 这是"书多就卡、阅读页回翻不动"的主要来源之一。
                bookFolderRepository.folderShelfCards(parentId = BookFolder.ROOT_ID)
                    .map { card ->
                        FolderShelfCard(
                            folder = card.folder,
                            bookCount = card.bookCount,
                            previewBooks = card.previewBooks,
                            cover = card.cover,
                        )
                    }
            }.getOrDefault(emptyList())
        }
        folders = loaded
        FolderShelfCardCache.cards = loaded
    }

    if (folders.isEmpty()) return

    Column(Modifier.fillMaxWidth()) {
        // 与目标样式一致：文件夹与书籍共用同一套网格尺寸，2×2 封面拼贴 + 组名 + 左下角数量角标。
        // 放在书架网格的 folderSlot 里（同一个 LazyVerticalGrid），所以这里不能再嵌套滚动容器，
        // 否则文件夹一多就永久占屏、把书挤没。用 FlowRow 平铺，文件夹再多也只占自己那几行。
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 3,
        ) {
            folders.forEach { card ->
                FolderDropCard(
                    card = card,
                    settings = settings,
                    modifier = Modifier.weight(1f),
                    onOpen = { onOpen(card.folder.id) },
                )
            }
        }
    }
}

/**
 * 书架首页的单张文件夹卡片：点击进入文件夹。
 */
@Composable
private fun FolderDropCard(
    card: FolderShelfCard,
    settings: BookshelfSettings,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    val groupUi = remember(card.folder.id, card.folder.name, card.cover) {
        BookGroupUi(
            groupId = card.folder.id,
            groupName = card.folder.name,
            cover = card.cover,
            order = 0,
            enableRefresh = true,
            show = true,
            bookSort = 0,
            isPrivate = false,
        )
    }
    Box(modifier = modifier) {
        BookGroupItemGrid(
            settings = settings,
            group = groupUi,
            previewBooks = card.previewBooks,
            countText = stringResource(R.string.book_count, card.bookCount),
            gridStyle = settings.bookshelfGridLayout,
            immersive = false,
            titleSmallFont = settings.bookshelfTitleSmallFont,
            titleCenter = settings.bookshelfTitleCenter,
            titleMaxLines = settings.bookshelfTitleMaxLines,
            coverShadow = settings.bookshelfCoverShadow,
            onClick = onOpen,
            onLongClick = null,
        )
    }
}

/** 书架首页文件夹卡片的数据：文件夹本体 + 数量 + 封面拼贴用的预览书 */
private data class FolderShelfCard(
    val folder: BookFolder,
    val bookCount: Int,
    val previewBooks: List<BookUiItem>,
    val cover: String?,
)

@Composable
private fun BookshelfFolderClassifyDialog(
    repository: BookFolderRepository,
    onPick: (BookFolder) -> Unit,
    onDismiss: () -> Unit,
) {
    var folders by remember { mutableStateOf<List<BookFolder>>(emptyList()) }
    LaunchedEffect(Unit) {
        folders = repository.allFolders()
    }
    AppAlertDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = "放入哪个文件夹",
        content = {
            if (folders.isEmpty()) {
                AppText("还没有文件夹，先点右上角「新建书库文件夹」。")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    folders.forEach { folder ->
                        AppText(
                            text = folder.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(folder) }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmText = stringResource(R.string.cancel),
        onConfirm = onDismiss,
    )
}

private const val BookshelfGroupMenuIdPrefix = "group:"

/**
 * 书架分组切换菜单（顶栏分组按钮与编辑态分组胶囊两处入口共用）。
 *
 * 受控模式：开合由 `BookshelfOverlay.GroupMenu` 统一持有，这里只渲染弹层，锚点取调用方给的容器，
 * 因此两处都必须在外面留一个有尺寸的 `Box`。当前分组用 `AppAction.selected` 表达；
 * 原菜单里的「全部 / 隐藏」标题按口径降级为组间分段线（第二组存在时才画线）。
 *
 * 两处入口的点击语义略有差别（编辑态那处还要退回复层、改分组），所以选中后的动作由
 * [onSelect] 交给调用方，本组件只负责把 `group:<id>` 还原成 [BookGroupUi]。
 */
@Composable
private fun BookshelfGroupMenu(
    groups: List<BookGroupUi>,
    currentGroupId: Long,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onSelect: (BookGroupUi) -> Unit,
    extraGroups: List<BookGroupUi> = emptyList(),
) {
    val all = groups + extraGroups
    val menuGroups = persistentListOf(
        AppActionGroup(
            id = "bookshelf_groups",
            actions = groups.map { group ->
                AppAction(
                    id = "$BookshelfGroupMenuIdPrefix${group.groupId}",
                    label = group.groupName,
                    selected = currentGroupId == group.groupId,
                )
            }.toImmutableList(),
        ),
        AppActionGroup(
            id = "bookshelf_hidden_groups",
            actions = extraGroups.map { group ->
                AppAction(
                    id = "$BookshelfGroupMenuIdPrefix${group.groupId}",
                    label = group.groupName,
                    selected = currentGroupId == group.groupId,
                )
            }.toImmutableList(),
        ),
    )
    AppActionMenu(
        groups = menuGroups,
        onAction = { id ->
            all.firstOrNull { "$BookshelfGroupMenuIdPrefix${it.groupId}" == id }
                ?.let(onSelect)
        },
        modifier = modifier,
        embeddedExpanded = expanded,
        onDismissRequest = onDismiss,
        trigger = {},
    )
}

/** 搜索态的第二组：`全部` + 已隐藏的分组。 */
private fun bookshelfSearchMenuGroups(allGroups: List<BookGroupUi>): List<BookGroupUi> =
    listOfNotNull(allGroups.firstOrNull { it.groupId == BookGroup.IdAll }) +
        allGroups.filter { !it.show && it.groupId != BookGroup.IdAll }

internal fun toggleBookshelfFilter(
    isSearch: Boolean,
    selectedGroupId: Long,
    currentTabGroupId: Long,
    onIntent: (BookshelfIntent) -> Unit,
) {
    val active = !isSearch
    onIntent(BookshelfIntent.SetSearchMode(active))
    if (!active && selectedGroupId != currentTabGroupId) {
        onIntent(BookshelfIntent.ChangeGroup(currentTabGroupId))
    }
}

@Composable
internal fun BookshelfTopBar(
    uiState: BookshelfUiState,
    scrollBehavior: GlassTopAppBarScrollBehavior,
    isContentScrolled: Boolean,
    onSearchClick: () -> Unit,
    onSearchLongClick: (() -> Unit)?,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onClearSearch: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable ColumnScope.() -> Unit = {}
) {
    val searchContentDescription = stringResource(R.string.search)
    val filterContentDescription = stringResource(R.string.bookshelf_filter)
    val searchFirst = uiState.settings.bookshelfSearchActionDirectToSearch
    GlassMediumFlexibleTopAppBar(
        modifier = Modifier.fillMaxWidth(),
        title = if (uiState.isLoading) {
            stringResource(R.string.loading)
        } else {
            uiState.title.ifEmpty { stringResource(R.string.bookshelf) }
        },
        useCharMode = uiState.isLoading,
        subtitle = uiState.subtitle,
        scrollBehavior = scrollBehavior,
        isContentScrolled = isContentScrolled,
        actions = {
            TopBarActionButton(
                onClick = onSearchClick,
                onLongClick = onSearchLongClick,
                onLongClickLabel = if (searchFirst) filterContentDescription else searchContentDescription,
                imageVector = AppIcons.Search,
                contentDescription = if (searchFirst) searchContentDescription else filterContentDescription,
            )
            actions()
        },
        bottomContent = {
            AnimatedVisibility(
                modifier = Modifier.adaptiveHorizontalPadding(),
                visible = uiState.isSearch,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                SearchBar(
                    query = uiState.searchKey,
                    onQueryChange = onSearchQueryChange,
                    onSearch = onSearchSubmit,
                    onClear = onClearSearch,
                )
            }
            bottomContent()
        }
    )
}

@Composable
internal fun BookshelfSelectionOverlay(
    uiState: BookshelfUiState,
    onIntent: (BookshelfIntent) -> Unit,
    onExitEditMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hostBottomOverlayPadding = LocalBottomOverlayPadding.current
    Box(modifier) {
        AnimatedVisibility(
            visible = uiState.isEditMode,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            BookshelfSelectionBar(
                uiState = uiState,
                onIntent = onIntent,
                onExitEditMode = onExitEditMode,
                // 父级浮动导航的留白已包含它实际使用的系统底部 inset。
                modifier = Modifier
                    .padding(bottom = hostBottomOverlayPadding + 16.dp)
                    .consumeWindowInsets(PaddingValues(bottom = hostBottomOverlayPadding)),
            )
        }
    }
}

@Composable
private fun BookshelfSelectionBar(
    uiState: BookshelfUiState,
    onIntent: (BookshelfIntent) -> Unit,
    onExitEditMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedBookUrls = uiState.selectedBookUrls
    val hasSelection = selectedBookUrls.isNotEmpty()
    val download = if (hasSelection) {
        ActionItem(stringResource(R.string.action_download), Icons.Default.Download) {
            onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.BatchDownloadConfirmDialog))
        }
    } else null
    val secondaryActions = buildList {
        if (hasSelection) {
            // 收纳按当前网格顺序取书，顺序决定系列内卷序
            val selectedItems = uiState.items.filter { it.book.bookUrl in selectedBookUrls }
            if (selectedItems.size >= 2) {
                add(ActionItem(stringResource(R.string.bookshelf_series_create)) {
                    onIntent(
                        BookshelfIntent.ShowOverlay(
                            BookshelfOverlay.SeriesCreate(selectedItems.map { it.book.bookUrl })
                        )
                    )
                })
            }
            if (selectedItems.any { !it.book.seriesId.isNullOrBlank() }) {
                add(ActionItem(stringResource(R.string.bookshelf_series_remove)) {
                    onIntent(BookshelfIntent.RemoveBooksFromSeries(selectedBookUrls))
                })
            }
            add(ActionItem("移动到文件夹") {
                onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.FolderSelectSheet))
            })
            if (uiState.privateAccess.hasPassword) {
                val makePrivate = uiState.items.none { it.isPrivate && it.book.bookUrl in selectedBookUrls }
                val label = if (makePrivate) R.string.private_mark_book else R.string.private_unmark_book
                add(ActionItem(stringResource(label)) {
                    onIntent(BookshelfIntent.SetBooksPrivate(selectedBookUrls, makePrivate))
                })
            }
            add(ActionItem(stringResource(R.string.delete_selected)) {
                onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.DeleteBooksConfirmDialog))
            })
        }
    }
    SelectionBottomBar(
        modifier = modifier,
        onSelectAll = { onIntent(BookshelfIntent.SelectAllVisible) },
        onSelectInvert = { onIntent(BookshelfIntent.InvertVisibleSelection) },
        primaryAction = ActionItem(
            text = stringResource(R.string.cancel_select),
            icon = AppIcons.Close,
            onClick = onExitEditMode,
        ),
        secondaryActions = secondaryActions,
        leadingAction = download,
    )
}

@Composable
private fun BookshelfOverlays(
    activeOverlay: BookshelfOverlay?,
    uiState: BookshelfUiState,
    onIntent: (BookshelfIntent) -> Unit,
    allGroups: List<BookGroup>,
    selectedBookUrls: Set<String>,
    importLauncher: ManagedActivityResultLauncher<Array<String>, Uri?>,
    exportLauncher: ManagedActivityResultLauncher<String, Uri?>,
    onHeaderStyleChange: (BookshelfHeaderStyle) -> Unit,
    clearSelection: () -> Unit
) {
    BookshelfConfigSheet(
        show = activeOverlay == BookshelfOverlay.ConfigSheet,
        settings = uiState.settings,
        onUpdate = { onIntent(BookshelfIntent.UpdateSetting(it)) },
        onHeaderStyleChange = onHeaderStyleChange,
        enableCustomTagColors = uiState.enableCustomTagColors,
        customTagColors = uiState.customTagColors,
        themeColor = uiState.themeColor,
        onCustomTagColorsEnabledChange = {
            onIntent(BookshelfIntent.SetCustomTagColorsEnabled(it))
        },
        onCustomTagColorsChange = {
            onIntent(BookshelfIntent.SetCustomTagColors(it))
        },
        onDismissRequest = { onIntent(BookshelfIntent.DismissOverlay) }
    )

    // 应用内密码解锁：生物不可用、用户点了"使用密码"，或设备不支持时的统一兜底
    if (activeOverlay is BookshelfOverlay.PrivatePassword) {
        val target = activeOverlay.target
        var password by remember(target) { mutableStateOf("") }
        AppAlertDialog(
            show = true,
            onDismissRequest = { onIntent(BookshelfIntent.DismissOverlay) },
            title = stringResource(R.string.private_unlock_password_title),
            content = {
                AppTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.private_unlock_password_title),
                    backgroundColor = LegadoTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmText = stringResource(R.string.ok),
            onConfirm = {
                onIntent(BookshelfIntent.SubmitPrivatePassword(target, password))
            },
            dismissText = stringResource(R.string.cancel),
            onDismiss = { onIntent(BookshelfIntent.DismissOverlay) },
        )
    }

    // 本地书库定制：批量移动到文件夹（分组体系已下线）
    val folderRepository = koinInject<BookFolderRepository>()
    var pickerFolders by remember(activeOverlay) {
        mutableStateOf<List<BookFolder>>(emptyList())
    }
    LaunchedEffect(activeOverlay) {
        if (activeOverlay == BookshelfOverlay.FolderSelectSheet) {
            pickerFolders = runCatching { folderRepository.allFolders() }
                .getOrDefault(emptyList())
        }
    }
    io.legado.app.ui.book.info.FolderSelectSheet(
        show = activeOverlay == BookshelfOverlay.FolderSelectSheet,
        folders = pickerFolders,
        onDismissRequest = { onIntent(BookshelfIntent.DismissOverlay) },
        onConfirm = { folderId ->
            onIntent(BookshelfIntent.MoveBooksToFolder(selectedBookUrls, folderId))
            onIntent(BookshelfIntent.DismissOverlay)
            clearSelection()
        }
    )

    val seriesCreate = activeOverlay as? BookshelfOverlay.SeriesCreate
    BookshelfSeriesNameDialog(
        show = seriesCreate != null,
        title = stringResource(R.string.bookshelf_series_create),
        initialName = seriesCreate?.let { overlay ->
            uiState.items
                .firstOrNull { it.book.bookUrl == overlay.bookUrls.firstOrNull() }
                ?.book?.name
                .orEmpty()
        }.orEmpty(),
        confirmText = stringResource(R.string.bookshelf_series_create),
        onDismiss = { onIntent(BookshelfIntent.DismissOverlay) },
        onConfirm = { name ->
            onIntent(BookshelfIntent.CreateSeries(name, seriesCreate?.bookUrls.orEmpty()))
        },
        // 当前分组里已有的系列名，选中即可把书移入已有系列
        suggestions = remember(uiState.items) {
            uiState.items.mapNotNull { it.book.seriesId?.takeIf(String::isNotBlank) }.distinct()
        },
    )

    val seriesRename = activeOverlay as? BookshelfOverlay.SeriesRename
    BookshelfSeriesNameDialog(
        show = seriesRename != null,
        title = stringResource(R.string.bookshelf_series_rename),
        initialName = seriesRename?.seriesName.orEmpty(),
        confirmText = stringResource(R.string.ok),
        onDismiss = { onIntent(BookshelfIntent.DismissOverlay) },
        onConfirm = { name ->
            onIntent(BookshelfIntent.RenameSeries(seriesRename?.seriesName.orEmpty(), name))
        },
    )

    val seriesDissolve = activeOverlay as? BookshelfOverlay.SeriesDissolve
    AppAlertDialog(
        show = seriesDissolve != null,
        onDismissRequest = { onIntent(BookshelfIntent.DismissOverlay) },
        title = stringResource(R.string.bookshelf_series_dissolve),
        text = stringResource(
            R.string.bookshelf_series_dissolve_message,
            seriesDissolve?.seriesName.orEmpty(),
            seriesDissolve?.memberCount ?: 0,
        ),
        confirmText = stringResource(android.R.string.ok),
        onConfirm = {
            onIntent(BookshelfIntent.DissolveSeries(seriesDissolve?.seriesName.orEmpty()))
        },
        dismissText = stringResource(android.R.string.cancel),
        onDismiss = { onIntent(BookshelfIntent.DismissOverlay) },
    )

    SourceInputDialog(
        show = activeOverlay == BookshelfOverlay.AddUrlDialog,
        title = stringResource(R.string.add_book_url),
        onDismissRequest = { onIntent(BookshelfIntent.DismissOverlay) },
        onConfirm = { url ->
            onIntent(BookshelfIntent.AddBookByUrl(url))
            onIntent(BookshelfIntent.DismissOverlay)
        }
    )

    FilePickerSheet(
        show = activeOverlay == BookshelfOverlay.ImportSheet,
        onDismissRequest = { onIntent(BookshelfIntent.DismissOverlay) },
        title = stringResource(R.string.import_bookshelf),
        onSelectSysFile = { types ->
            importLauncher.launch(types)
            onIntent(BookshelfIntent.DismissOverlay)
        },
        onManualInput = {
            onIntent(BookshelfIntent.ShowOverlay(BookshelfOverlay.AddUrlDialog))
        },
        allowExtensions = arrayOf("json", "txt")
    )

    FilePickerSheet(
        show = activeOverlay == BookshelfOverlay.ExportSheet,
        onDismissRequest = { onIntent(BookshelfIntent.DismissOverlay) },
        title = stringResource(R.string.export_bookshelf),
        onSelectSysDir = {
            onIntent(BookshelfIntent.DismissOverlay)
            exportLauncher.launch("bookshelf.json")
        },
        onUpload = {
            onIntent(BookshelfIntent.DismissOverlay)
            onIntent(BookshelfIntent.UploadBookshelf(uiState.items))
        }
    )

    AppLogSheet(
        show = activeOverlay == BookshelfOverlay.LogSheet,
        onDismissRequest = { onIntent(BookshelfIntent.DismissOverlay) }
    )

    AppAlertDialog(
        show = activeOverlay == BookshelfOverlay.BatchDownloadConfirmDialog,
        onDismissRequest = { onIntent(BookshelfIntent.DismissOverlay) },
        title = stringResource(R.string.draw),
        text = stringResource(R.string.sure_cache_book),
        confirmText = stringResource(android.R.string.ok),
        onConfirm = {
            onIntent(BookshelfIntent.DismissOverlay)
            onIntent(BookshelfIntent.DownloadBooks(selectedBookUrls))
        },
        dismissText = stringResource(android.R.string.cancel),
        onDismiss = { onIntent(BookshelfIntent.DismissOverlay) }
    )

    if (activeOverlay == BookshelfOverlay.DeleteBooksConfirmDialog) {
        // 本地书库定制：删书统一连带删除本地源文件，不再提供勾选项
        AppAlertDialog(
            show = true,
            onDismissRequest = { onIntent(BookshelfIntent.DismissOverlay) },
            title = stringResource(R.string.delete_selected),
            text = stringResource(R.string.bookshelf_selected_count, selectedBookUrls.size),
            confirmText = stringResource(R.string.delete),
            onConfirm = {
                onIntent(BookshelfIntent.DeleteBooks(selectedBookUrls, true))
                onIntent(BookshelfIntent.DismissOverlay)
            },
            dismissText = stringResource(R.string.cancel),
            onDismiss = { onIntent(BookshelfIntent.DismissOverlay) }
        )
    }

    val loadingDescription = uiState.loadingText ?: stringResource(R.string.loading)
    AppAlertDialog(
        show = uiState.isLoading,
        onDismissRequest = {},
        content = {
            Column(
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = loadingDescription },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppCircularProgressIndicator()
                uiState.loadingText?.let {
                    AppText(
                        text = it,
                        modifier = Modifier.padding(top = 16.dp),
                        style = LegadoTheme.typography.bodyMedium,
                    )
                }
            }
        },
    )
}

internal data class BookshelfEditStickySummary(
    val selectedCount: Int,
    val currentGroupTotalCount: Int,
    val groupName: String?,
)

/**
 * 编辑态吸顶条只在分组标签栏隐藏时出现。
 *
 * `bookGroupStyle == 0`（Tab）会渲染 AppTabRow，编辑态的「已选 / 共」也已在 TopBar
 * subtitle，此时吸顶条是重复信息；Hide Tab / Folder 没有标签栏，才需要它提供组名与
 * 分组菜单入口，TopBar 副标题同时留空。标签可见时的分组菜单由 AppTabRow 的
 * trailingAction 提供，功能不会丢失。承载规则见 `bookshelfEditInfoUsesSticky`。
 */
internal fun buildBookshelfEditSticky(
    isEditMode: Boolean,
    bookGroupStyle: Int,
    selectedCount: Int,
    currentGroupTotalCount: Int,
    groupName: String?,
): BookshelfEditStickySummary? = if (!bookshelfEditInfoUsesSticky(isEditMode, bookGroupStyle)) {
    null
} else {
    BookshelfEditStickySummary(selectedCount, currentGroupTotalCount, groupName)
}

/**
 * 私密分组的锁定态内容区。
 *
 * 只替换"这个分组自己的内容"，不动分页容器——否则用户会被卡在锁定页里，
 * 连相邻分组都切不过去。提示块复用 [PrivateLockedPage]，与详情页脱敏态是同一套呈现。
 */
@Composable
private fun PrivateGroupLockedPage(
    groupId: Long,
    uiState: BookshelfUiState,
    onIntent: (BookshelfIntent) -> Unit,
) {
    PrivateLockedPage(
        title = stringResource(R.string.private_locked_group_title),
        description = stringResource(
            if (uiState.privateAccess.hasPassword) {
                R.string.private_locked_group_desc
            } else {
                R.string.private_content_no_password
            }
        ),
        actionText = stringResource(
            if (uiState.privateAccess.hasPassword) {
                R.string.private_verify_and_view
            } else {
                R.string.set_local_password
            }
        ),
        onAction = {
            onIntent(BookshelfIntent.RequestPrivateUnlock(PrivateUnlockTarget.Group(groupId)))
        }
    )
}

@Composable
fun BookshelfPage(
    gridState: LazyGridState,
    paddingValues: PaddingValues,
    bottomOverlayPadding: Dp,
    diagonalViewportHeight: Dp,
    modifier: Modifier = Modifier,
    books: ImmutableList<BookUiItem>,
    uiState: BookshelfUiState,
    selectedBookUrls: ImmutableSet<String>,
    canReorderBooks: Boolean,
    dragClassifyMode: Boolean = false,
    onToggleBookSelection: (BookUiItem) -> Unit,
    draggingBooks: ImmutableList<BookUiItem>?,
    pendingSavedBooks: ImmutableList<BookUiItem>?,
    onDragStarted: (ImmutableList<BookUiItem>) -> Unit,
    onMoveBook: (fromIndex: Int, toIndex: Int, currentBooks: ImmutableList<BookUiItem>) -> Unit,
    onDragFinished: () -> Unit,
    onGlobalSearch: () -> Unit,
    onBookClick: (BookShelfItem, String?) -> Unit,
    onBookLongClick: (BookShelfItem, String?) -> Unit,
    /** 折叠系列的长按管理：重命名 / 管理成员 / 解散 */
    onSeriesRename: (String) -> Unit,
    onSeriesManage: (bookUrls: Set<String>) -> Unit,
    onSeriesDissolve: (seriesName: String, memberCount: Int) -> Unit,
    onSeriesSetCover: (seriesName: String, cover: String?) -> Unit,
    /** 展开/收起就地抽屉；状态由 ViewModel 持有，跳转阅读器返回后不会丢 */
    onSeriesExpandChange: (String?) -> Unit,
    /** 点击处于脱敏状态的私密书籍：请求验证，验证通过后自动打开阅读 */
    onLockedBookClick: (String) -> Unit = {},
    isCurrentPage: Boolean = true,
    sharedCoverGroupId: Long,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    /**
     * 本地书库定制：书架网格里的全宽前置区（文件夹网格）。
     *
     * 放在同一个 LazyVerticalGrid 里，文件夹卡片与书籍一起滚动，
     * 文件夹再多也不会把书挤出屏幕。
     */
    folderSlot: (@Composable () -> Unit)? = null,
) {
    if (books.isEmpty() && folderSlot == null) {
        if (!isCurrentPage) return
        if (uiState.isSearch) {
            EmptyMessage(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = paddingValues.calculateTopPadding(),
                        bottom = 120.dp.coerceAtLeast(bottomOverlayPadding)
                    ),
                message = stringResource(R.string.bookshelf_empty_global_search),
                buttonText = stringResource(R.string.global_search),
                onButtonClick = onGlobalSearch
            )
        } else if (!uiState.isInitialLoading) {
            EmptyMessage(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = paddingValues.calculateTopPadding(),
                        bottom = 120.dp.coerceAtLeast(bottomOverlayPadding)
                    ),
                messageResId = R.string.bookshelf_empty
            )
        }
        return
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val bookshelfLayoutMode = if (isLandscape) {
        uiState.settings.bookshelfLayoutModeLandscape
    } else {
        uiState.settings.bookshelfLayoutModePortrait
    }
    val bookshelfLayoutGrid = if (isLandscape) {
        uiState.settings.bookshelfLayoutGridLandscape
    } else {
        uiState.settings.bookshelfLayoutGridPortrait
    }
    val bookshelfLayoutList = if (isLandscape) {
        uiState.settings.bookshelfLayoutListLandscape
    } else {
        uiState.settings.bookshelfLayoutListPortrait
    }
    val columns = if (bookshelfLayoutMode == 0) bookshelfLayoutList else bookshelfLayoutGrid
    val isGridMode = bookshelfLayoutMode != 0
    val bookItemGridStyle = uiState.settings.bookshelfGridLayout
    // 沉浸网格：仅紧凑/仅封面样式生效——封面之间只留 1dp，左右直接贴屏幕边，封面不带圆角
    val immersiveGrid = isGridMode && uiState.settings.gridImmersiveActive
    val gridSpacing = if (immersiveGrid) 1.dp else 8.dp
    // 系列抽屉要把上下操作条铺到屏幕边、成员区再缩回网格内容边距，这里先取同一份口径
    val seriesEdgeInset =
        if (immersiveGrid) 0.dp else bookshelfCoverGridSidePadding()
    // 关闭「固定列数」时列数由封面宽度推出：单元格最小宽度 = 封面 + 左右内边距（沉浸模式下无内边距）。
    val coverItemPadding = if (immersiveGrid) 0 else 4
    val gridCells = if (isGridMode && !uiState.settings.bookshelfGridFixedColumns) {
        GridCells.Adaptive(minSize = (uiState.settings.bookshelfGridCoverWidth + coverItemPadding * 2).dp)
    } else {
        GridCells.Fixed(columns.coerceAtLeast(1))
    }
    val bookItemIsCompact = uiState.settings.bookshelfLayoutCompact
    val bookItemTitleSmallFont = uiState.settings.bookshelfTitleSmallFont
    val bookItemTitleCenter = uiState.settings.bookshelfTitleCenter
    val bookItemTitleMaxLines = uiState.settings.bookshelfTitleMaxLines
    val bookItemCoverShadow = uiState.settings.bookshelfCoverShadow
    val showFastScroll = uiState.settings.showBookshelfFastScroller
    val listContentDescription = stringResource(R.string.bookshelf)
    val hapticFeedback = LocalHapticFeedback.current
    val displayBooks = draggingBooks ?: pendingSavedBooks ?: books
    // 折叠只在非编辑、非搜索态生效：编辑态要保住「网格索引 == 书索引」供拖拽重排，
    // 搜索态要能直接看到命中的那一卷，不能被收纳夹吞掉。
    val collapseSeries = !uiState.isEditMode && !uiState.isSearch
    val headerStyle = uiState.settings.headerStyle
    val leadingContent: (@Composable (Dp) -> Unit)? =
        if (headerStyle != BookshelfHeaderStyle.Hidden && collapseSeries && !canReorderBooks) {
            val featuredBooks = remember(books, uiState.privateAccess, uiState.privateSettings) {
                books.asSequence()
                    .filterNot(uiState::isBookLocked)
                    .map { it.book }
                    .toList()
            }
            val shelfBooks = remember(featuredBooks) {
                featuredBooks.map { book ->
                    BookshelfHeaderBook(
                        bookUrl = book.bookUrl,
                        title = book.name,
                        author = book.author,
                        cover = book.getDisplayCover(),
                        origin = book.origin,
                    )
                }.toImmutableList()
            }
            if (shelfBooks.isEmpty()) null else {
                { diagonalHeight ->
                    BookshelfHeader(
                        style = headerStyle,
                        books = shelfBooks,
                        diagonalHeight = diagonalHeight,
                        onOpen = { onBookClick(featuredBooks[it], null) },
                        onPreview = { onBookLongClick(featuredBooks[it], null) },
                        modifier = Modifier
                            .extendIntoHorizontalPadding(seriesEdgeInset)
                            .padding(vertical = BookshelfLeadingVerticalPadding),
                    )
                }
            }
        } else {
            null
        }
    val expandedSeriesName = uiState.expandedSeriesName
    val entries = remember(
        displayBooks,
        collapseSeries,
        uiState.seriesCovers,
        expandedSeriesName,
    ) {
        buildBookshelfEntries(
            books = displayBooks,
            collapseSeries = collapseSeries,
            seriesCovers = uiState.seriesCovers,
            expandedSeries = expandedSeriesName,
        )
    }
    // 本地书库定制：书籍在文件夹之间移动后重新对齐滚动位置。
    //
    // 触发场景：书读完自动进「已读」、或在详情页手动「移动到文件夹」——首页列表会少一本。
    // LazyGrid 的滚动位置是「index + 偏移」：列表少了一本，同一个 index 指向的已经换成下一本，
    // 页面上看就是"位置偏了"。
    // 这里持续记住首屏第一本书的 key 与它的顶部偏移，只要列表发生「书增删」就按 key 重新对齐：
    //   · 那本书还在（只是别的书被移走）→ 精确回到原来的位置；
    //   · 那本书自己被移走 → 退到它下面最近的一本还在的书，视觉上只少一本、不整屏跳。
    val bookItemsStartIndex =
        (if (leadingContent != null) 1 else 0) + (if (folderSlot != null) 1 else 0)
    val bookAnchor = remember { BookshelfBookAnchor() }
    // 只在「滚动停止」时记一次锚点。
    // 旧写法用 snapshotFlow 盯着 gridState.layoutInfo —— 它在滚动时每帧都变，
    // 等于每帧在主线程跑一次 visibleItemsInfo 遍历并分配一个 Pair，实测就是上下滑
    // 持续掉帧的来源之一。锚点只在「列表增删后校正位置」时用到，取静止态那版才对。
    LaunchedEffect(gridState, bookItemsStartIndex) {
        snapshotFlow { gridState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling) return@collect
                val info = gridState.layoutInfo
                val firstBook = info.visibleItemsInfo
                    .firstOrNull { it.index >= bookItemsStartIndex } ?: return@collect
                val key = firstBook.key as? String ?: return@collect
                bookAnchor.key = key
                bookAnchor.offset = -firstBook.offset.y
            }
    }
    LaunchedEffect(entries) {
        val keys = entries.map { it.key }
        val previous = bookAnchor.keys
        bookAnchor.keys = keys
        val anchorKey = bookAnchor.key ?: return@LaunchedEffect
        if (previous.isEmpty()) return@LaunchedEffect
        // 先建一次索引。旧写法在这条 effect 里对 entries 反复 indexOfFirst，
        // 「锚点那本书自己被移走」的分支更是 previous.drop(...) 里再嵌 indexOfFirst，
        // 最坏 O(n²)：几千本书、读完一本自动归档时就是主线程几百毫秒的纯查找。
        val indexByKey = HashMap<String, Int>(keys.size * 2)
        keys.forEachIndexed { index, key -> indexByKey[key] = index }
        // 纯顺序变化（拖拽重排）不插手，否则会和拖拽动画打架
        if (previous.size == keys.size && previous.all { it in indexByKey }) {
            return@LaunchedEffect
        }
        val targetIndex = indexByKey[anchorKey]
        if (targetIndex != null) {
            gridState.scrollToItem(bookItemsStartIndex + targetIndex, bookAnchor.offset)
        } else {
            val oldIndex = previous.indexOf(anchorKey)
            if (oldIndex >= 0) {
                var neighbour: Int? = null
                for (i in oldIndex + 1 until previous.size) {
                    val candidate = indexByKey[previous[i]]
                    if (candidate != null) {
                        neighbour = candidate
                        break
                    }
                }
                if (neighbour != null) {
                    gridState.scrollToItem(bookItemsStartIndex + neighbour, 0)
                }
            }
        }
    }
    // 切换分组/进入搜索或编辑态时收起面板，避免展开状态跨上下文残留
    LaunchedEffect(uiState.selectedGroupId, collapseSeries) {
        if (!collapseSeries) onSeriesExpandChange(null)
    }
    val coverContext = LocalContext.current
    val coverScope = rememberCoroutineScope()
    var coverTargetSeries by remember { mutableStateOf<String?>(null) }
    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val target = coverTargetSeries
        coverTargetSeries = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        coverScope.launch {
            saveSeriesCover(coverContext, uri)?.let { path ->
                onSeriesSetCover(target, path)
            }
        }
    }
    val reorderableState = rememberReorderableLazyGridState(gridState) { from, to ->
        if (canReorderBooks) {
            onMoveBook(from.index, to.index, displayBooks)
            hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }
    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            onDragFinished()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(
                with(sharedTransitionScope) {
                    if (this != null) Modifier.skipToLookaheadSize() else Modifier
                }
            )
    ) {
        val contentPadding = adaptiveContentPaddingBookshelfCoverGrid(
            top = paddingValues.calculateTopPadding(),
            bottom = bookshelfPageBottomPadding(uiState.useRaisedBottomInset, bottomOverlayPadding),
            immersive = immersiveGrid,
        )
        val verticalSpacing = if (isGridMode) gridSpacing else 0.dp
        val diagonalHeight = diagonalBookshelfHeaderHeight(
            viewportHeight = diagonalViewportHeight,
            spacing = BookshelfLeadingVerticalPadding * 2 + verticalSpacing,
        )
        val leadingItemHeight = if (showFastScroll && leadingContent != null) {
            val shelfHeight = if (headerStyle == BookshelfHeaderStyle.Diagonal) {
                diagonalHeight
            } else {
                dimensionalBookshelfHeight(maxWidth)
            }
            with(LocalDensity.current) {
                (shelfHeight.roundToPx() + 2 * BookshelfLeadingVerticalPadding.roundToPx()).toDp()
            }
        } else {
            null
        }
        FastScrollLazyVerticalGrid(
            columns = gridCells,
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = listContentDescription
                    testTagsAsResourceId = true
                }
                .testTag("bookshelf_list")
                .then(
                    with(sharedTransitionScope) {
                        if (this != null) Modifier.skipToLookaheadSize() else Modifier
                    }
                ),
            contentPadding = contentPadding,
            // 列表模式同样支持每行多本：卡片宽度被切分后，相邻卡片的边框会贴成一条线，
            // 所以水平方向也要留间距，取与网格一致的间距（垂直方向由卡片自身 4dp 内边距提供）。
            // 沉浸网格下卡片不再留内边距，间距收窄到 1dp 就是封面之间唯一的间隙。
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
            horizontalArrangement = Arrangement.spacedBy(gridSpacing),
            showFastScroll = showFastScroll,
            leadingItemHeight = leadingItemHeight,
        ) {
            if (leadingContent != null) {
                item(key = BookshelfLeadingItemKey, span = { GridItemSpan(maxLineSpan) }) {
                    leadingContent(diagonalHeight)
                }
            }
            // 本地书库定制：文件夹网格作为全宽前置项，与书籍同处一个滚动容器。
            // 它是「单个 item」，自身高度一变（新建/删除文件夹、卡片换行），下面的书就整体位移。
            // LazyGrid 的 key 锚定只处理「item 增删或换位」，不管「某个 item 自己长高」，
            // 所以这里按高度差反向滚动一次，把视觉位置钉住。
            if (folderSlot != null) {
                item(key = BookshelfFolderSlotKey, span = { GridItemSpan(maxLineSpan) }) {
                    val slotScope = rememberCoroutineScope()
                    var slotHeight by remember { mutableStateOf(0) }
                    Box(
                        modifier = Modifier.onSizeChanged { size ->
                            val previous = slotHeight
                            slotHeight = size.height
                            // firstVisibleItemIndex == 0 说明用户就在顶部，高度变化本来就不该补偿
                            if (previous > 0 && size.height != previous &&
                                gridState.firstVisibleItemIndex > 0
                            ) {
                                val delta = (size.height - previous).toFloat()
                                slotScope.launch { gridState.scrollBy(delta) }
                            }
                        }
                    ) {
                        folderSlot()
                    }
                }
            }
            // item lambda 不能再捕获整个 uiState：BookshelfUiState 是 50+ 字段的 data class，
            // 内含 items / visibleGroupBooks / groupPreviews 等**全部书列表**；而它每次
            // 都由 ViewModel 的两层 combine + copy 产生**新实例**，Compose 判定 item 是否
            // 需要重组时只能走 equals —— 对每本书的 28 个字段做 String.equals。
            // 书架页实测就是这一条：主线程 3.2s 全耗在 BookUiItem.equals 链上。
            // 这里先把 item 真正用到的字段拆成稳定引用，lambda 只捕获它们，
            // changed() 的比较面就从「整库书」缩回「几个小对象」。
            val itemSettings = uiState.settings
            val itemCustomTagColors = if (uiState.enableCustomTagColors) {
                uiState.customTagColors
            } else {
                persistentListOf()
            }
            val itemIsSearch = uiState.isSearch
            val itemSearchKey = uiState.searchKey
            val itemIsEditMode = uiState.isEditMode
            val itemUpdatingBooks = uiState.updatingBooks
            val itemPrivateAccess = uiState.privateAccess
            val itemPrivateSettings = uiState.privateSettings
            // 不能用 remember 包：itemsIndexed 的参数位置不在 @Composable 上下文里。
            // 纯 lambda 即可——调用方比较的是 `uiState` 这一份实例，
            // 不再是整个 data class 的 equals。
            val itemIsBookLocked: (BookUiItem) -> Boolean = { bookUi ->
                bookUi.isLocked(itemPrivateAccess, itemPrivateSettings.verifyOnOpenBook)
            }

            itemsIndexed(
                items = entries,
                key = { _, entry -> entry.key },
                // 展开面板独占一整行，做到「在书架里就地打开文件夹」
                span = { _, entry ->
                    if (entry is BookshelfEntry.SeriesPanel) {
                        GridItemSpan(maxLineSpan)
                    } else {
                        GridItemSpan(1)
                    }
                },
            ) { index, entry ->
                if (entry is BookshelfEntry.SeriesPanel) {
                    val panelSeries = entry.series
                    BookshelfSeriesPanel(
                        settings = itemSettings,
                        customTagColors = itemCustomTagColors,
                        series = panelSeries,
                        columns = columns,
                        // 列数与间距必须和上面的 LazyGrid 同一口径：关闭「固定列数」时
                        // 真实列数由可用宽度推出，面板在自身宽度上重算一遍。
                        adaptiveColumns = isGridMode && !itemSettings.bookshelfGridFixedColumns,
                        minCellWidthDp = (itemSettings.bookshelfGridCoverWidth +
                                coverItemPadding * 2).toFloat(),
                        spacing = gridSpacing,
                        edgeInset = seriesEdgeInset,
                        layoutMode = bookshelfLayoutMode,
                        gridStyle = bookItemGridStyle,
                        immersive = immersiveGrid,
                        isCompact = bookItemIsCompact,
                        titleSmallFont = bookItemTitleSmallFont,
                        titleCenter = bookItemTitleCenter,
                        titleMaxLines = bookItemTitleMaxLines,
                        coverShadow = bookItemCoverShadow,
                        isLocked = itemIsBookLocked,
                        isUpdating = { itemUpdatingBooks.contains(it.book.bookUrl) },
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        sharedCoverSourceId = bookshelfSharedCoverSourceId(sharedCoverGroupId),
                        onBookClick = { item, sharedCoverKey ->
                            // 不在跳转阅读器前收起抽屉：状态在 ViewModel，返回后仍保持展开
                            if (itemIsBookLocked(item)) {
                                onLockedBookClick(item.book.bookUrl)
                            } else {
                                onBookClick(item.book, sharedCoverKey)
                            }
                        },
                        onBookLongClick = { item, sharedCoverKey ->
                            // 长按进详情同样不收起抽屉：展开状态在 ViewModel 里，
                            // 这里主动清掉会让返回书架时抽屉凭空消失
                            onBookLongClick(item.book, sharedCoverKey)
                        },
                        onCollapse = { onSeriesExpandChange(null) },
                        onPickCover = {
                            coverTargetSeries = panelSeries.name
                            coverPicker.launch("image/*")
                        },
                        onResetCover = { onSeriesSetCover(panelSeries.name, null) },
                        onRename = { onSeriesRename(panelSeries.name) },
                        onManageMembers = {
                            onSeriesManage(
                                panelSeries.members.mapTo(hashSetOf()) { it.book.bookUrl }
                            )
                        },
                        onDissolve = {
                            onSeriesDissolve(panelSeries.name, panelSeries.members.size)
                        },
                    )
                    return@itemsIndexed
                }
                if (entry is BookshelfEntry.Series) {
                    BookshelfSeriesCard(
                        settings = itemSettings,
                        series = entry,
                        previewBooks = remember(
                            entry.members,
                            itemPrivateAccess,
                            itemPrivateSettings,
                        ) {
                            entry.members.filterNot { itemIsBookLocked(it) }.take(4)
                        },
                        layoutMode = bookshelfLayoutMode,
                        gridStyle = bookItemGridStyle,
                        immersive = immersiveGrid,
                        isCompact = bookItemIsCompact,
                        titleSmallFont = bookItemTitleSmallFont,
                        titleCenter = bookItemTitleCenter,
                        titleMaxLines = bookItemTitleMaxLines,
                        coverShadow = bookItemCoverShadow,
                        expanded = expandedSeriesName == entry.name,
                        onClick = {
                            onSeriesExpandChange(
                                if (expandedSeriesName == entry.name) null else entry.name
                            )
                        },
                        onPickCover = {
                            coverTargetSeries = entry.name
                            coverPicker.launch("image/*")
                        },
                        onResetCover = { onSeriesSetCover(entry.name, null) },
                        onRename = { onSeriesRename(entry.name) },
                        onManageMembers = {
                            onSeriesManage(
                                entry.members.mapTo(hashSetOf()) { it.book.bookUrl }
                            )
                        },
                        onDissolve = { onSeriesDissolve(entry.name, entry.members.size) },
                    )
                    // 单本分支保持原有层级与「网格索引 == 书索引」的重排语义
                    return@itemsIndexed
                }
                val bookUi = (entry as BookshelfEntry.Single).item
                val isSelected = selectedBookUrls.contains(bookUi.book.bookUrl)
                val sharedCoverKey = bookCoverSharedElementKey(
                    bookUi.book.bookUrl,
                    bookshelfSharedCoverSourceId(sharedCoverGroupId)
                )
                ReorderableItem(
                    state = reorderableState,
                    key = bookUi.book.bookUrl,
                    enabled = canReorderBooks
                ) { isDragging ->
                    val bookLocked = itemIsBookLocked(bookUi)
                    // 锁定 ⇄ 解锁的过渡在 BookItem 内部完成：封面走模糊深度、文字走占位替换。
                    // 不在这一层整体模糊，是因为整体 blur 会把封面圆角与阴影一起糊掉。
                    BookItem(
                        settings = itemSettings,
                        customTagColors = itemCustomTagColors,
                        bookUi = bookUi,
                        modifier = Modifier
                            .reorderAccessibility(
                                index = index,
                                itemCount = displayBooks.size,
                                enabled = canReorderBooks,
                            ) { from, to ->
                                onDragStarted(displayBooks)
                                onMoveBook(from, to, displayBooks)
                                onDragFinished()
                            }
                            .then(
                                if (canReorderBooks) {
                                    Modifier.longPressDraggableHandle(
                                        onDragStarted = {
                                            onDragStarted(displayBooks)
                                            hapticFeedback.performHapticFeedback(
                                                HapticFeedbackType.GestureThresholdActivate
                                            )
                                        },
                                        onDragStopped = {
                                            hapticFeedback.performHapticFeedback(
                                                HapticFeedbackType.GestureEnd
                                            )
                                        }
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .graphicsLayer {
                                alpha = if (isDragging) 0.5f else 1f
                            },
                        layoutMode = bookshelfLayoutMode,
                        isSelected = isSelected,
                        gridStyle = bookItemGridStyle,
                        immersive = immersiveGrid,
                        isCompact = bookItemIsCompact,
                        isUpdating = itemUpdatingBooks.contains(bookUi.book.bookUrl),
                        locked = bookLocked,
                        titleSmallFont = bookItemTitleSmallFont,
                        titleCenter = bookItemTitleCenter,
                        titleMaxLines = bookItemTitleMaxLines,
                        coverShadow = bookItemCoverShadow,
                        isSearchMode = itemIsSearch,
                        searchKey = itemSearchKey,
                        isEditMode = itemIsEditMode,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        sharedCoverKey = sharedCoverKey,
                        onClick = {
                            if (itemIsEditMode) {
                                onToggleBookSelection(bookUi)
                            } else if (bookLocked) {
                                onLockedBookClick(bookUi.book.bookUrl)
                            } else {
                                onBookClick(bookUi.book, sharedCoverKey)
                            }
                        },
                        onLongClick = if (canReorderBooks) {
                            null
                        } else {
                            {
                                if (itemIsEditMode) {
                                    onToggleBookSelection(bookUi)
                                } else {
                                    // 长按一律进详情页：脱敏渲染在详情页内完成，
                                    // 不给"长按只弹验证、进不去详情"的分叉
                                    onBookLongClick(bookUi.book, sharedCoverKey)
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

private const val BookshelfLeadingItemKey = "bookshelf:leading"
private const val BookshelfFolderSlotKey = "bookshelf:folderSlot"
private val BookshelfLeadingVerticalPadding = 8.dp

private fun bookshelfPageBottomPadding(useRaisedBottomInset: Boolean, overlayPadding: Dp): Dp =
    (if (useRaisedBottomInset) 120.dp else 8.dp).coerceAtLeast(overlayPadding)
