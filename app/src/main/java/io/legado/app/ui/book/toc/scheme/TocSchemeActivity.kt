package io.legado.app.ui.book.toc.scheme

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.base.BaseComposeActivity
import io.legado.app.data.repository.TocSchemeRepository
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

/**
 * 本地书库定制：章节方案选择页。
 *
 * 列出候选方案 -> 预览规则与命中标题 -> guard 校验 -> 一键应用 / 解除锁定。
 * 入口在书籍详情页菜单，仅本地 TXT 书籍可见。
 *
 * 数据访问全部经 TocSchemeRepository（UI 层禁止直连 DAO）。
 */
class TocSchemeActivity : BaseComposeActivity() {

    private val repository by inject<TocSchemeRepository>()
    private val bookUrl by lazy { intent.getStringExtra(EXTRA_BOOK_URL).orEmpty() }

    @Composable
    override fun Content() {
        TocSchemeScreen(
            bookUrl = bookUrl,
            repository = repository,
            onBack = { finish() },
            onApplied = { finish() }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (bookUrl.isBlank()) finish()
    }

    companion object {
        private const val EXTRA_BOOK_URL = "bookUrl"

        fun start(context: Context, bookUrl: String) {
            context.startActivity(
                Intent(context, TocSchemeActivity::class.java)
                    .putExtra(EXTRA_BOOK_URL, bookUrl)
                    // 允许从 Application context 启动（ViewModel 传入的是 app context）
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TocSchemeScreen(
    bookUrl: String,
    repository: TocSchemeRepository,
    onBack: () -> Unit,
    onApplied: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var bookName by remember { mutableStateOf("") }
    var locked by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<TocSchemeRepository.SchemeItem>>(emptyList()) }
    var applying by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(bookUrl) {
        loading = true
        withContext(Dispatchers.IO) {
            val page = repository.loadSchemes(bookUrl) ?: return@withContext
            bookName = page.bookName
            locked = page.locked
            items = page.items
        }
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("章节方案", style = MaterialTheme.typography.titleMedium)
                        if (bookName.isNotBlank()) {
                            Text(
                                bookName,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { repository.unlock(bookUrl) }
                                context.toastOnUi("已解除锁定，恢复自动分章")
                                onApplied()
                            }
                        },
                        enabled = locked && applying == null
                    ) {
                        Icon(
                            if (locked) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (locked) "解除锁定" else "未锁定")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                items.isEmpty() -> EmptyHint(Modifier.align(Alignment.Center))
                else -> LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items, key = { it.scheme.id }) { item ->
                        SchemeCard(
                            item = item,
                            applying = applying == item.scheme.id,
                            onApply = {
                                scope.launch {
                                    applying = item.scheme.id
                                    val msg = withContext(Dispatchers.IO) {
                                        repository.applyScheme(bookUrl, item.scheme)
                                    }
                                    applying = null
                                    context.toastOnUi(msg)
                                    if (msg.startsWith("已应用")) onApplied()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SchemeCard(
    item: TocSchemeRepository.SchemeItem,
    applying: Boolean,
    onApply: () -> Unit,
) {
    val scheme = item.scheme
    val guard = item.guard
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.isActive) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    scheme.name,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.isActive) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "当前生效",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("生效中", style = MaterialTheme.typography.labelSmall)
                }
            }

            Spacer(Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    scheme.rule,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.padding(8.dp),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.previewTitles.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("命中预览", style = MaterialTheme.typography.labelMedium)
                item.previewTitles.forEach { title ->
                    Text(
                        title,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            if (guard != null) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (guard.passed) Icons.Default.CheckCircle else Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (guard.passed) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (guard.passed) "误报防护通过" else "误报防护未通过",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (guard.passed) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    "连续率 ${"%.2f".format(guard.numConsecutiveRatio)} · " +
                        "均长 ${guard.avgLineLen} · 稳定率 ${"%.2f".format(guard.lenStableRatio)}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (!guard.passed && guard.reason.isNotBlank()) {
                    Text(
                        guard.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    scheme.source,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onApply,
                    enabled = !applying && !item.isActive && (guard?.passed != false)
                ) {
                    Text(
                        when {
                            applying -> "应用中…"
                            item.isActive -> "已生效"
                            guard?.passed == false -> "防护拦截"
                            else -> "应用此方案"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyHint(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("暂无可用方案", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "把 schemes.json 放到 App 的 filesDir 目录，或通过推送接口导入后重新打开本页。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
