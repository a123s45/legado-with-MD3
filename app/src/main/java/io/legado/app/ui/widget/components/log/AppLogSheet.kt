package io.legado.app.ui.widget.components.log

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.EmptyMessage
import io.legado.app.ui.widget.components.modalBottomSheet.AppModalBottomSheet
import io.legado.app.ui.widget.components.modalBottomSheet.SheetAction
import io.legado.app.ui.widget.components.text.AppText
import io.legado.app.utils.LogUtils
import kotlinx.collections.immutable.persistentListOf
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppLogSheet(
    show: Boolean,
    onDismissRequest: () -> Unit
) {
    var logs by remember { mutableStateOf(emptyList<LogEntry>()) }
    var showDetail by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    LaunchedEffect(show) {
        if (show) {
            logs = loadAllLogs()
        }
    }

    AppModalBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.log),
        // 左侧：导出。Android 11 之后文件管理器进不去 Android/data，
        // 日志文件再全也拿不出来，走系统分享把整段日志发出去。
        startSheetActions = persistentListOf(
            SheetAction(
                onClick = {
                    val text = buildString {
                        append("Legado 本地书库 定制版日志导出\n")
                        append("共 ${logs.size} 条\n\n")
                        logs.forEach { entry ->
                            if (entry.time > 0) {
                                append(LogUtils.logTimeFormat.format(Date(entry.time)))
                                append('\n')
                            }
                            append(entry.content)
                            append("\n\n")
                        }
                    }
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Legado日志导出")
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(send, "分享日志"))
                    }
                },
                icon = Icons.Default.Share,
                contentDescription = "导出日志",
            )
        ),
        endSheetAction = SheetAction(
            onClick = {
                clearAllLogs()
                logs = emptyList()
            },
            icon = Icons.Default.DeleteSweep,
            contentDescription = stringResource(R.string.clear),
        )
    ) {
        if (logs.isEmpty()) {
            EmptyMessage(modifier = Modifier.fillMaxWidth(),message = stringResource(R.string.no_logs))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(logs) { item ->
                    LogItem(item) {
                        showDetail = item.content
                    }
                }
            }
        }
    }

    LogDetailSheet(
        show = showDetail != null,
        title = "Log",
        content = showDetail.orEmpty(),
        onDismissRequest = { showDetail = null }
    )
}

private data class LogEntry(
    val time: Long,
    val message: String,
) {
    val content: String get() = message
}

private fun loadAllLogs(): List<LogEntry> {
    return AppLog.logs.map { (time, message, throwable) ->
        LogEntry(
            time = time,
            message = if (throwable == null) {
                message
            } else {
                "$message\n${throwable.stackTraceToString()}"
            }
        )
    }
}

private fun clearAllLogs() {
    AppLog.clear()
}

@Composable
private fun LogItem(
    item: LogEntry,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        AppText(
            text = buildString {
                if (item.time > 0) append(LogUtils.logTimeFormat.format(Date(item.time)))
            },
            style = LegadoTheme.typography.labelMedium,
            color = LegadoTheme.colorScheme.outline
        )
        AppText(
            text = item.message,
            style = LegadoTheme.typography.bodyMedium,
            color = LegadoTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 4.dp),
            maxLines = 2,
        )
    }
}
