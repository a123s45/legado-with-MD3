package io.legado.app.ui.book.manage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.data.entities.BookFolder
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.AppTextField
import io.legado.app.ui.widget.components.alert.AppAlertDialog
import io.legado.app.ui.widget.components.button.series.SmallPlainButton
import io.legado.app.ui.widget.components.card.SelectionItemCard
import io.legado.app.ui.widget.components.modalBottomSheet.AppModalBottomSheet
import io.legado.app.ui.widget.components.text.AppText

/**
 * 本地书库定制：文件夹管理面板。
 * 列出所有书库文件夹，支持重命名、删除；删除时可选是否连带删除文件夹内的书（含源文件）。
 */
@Composable
fun FolderManageSheet(
    show: Boolean,
    folders: List<BookFolder>,
    onDismissRequest: () -> Unit,
    onRename: (Long, String) -> Unit,
    onDelete: (folderId: Long, deleteBooks: Boolean) -> Unit,
) {
    var renaming by remember { mutableStateOf<BookFolder?>(null) }
    var deleting by remember { mutableStateOf<BookFolder?>(null) }
    var nameInput by remember { mutableStateOf("") }
    var deleteBooksTogether by remember { mutableStateOf(false) }

    AppModalBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        title = "文件夹管理",
    ) {
        if (folders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppText(text = "还没有文件夹", style = LegadoTheme.typography.bodyMedium)
            }
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(folders, key = { it.id }) { folder ->
                    SelectionItemCard(
                        title = folder.name,
                        isSelected = false,
                        onToggleSelection = {},
                        trailingAction = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SmallPlainButton(
                                    onClick = {
                                        renaming = folder
                                        nameInput = folder.name
                                    },
                                    icon = Icons.Default.Edit,
                                    contentDescription = "重命名",
                                )
                                SmallPlainButton(
                                    onClick = {
                                        deleting = folder
                                        deleteBooksTogether = false
                                    },
                                    icon = Icons.Default.Delete,
                                    contentDescription = "删除",
                                )
                            }
                        },
                        containerColor = LegadoTheme.colorScheme.surfaceContainerLow,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    AppAlertDialog(
        show = renaming != null,
        onDismissRequest = { renaming = null },
        title = "重命名文件夹",
        content = {
            AppTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = "文件夹名",
            )
        },
        confirmText = "确定",
        onConfirm = {
            val target = renaming
            if (target != null && nameInput.isNotBlank()) {
                onRename(target.id, nameInput.trim())
            }
            renaming = null
        },
        dismissText = "取消",
        onDismiss = { renaming = null },
    )

    AppAlertDialog(
        show = deleting != null,
        onDismissRequest = { deleting = null },
        title = "删除文件夹",
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppText(text = "删除文件夹「${deleting?.name.orEmpty()}」？")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = deleteBooksTogether,
                        onCheckedChange = { deleteBooksTogether = it },
                    )
                    AppText(
                        text = "同时删除文件夹里的书（含源文件）",
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        },
        confirmText = "删除",
        onConfirm = {
            val target = deleting
            if (target != null) {
                onDelete(target.id, deleteBooksTogether)
            }
            deleting = null
        },
        dismissText = "取消",
        onDismiss = { deleting = null },
    )
}
