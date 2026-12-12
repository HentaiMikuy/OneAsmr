package com.oneasmr.app.ui.singles

import android.content.res.Resources
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oneasmr.app.R
import com.oneasmr.app.data.local.Collection
import com.oneasmr.app.data.local.CollectionDao
import com.oneasmr.app.data.local.KeySpec
import com.oneasmr.app.data.local.PlaybackStateDao
import com.oneasmr.app.data.local.SingleFile
import com.oneasmr.app.data.local.settings.LibraryViewMode
import com.oneasmr.app.data.local.settings.SettingsStore
import com.oneasmr.app.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CollectionUiState(
    val collection: Collection? = null,
    val files: List<SingleFileRow> = emptyList(),
)

/** 收藏夹详情:夹信息 + 按夹内序排列的成员文件。 */
@HiltViewModel
class CollectionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val collectionDao: CollectionDao,
    playbackStateDao: PlaybackStateDao,
    private val settingsStore: SettingsStore,
) : ViewModel() {

    private val collectionId: Long =
        checkNotNull(savedStateHandle.get<String>(Routes.COLLECTION_ARG)).toLong()

    val viewMode: StateFlow<LibraryViewMode> = settingsStore.singlesViewMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryViewMode.LIST)

    fun setViewMode(mode: LibraryViewMode) {
        viewModelScope.launch { settingsStore.setSinglesViewMode(mode) }
    }

    // Room 的 Flow 按「表」失效:playback_state 上任何一行写入(哪怕 trackKey
    // 属于作品 "local:" 前缀)都会让上面的前缀查询重跑,结果却逐元素相等。
    // 内层 distinctUntilChanged 丢掉这种无变化的续播重发,combine 便不会因
    // 无关进度写入而重跑 map —— 作品后台每 5s 写进度时本页纹丝不动;
    // 本页文件的进度行真正变化时(结构相等不成立)仍照常刷新。
    val uiState: StateFlow<CollectionUiState> = combine(
        collectionDao.getByIdFlow(collectionId),
        collectionDao.filesInCollectionFlow(collectionId),
        collectionDao.allItemsFlow(),
        playbackStateDao.getAllForWorkFlow("${KeySpec.SINGLE_SOURCE}:").distinctUntilChanged(),
    ) { collection, files, items, playback ->
        val favoriteIds = items
            .filter { it.collectionId == Collection.FAVORITES_ID }
            .map { it.fileId }
            .toSet()
        val progressByKey = playback.associateBy { it.trackKey }
        CollectionUiState(
            collection = collection,
            files = files.map { file ->
                val state = progressByKey[KeySpec.singleFileTrackKey(file.id)]
                SingleFileRow(
                    file = file,
                    isFavorite = file.id in favoriteIds,
                    progressFraction = state
                        ?.takeIf { it.durationMs > 0 }
                        ?.let { (it.positionMs.toFloat() / it.durationMs).coerceIn(0f, 1f) },
                )
            },
        )
    }
        // 外层兜底:其余三路流(夹/夹内文件/夹项)任一路重发相同值时同样跳过。
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CollectionUiState())

    fun removeFromCollection(file: SingleFile) {
        viewModelScope.launch { collectionDao.removeItem(collectionId, file.id) }
    }

    /** 夹内行的爱心与首页同语义:切换系统「收藏」夹成员资格。 */
    fun toggleFavorite(row: SingleFileRow) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            collectionDao.ensureFavorites(now)
            if (row.isFavorite) {
                collectionDao.removeItem(Collection.FAVORITES_ID, row.file.id)
            } else {
                collectionDao.addItem(
                    com.oneasmr.app.data.local.CollectionItem(
                        collectionId = Collection.FAVORITES_ID,
                        fileId = row.file.id,
                        sortIndex = collectionDao.maxItemSortIndex(Collection.FAVORITES_ID) + 1,
                        addedAt = now,
                    ),
                )
            }
        }
    }

    fun rename(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { collectionDao.rename(collectionId, trimmed) }
    }

    /** 删除自定义夹(DAO 的 isSystem=0 守卫兜底系统夹)。调用方负责返航。 */
    fun delete() {
        viewModelScope.launch { collectionDao.delete(collectionId) }
    }
}

/**
 * 收藏夹详情页:成员卡片/列表按夹内序；操作为「从本夹移除」(移出夹不
 * 影响库与其它夹 —— 播放列表语义)。自定义夹可改名/删除,系统「收藏」
 * 夹两者皆不可。
 */
@Composable
fun CollectionScreen(
    onOpenFile: (fileId: Long) -> Unit,
    onBack: () -> Unit,
    viewModel: CollectionViewModel = hiltViewModel(),
) {
    val strings = LocalResources.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    val collection = state.collection

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.getString(R.string.back))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    collection?.displayName(strings).orEmpty(),
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    strings.getString(R.string.file_count, state.files.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SinglesViewModeToggle(mode = viewMode, onSelect = viewModel::setViewMode)
            if (collection != null && !collection.isSystem) {
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = strings.getString(R.string.collection_actions))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(strings.getString(R.string.rename)) },
                            onClick = {
                                menu = false
                                renameDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(strings.getString(R.string.delete_collection)) },
                            onClick = {
                                menu = false
                                deleteDialog = true
                            },
                        )
                    }
                }
            }
        }

        if (state.files.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(48.dp))
                Text(strings.getString(R.string.collection_empty), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    strings.getString(R.string.collection_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            SingleFileBrowser(
                files = state.files,
                viewMode = viewMode,
                onOpenFile = onOpenFile,
                onToggleFavorite = viewModel::toggleFavorite,
                overflowActions = { row ->
                    listOf(RowAction(strings.getString(R.string.remove_from_collection)) { viewModel.removeFromCollection(row.file) })
                },
            )
        }
    }

    if (renameDialog && collection != null) {
        var name by remember { mutableStateOf(collection.name) }
        AlertDialog(
            onDismissRequest = { renameDialog = false },
            title = { Text(strings.getString(R.string.rename_collection)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(strings.getString(R.string.name)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.rename(name)
                        renameDialog = false
                    },
                    enabled = name.isNotBlank(),
                ) { Text(strings.getString(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { renameDialog = false }) { Text(strings.getString(R.string.cancel)) } },
        )
    }
    if (deleteDialog && collection != null) {
        AlertDialog(
            onDismissRequest = { deleteDialog = false },
            title = { Text(strings.getString(R.string.delete_collection_title)) },
            text = { Text(strings.getString(R.string.delete_collection_message, collection.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteDialog = false
                        viewModel.delete()
                        onBack()
                    },
                ) { Text(strings.getString(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleteDialog = false }) { Text(strings.getString(R.string.cancel)) } },
        )
    }
}

/** Only the built-in favorites collection has a translated name. */
internal fun Collection.displayName(resources: Resources): String =
    if (isSystem) resources.getString(R.string.favorites) else name
