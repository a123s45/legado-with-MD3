package io.legado.app.ui.rss.repo

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.base.BaseComposeActivity
import io.legado.app.data.repository.RssRepository
import io.legado.app.help.source.BuiltinRssEntry
import io.legado.app.help.source.BuiltinRssSourceRepo
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * 本地书库定制：可选的内置订阅源。
 *
 * 添加的是「订阅源」，不是书源：到「订阅」页面点进去即可从网站拉取书源列表。
 * 默认不添加，必须手动点「添加到订阅」。
 */
class BuiltinRssSourceActivity : BaseComposeActivity() {

    private val rssRepository by inject<RssRepository>()

    @Composable
    override fun Content() {
        BuiltinRssSourceScreen(
            rssRepository = rssRepository,
            onBack = { finish() }
        )
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(
                Intent(context, BuiltinRssSourceActivity::class.java)
            )
        }
    }
}

private data class RssRepoRow(
    val entry: BuiltinRssEntry,
    val builtin: Boolean,
    val addedSourceUrls: List<String> = emptyList(),
    val running: Boolean = false,
    val message: String? = null,
    val failed: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuiltinRssSourceScreen(
    rssRepository: RssRepository,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var rows by remember { mutableStateOf<List<RssRepoRow>>(emptyList()) }
    var showAddDialog by remember { mutableStateOf(false) }

    suspend fun reload() {
        val builtin = BuiltinRssSourceRepo.builtinEntries(context)
        val custom = BuiltinRssSourceRepo.customEntries(context)
        val previous = rows.associateBy { it.entry.url }
        rows = (builtin.map { it to true } + custom.map { it to false }).map { (entry, isBuiltin) ->
            // 记录里的订阅源如果已经被用户在「订阅」页删掉，就不算已添加
            val recorded = BuiltinRssSourceRepo.addedSourceUrls(context, entry.url)
            val alive = recorded.filter { rssRepository.getByKey(it) != null }
            if (alive.size != recorded.size) {
                if (alive.isEmpty()) BuiltinRssSourceRepo.forgetAdded(context, entry.url)
                else BuiltinRssSourceRepo.rememberAdded(context, entry.url, alive)
            }
            RssRepoRow(
                entry = entry,
                builtin = isBuiltin,
                addedSourceUrls = alive,
                running = previous[entry.url]?.running == true,
                message = previous[entry.url]?.message,
                failed = previous[entry.url]?.failed == true,
            )
        }
    }

    LaunchedEffect(Unit) { reload() }

    fun add(row: RssRepoRow) {
        rows = rows.map { if (it.entry.url == row.entry.url) it.copy(running = true) else it }
        scope.launch {
            val result = runCatching { BuiltinRssSourceRepo.addToApp(row.entry) }
            result.onSuccess { sourceUrls ->
                BuiltinRssSourceRepo.rememberAdded(context, row.entry.url, sourceUrls)
                rows = rows.map {
                    if (it.entry.url == row.entry.url) it.copy(
                        running = false,
                        addedSourceUrls = sourceUrls,
                        message = "已添加到订阅，去「订阅」页面点进去就能拉书源",
                        failed = false,
                    ) else it
                }
            }.onFailure { e ->
                rows = rows.map {
                    if (it.entry.url == row.entry.url) it.copy(
                        running = false,
                        message = "添加失败：${e.localizedMessage ?: "未知错误"}",
                        failed = true,
                    ) else it
                }
            }
            snackbar.showSnackbar(
                result.exceptionOrNull()?.let { "「${row.entry.name}」添加失败" }
                    ?: "「${row.entry.name}」已添加到订阅"
            )
        }
    }

    fun remove(row: RssRepoRow) {
        scope.launch {
            // 移除失败时不能清"已添加"记录：记录丢了但订阅源还在 App 里，
            // 之后界面会显示未添加、又无法再走移除入口，变成孤儿
            val ok = runCatching { BuiltinRssSourceRepo.removeFromApp(row.addedSourceUrls) }.isSuccess
            if (ok) {
                BuiltinRssSourceRepo.forgetAdded(context, row.entry.url)
                snackbar.showSnackbar("已从订阅移除「${row.entry.name}」")
            } else {
                snackbar.showSnackbar("移除失败，请稍后重试：「${row.entry.name}」")
            }
            reload()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("内置订阅源") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("添加")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("这里加的是订阅源，不是书源", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "添加后到 App 的「订阅」页面，点进去就能从订阅源指向的网站拉取书源列表。" +
                                "不会往书源表里写任何东西；不想要了在这里移除即可。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { rows.forEach { if (!it.running) add(it) } },
                                enabled = rows.isNotEmpty() && rows.none { it.running }
                            ) { Text("全部添加") }
                            TextButton(onClick = { showAddDialog = true }) {
                                Text("添加订阅源地址")
                            }
                        }
                    }
                }
            }

            if (rows.isEmpty()) {
                item {
                    Text(
                        "还没有订阅源地址。点右上角「添加」填一个订阅源 JSON 地址。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            }

            items(rows, key = { it.entry.url }) { row ->
                RssRepoCard(
                    row = row,
                    onAdd = { add(row) },
                    onRemove = {
                        if (row.addedSourceUrls.isNotEmpty()) remove(row)
                        else {
                            BuiltinRssSourceRepo.removeCustom(context, row.entry.url)
                            scope.launch { reload() }
                        }
                    }
                )
            }
        }
    }

    if (showAddDialog) {
        AddRssRepoDialog(
            onConfirm = { name, url ->
                showAddDialog = false
                BuiltinRssSourceRepo.addCustom(context, name, url)
                scope.launch { reload() }
            },
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
private fun RssRepoCard(
    row: RssRepoRow,
    onAdd: () -> Unit,
    onRemove: () -> Unit,
) {
    val added = row.addedSourceUrls.isNotEmpty()
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        row.entry.name + if (row.builtin) "（内置）" else "",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        row.entry.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (row.entry.remark.isNotBlank()) {
                        Text(
                            row.entry.remark,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (row.running) {
                    CircularProgressIndicator(Modifier.size(20.dp))
                } else {
                    TextButton(onClick = onAdd) {
                        Icon(Icons.Default.RssFeed, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (added) "更新" else "添加到订阅")
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Delete, contentDescription = "移除")
                }
            }
            if (added) {
                Text(
                    "已添加 ${row.addedSourceUrls.size} 条订阅源",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            row.message?.let { message ->
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (row.failed) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun AddRssRepoDialog(
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加订阅源") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("名称（可留空）") }
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    label = { Text("订阅源 JSON 地址") }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, url) },
                enabled = url.isNotBlank()
            ) { Text("添加") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
