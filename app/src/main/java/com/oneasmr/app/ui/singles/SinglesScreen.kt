package com.oneasmr.app.ui.singles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.oneasmr.app.R
import com.oneasmr.app.data.local.CollectionWithCount
import com.oneasmr.app.data.local.SingleFileKind
import com.oneasmr.app.data.local.settings.LibraryViewMode
import com.oneasmr.app.data.local.settings.SinglesOrder
import com.oneasmr.app.navigation.LocalBottomClusterHeight

/**
 * 单档库根标签页:收藏夹区(系统「收藏」置顶 + 自定义夹 + 新建)+
 * 全部文件卡片/列表(缩略图/标题/频道·时长、续播进度线、爱心快捷收藏、
 * 单个或多选批量加入收藏夹)。与作品库分体系 —— 无进度状态,组织方式即收藏夹。
 */
@Composable
fun SinglesScreen(
    onOpenFile: (fileId: Long) -> Unit,
    onOpenCollection: (collectionId: Long) -> Unit,
    onOpenScanRoots: () -> Unit,
    viewModel: SinglesViewModel = hiltViewModel(),
) {
    val strings = LocalResources.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    var createDialog by remember { mutableStateOf(false) }
    var membershipTarget by remember { mutableStateOf<SingleFileRow?>(null) }
    var removeTarget by remember { mutableStateOf<SingleFileRow?>(null) }
    var bindTarget by remember { mutableStateOf<SingleFileRow?>(null) }
    var sortMenu by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedFileIds by remember { mutableStateOf(setOf<Long>()) }
    var batchMembershipDialog by remember { mutableStateOf(false) }

    val availableFileIds = state.files.mapTo(mutableSetOf()) { it.file.id }
    val selectedVisibleFileIds = selectedFileIds.intersect(availableFileIds)
    val allSelected = availableFileIds.isNotEmpty() && selectedVisibleFileIds.size == availableFileIds.size

    fun exitSelectionMode() {
        selectionMode = false
        selectedFileIds = emptySet()
        batchMembershipDialog = false
    }

    BackHandler(enabled = selectionMode && !batchMembershipDialog) { exitSelectionMode() }
    LaunchedEffect(availableFileIds) {
        // 重扫或手动移除后，不让已不存在的 id 留在多选计数里。
        if (selectedVisibleFileIds.size != selectedFileIds.size) {
            selectedFileIds = selectedVisibleFileIds
        }
    }

    // 一次性提示(补全结果等)用 Toast:本页无 Scaffold/SnackbarHost。
    val context = LocalContext.current
    val message by viewModel.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.message.value = null
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                IconButton(onClick = ::exitSelectionMode) {
                    Icon(Icons.Filled.Close, contentDescription = strings.getString(R.string.exit_selection))
                }
                Column(Modifier.weight(1f)) {
                    Text(strings.getString(R.string.selection_count, selectedVisibleFileIds.size), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        strings.getString(R.string.selection_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        selectedFileIds = if (allSelected) emptySet() else availableFileIds
                    },
                    enabled = availableFileIds.isNotEmpty(),
                ) {
                    Icon(
                        Icons.Filled.SelectAll,
                        contentDescription = if (allSelected) strings.getString(R.string.deselect_all) else strings.getString(R.string.select_all),
                    )
                }
                IconButton(
                    onClick = { batchMembershipDialog = true },
                    enabled = selectedVisibleFileIds.isNotEmpty(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = strings.getString(R.string.batch_add_collection))
                }
            } else {
                Column(Modifier.weight(1f)) {
                    Text(
                        strings.getString(R.string.files),
                        style = MaterialTheme.typography.displaySmall,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 18.sp,
                            maxFontSize = MaterialTheme.typography.displaySmall.fontSize,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        strings.getString(R.string.file_count, state.files.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { selectionMode = true }) {
                    Icon(Icons.Filled.Checklist, contentDescription = strings.getString(R.string.multi_select))
                }
                SinglesViewModeToggle(mode = viewMode, onSelect = viewModel::setViewMode)
                Box {
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(
                            Icons.Filled.Sort,
                            contentDescription = strings.getString(R.string.sort_current, state.order.label, state.order.directionLabel(state.sortDescending)),
                        )
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        SinglesOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(order.label) },
                                leadingIcon = {
                                    RadioButton(
                                        selected = state.order == order,
                                        onClick = null,
                                    )
                                },
                                trailingIcon = if (state.order == order) {
                                    {
                                        Icon(
                                            if (state.sortDescending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                            contentDescription = if (state.sortDescending) strings.getString(R.string.descending) else strings.getString(R.string.ascending),
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    viewModel.setOrder(order)
                                    sortMenu = false
                                },
                            )
                        }
                        HorizontalDivider()
                        listOf(false, true).forEach { descending ->
                            DropdownMenuItem(
                                text = { Text(state.order.directionLabel(descending)) },
                                leadingIcon = {
                                    RadioButton(selected = state.sortDescending == descending, onClick = null)
                                },
                                onClick = {
                                    viewModel.setSortDescending(descending)
                                    sortMenu = false
                                },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(strings.getString(R.string.remove_missing)) },
                            onClick = {
                                sortMenu = false
                                viewModel.removeAllMissing()
                            },
                        )
                    }
                }
            }
        }

        if (state.files.isEmpty()) {
            SinglesEmptyState(
                hasSingleRoot = state.hasSingleRoot,
                onOpenScanRoots = onOpenScanRoots,
            )
            return@Column
        }

        val headerInset = if (viewMode == LibraryViewMode.GRID) 4.dp else 16.dp
        SingleFileBrowser(
            files = state.files,
            viewMode = viewMode,
            onOpenFile = onOpenFile,
            onToggleFavorite = viewModel::toggleFavorite,
            selectionMode = selectionMode,
            selectedFileIds = selectedVisibleFileIds,
            onToggleSelected = { row ->
                selectedFileIds = if (row.file.id in selectedFileIds) {
                    selectedFileIds - row.file.id
                } else {
                    selectedFileIds + row.file.id
                }
            },
            overflowActions = { row ->
                buildList {
                    add(
                        RowAction(strings.getString(R.string.multi_select)) {
                            selectionMode = true
                            selectedFileIds = selectedFileIds + row.file.id
                        },
                    )
                    add(RowAction(strings.getString(R.string.add_collection_menu)) { membershipTarget = row })
                    // 有 ID 一键补全；无 ID 先手动关联链接。
                    if (row.file.youtubeId != null) {
                        add(RowAction(strings.getString(R.string.fetch_online)) { viewModel.enrich(row.file.id) })
                    } else {
                        add(RowAction(strings.getString(R.string.link_video_menu)) { bindTarget = row })
                    }
                    add(RowAction(strings.getString(R.string.remove_from_library)) { removeTarget = row })
                }
            },
            headerContent = {
                Column {
                    if (!selectionMode) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = headerInset, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                strings.getString(R.string.collections),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { createDialog = true }) {
                                Icon(Icons.Filled.Add, contentDescription = strings.getString(R.string.new_collection))
                            }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = headerInset),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.collections, key = { it.collection.id }) { entry ->
                                CollectionCard(entry = entry, onClick = { onOpenCollection(entry.collection.id) })
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = headerInset, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(strings.getString(R.string.all_files), style = MaterialTheme.typography.titleMedium)
                        if (!selectionMode && viewMode == LibraryViewMode.GRID) {
                            SingleFileLongPressHint(Modifier.weight(1f).padding(start = 12.dp))
                        }
                    }
                }
            },
        )
    }

    if (createDialog) {
        CreateCollectionDialog(
            onConfirm = {
                viewModel.createCollection(it)
                createDialog = false
            },
            onDismiss = { createDialog = false },
        )
    }
    membershipTarget?.let { target ->
        MembershipDialog(
            fileTitle = target.file.displayTitle,
            collections = state.collections,
            initialMembership = state.memberships[target.file.id].orEmpty(),
            onToggle = { collectionId, member ->
                viewModel.setMembership(target.file.id, collectionId, member)
            },
            onCreate = { createDialog = true },
            onDismiss = { membershipTarget = null },
        )
    }
    if (batchMembershipDialog) {
        BatchMembershipDialog(
            fileCount = selectedVisibleFileIds.size,
            collections = state.collections,
            onConfirm = { collectionIds ->
                viewModel.addFilesToCollections(selectedVisibleFileIds, collectionIds)
                exitSelectionMode()
            },
            onCreate = { createDialog = true },
            onDismiss = { batchMembershipDialog = false },
        )
    }
    removeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            title = { Text(strings.getString(R.string.remove_file_title)) },
            text = { Text(strings.getString(R.string.remove_file_message, target.file.displayTitle)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeFile(target.file.id)
                        removeTarget = null
                    },
                ) { Text(strings.getString(R.string.remove)) }
            },
            dismissButton = { TextButton(onClick = { removeTarget = null }) { Text(strings.getString(R.string.cancel)) } },
        )
    }
    bindTarget?.let { target ->
        var link by remember(target.file.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { bindTarget = null },
            title = { Text(strings.getString(R.string.link_video)) },
            text = {
                Column {
                    Text(
                        strings.getString(R.string.link_video_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = link,
                        onValueChange = { link = it },
                        singleLine = true,
                        label = { Text("https://youtu.be/…") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.bindLink(target.file.id, link)
                        bindTarget = null
                    },
                    enabled = link.isNotBlank(),
                ) { Text(strings.getString(R.string.link_and_fetch)) }
            },
            dismissButton = { TextButton(onClick = { bindTarget = null }) { Text(strings.getString(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SinglesEmptyState(hasSingleRoot: Boolean, onOpenScanRoots: () -> Unit) {
    val strings = LocalResources.current
    Column(
        Modifier
            .fillMaxSize()
            // 同 LibraryScreen 空态:底部悬浮簇是覆盖层,先避让再居中。
            .padding(bottom = LocalBottomClusterHeight.current)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Outlined.FolderSpecial,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            if (hasSingleRoot) strings.getString(R.string.files_empty) else strings.getString(R.string.files_no_folder),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (hasSingleRoot) {
                strings.getString(R.string.files_scan_hint)
            } else {
                strings.getString(R.string.files_add_hint)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onOpenScanRoots) { Text(strings.getString(R.string.open_folders)) }
    }
}

/** 收藏夹卡片:系统夹带实心心形,自定义夹用歌单图标;副行为成员数。 */
@Composable
private fun CollectionCard(entry: CollectionWithCount, onClick: () -> Unit) {
    val strings = LocalResources.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (entry.collection.isSystem) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (entry.collection.isSystem) Icons.Filled.Favorite else Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (entry.collection.isSystem) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(entry.collection.displayName(strings), style = MaterialTheme.typography.titleSmall)
                Text(
                    strings.getString(R.string.collection_count, entry.fileCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 行溢出菜单的一个操作项。 */
internal data class RowAction(val label: String, val action: () -> Unit)

/** 文件行:16:9 缩略图 + 标题/频道·时长 + 续播进度线 + 爱心 + 溢出菜单。 */
@Composable
internal fun SingleFileListRow(
    row: SingleFileRow,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    overflowActions: List<RowAction>,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelected: () -> Unit = {},
) {
    val strings = LocalResources.current
    val file = row.file
    val greyed = file.missing
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (selectionMode && selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    Color.Transparent
                },
            )
            .clickable(
                enabled = selectionMode || !greyed,
                onClickLabel = if (selectionMode) {
                    if (selected) strings.getString(R.string.deselect) else strings.getString(R.string.select_file)
                } else {
                    null
                },
                onClick = { if (selectionMode) onToggleSelected() else onClick() },
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(112.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = file.thumbSource,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceVariant),
                error = ColorPainter(MaterialTheme.colorScheme.surfaceVariant),
            )
            if (file.thumbSource == null) {
                Icon(
                    if (file.kind == SingleFileKind.VIDEO) Icons.Outlined.Videocam else Icons.Outlined.AudioFile,
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            row.progressFraction?.let { fraction ->
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                file.displayTitle,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = if (greyed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                listOfNotNull(
                    file.channel,
                    file.durationMs?.let { formatDuration(it) },
                ).joinToString(" · ").ifEmpty { if (file.kind == SingleFileKind.VIDEO) strings.getString(R.string.video) else strings.getString(R.string.audio) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (greyed) {
                AssistChip(
                    onClick = {},
                    label = { Text(strings.getString(R.string.missing), style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        if (selectionMode) {
            Spacer(Modifier.width(8.dp))
            Checkbox(checked = selected, onCheckedChange = null)
        } else {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (row.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = strings.getString(if (row.isFavorite) R.string.unfavorite else R.string.add_to_favorites),
                    tint = if (row.isFavorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            SingleFileOverflowMenu(overflowActions)
        }
    }
}

@Composable
private fun CreateCollectionDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val strings = LocalResources.current
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.getString(R.string.new_collection)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(strings.getString(R.string.name)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(strings.getString(R.string.create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.getString(R.string.cancel)) } },
    )
}

/** 勾选式多夹归属对话框(播放列表语义:一文件可进多夹)。 */
@Composable
private fun MembershipDialog(
    fileTitle: String,
    collections: List<CollectionWithCount>,
    initialMembership: Set<Long>,
    onToggle: (collectionId: Long, member: Boolean) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalResources.current
    // 勾选态以本地乐观状态呈现:父层的整表流回推有一拍延迟,直接读流
    // 会让勾选框「点了不动」。初始值取自当前成员关系。
    var checked by remember(fileTitle) { mutableStateOf(initialMembership) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.getString(R.string.add_to_collection)) },
        text = {
            Column {
                Text(
                    fileTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                collections.forEach { entry ->
                    val id = entry.collection.id
                    val isChecked = id in checked
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                checked = if (isChecked) checked - id else checked + id
                                onToggle(id, !isChecked)
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = isChecked, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text(entry.collection.displayName(strings), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                TextButton(onClick = onCreate) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.getString(R.string.new_collection))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(strings.getString(R.string.done)) } },
    )
}

/** 多选文件批量加入一个或多个收藏夹；只新增成员关系，不移除原有归属。 */
@Composable
private fun BatchMembershipDialog(
    fileCount: Int,
    collections: List<CollectionWithCount>,
    onConfirm: (Set<Long>) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalResources.current
    var checked by remember { mutableStateOf(setOf<Long>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.getString(R.string.batch_add_collection)) },
        text = {
            Column {
                Text(
                    strings.getString(R.string.batch_membership_hint, fileCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(collections, key = { it.collection.id }) { entry ->
                        val id = entry.collection.id
                        val isChecked = id in checked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { checked = if (isChecked) checked - id else checked + id }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = isChecked, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Text(entry.collection.displayName(strings), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    item {
                        TextButton(onClick = onCreate) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(strings.getString(R.string.new_collection))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(checked) },
                enabled = fileCount > 0 && checked.isNotEmpty(),
            ) { Text(strings.getString(R.string.add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.getString(R.string.cancel)) } },
    )
}

/** 3661000ms -> "1:01:01";61000ms -> "1:01"。 */
internal fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
