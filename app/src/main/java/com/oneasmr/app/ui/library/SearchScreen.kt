package com.oneasmr.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.collectAsLazyPagingItems
import com.oneasmr.app.R
import com.oneasmr.app.appString
import com.oneasmr.app.data.local.KeySpec
import com.oneasmr.app.data.local.WorkDao
import com.oneasmr.app.data.local.WorkListItem
import com.oneasmr.app.data.local.WorkOrder
import com.oneasmr.app.data.local.WorkPagingSourceFactory
import com.oneasmr.app.data.local.WorkSearchScope
import com.oneasmr.app.data.local.settings.SettingsStore
import com.oneasmr.app.data.repository.CoverType
import com.oneasmr.app.navigation.LocalBottomClusterHeight
import com.oneasmr.app.ui.common.CoverImage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SearchPhase {
    data object Idle : SearchPhase
    data object Loading : SearchPhase
    data object Results : SearchPhase
}

data class SearchUiState(
    val phase: SearchPhase = SearchPhase.Idle,
    val query: String = "",
    val scope: WorkSearchScope = WorkSearchScope.ALL,
    val directHit: WorkListItem? = null,
)

private data class SearchRequest(val term: String, val scope: WorkSearchScope)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val workDao: WorkDao,
    private val settingsStore: SettingsStore,
    pagingSourceFactory: WorkPagingSourceFactory,
) : ViewModel() {

    /** Session-stable random seed (plan: 随机排序同一会话内稳定); the DAO clamps it nonzero. */
    private val randomSeed: Long = Random.nextLong()

    private val queryInput = MutableStateFlow("")

    /** Raw text field value (what the user typed, including trailing spaces). */
    val queryText: StateFlow<String> = queryInput.asStateFlow()

    private val searchScope = MutableStateFlow(WorkSearchScope.ALL)

    val sortOrder: StateFlow<WorkOrder> =
        settingsStore.librarySortOrder.stateIn(viewModelScope, SharingStarted.Eagerly, WorkOrder.ID)

    val sortDescending: StateFlow<Boolean> =
        settingsStore.librarySortDescending.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // 仅输入文字需要防抖。清空、切换搜索范围都立即生效。
    private val settledQuery = queryInput
        .map { it.trim() }
        .distinctUntilChanged()
        .debounce { if (it.isEmpty()) 0L else DEBOUNCE_MS }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private val requests = combine(settledQuery, searchScope) { term, scope -> SearchRequest(term, scope) }

    private val resolved = requests.mapLatest { (term, scope) ->
        // 精确编号直查只在全部和编号范围生效。未命中时仍按原范围做包含匹配。
        val intent = if (scope == WorkSearchScope.ALL || scope == WorkSearchScope.CODE) {
            SearchIntentClassifier.classify(term)
        } else {
            null
        }
        val hit = if (intent is SearchIntentClassifier.Intent.DirectCode) probeDirectCode(intent.codes) else null
        SearchUiState(
            phase = if (term.isEmpty()) SearchPhase.Idle else SearchPhase.Results,
            query = term,
            scope = scope,
            directHit = hit,
        )
    }

    // 同一代分页只创建一次。界面用完整的查询条件判断是否仍在加载，
    // PagingData 的内容只由下方 cachedIn 的流消费。
    private val paged = combine(resolved, sortOrder, sortDescending) { state, order, descending ->
        Triple(state, order, descending)
    }.flatMapLatest { (state, order, descending) ->
        if (state.phase == SearchPhase.Idle || state.directHit != null) {
            flowOf(state to PagingData.empty<WorkListItem>())
        } else {
            Pager(
                config = PagingConfig(pageSize = PAGE_SIZE),
                pagingSourceFactory = {
                    pagingSourceFactory.create(
                        order, descending, state.query, randomSeed, filter = null, scope = state.scope,
                    )
                },
            ).flow.map { state to it }
        }
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    val uiState: StateFlow<SearchUiState> = combine(requests, paged) { request, (state, _) ->
        when {
            request.term.isEmpty() -> SearchUiState(scope = request.scope)
            request.term != state.query || request.scope != state.scope ->
                SearchUiState(SearchPhase.Loading, request.term, request.scope)
            else -> state
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    val pagingDataFlow: Flow<PagingData<WorkListItem>> =
        paged.map { it.second }.cachedIn(viewModelScope)

    val recentSearches: StateFlow<List<String>> =
        settingsStore.recentSearches.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            settledQuery.collect { term ->
                if (term.isNotEmpty()) settingsStore.addRecentSearch(term)
            }
        }
    }

    fun onQueryChange(value: String) {
        queryInput.value = value
    }

    fun setSearchScope(scope: WorkSearchScope) {
        searchScope.value = scope
    }

    fun setSort(order: WorkOrder, descending: Boolean) {
        viewModelScope.launch { settingsStore.setLibrarySort(order, descending) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { settingsStore.clearRecentSearches() }
    }

    /** Exact id probe over the candidate codes ("local:" + canonical key). */
    private suspend fun probeDirectCode(codes: List<String>): WorkListItem? {
        for (code in codes) {
            val hit = workDao.getListItemById(KeySpec.workId(KeySpec.LOCAL_SOURCE, code))
            if (hit != null) return hit
        }
        return null
    }

    companion object {
        const val DEBOUNCE_MS = 300L
        const val PAGE_SIZE = 30
    }
}

@Composable
fun SearchScreen(
    onOpenWork: (String) -> Unit = {},
    viewModel: SearchViewModel = hiltViewModel(),
    scrapeViewModel: ScrapeViewModel = hiltViewModel(),
) {
    val strings = LocalResources.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val query by viewModel.queryText.collectAsStateWithLifecycle()
    val recent by viewModel.recentSearches.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val sortDescending by viewModel.sortDescending.collectAsStateWithLifecycle()
    val lazyItems = viewModel.pagingDataFlow.collectAsLazyPagingItems()
    val scrapeState by scrapeViewModel.uiState.collectAsStateWithLifecycle()
    // 同 LibraryScreen:详情页刮削期间本页无收集器,返回时缓存代已过期;
    // 仅在离开期间确有刮削成功时才刷新一代,避免每次返回都整页重建。
    var lastScrapeVersion by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(scrapeState.completedVersion) {
        if (scrapeState.completedVersion > lastScrapeVersion) {
            lazyItems.refresh()
            lastScrapeVersion = scrapeState.completedVersion
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        Text(
            strings.getString(R.string.search),
            style = MaterialTheme.typography.displaySmall,
            maxLines = 1,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchScopeMenu(scope = state.scope, onSelect = viewModel::setSearchScope)
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.weight(1f),
                placeholder = {
                    val hint = when (state.scope) {
                        WorkSearchScope.ALL -> strings.getString(R.string.search_works)
                        WorkSearchScope.VA -> strings.getString(R.string.enter_voice_actor)
                        else -> strings.getString(R.string.search_field_hint, state.scope.label())
                    }
                    Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = strings.getString(R.string.clear_input))
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedBorderColor = Color.Transparent,
                    disabledBorderColor = Color.Transparent,
                ),
            )
            SortMenu(
                order = sortOrder,
                descending = sortDescending,
                onSelect = viewModel::setSort,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        when (state.phase) {
            SearchPhase.Idle -> RecentSearches(
                terms = recent,
                onPick = viewModel::onQueryChange,
                onClear = viewModel::clearRecentSearches,
            )
            SearchPhase.Loading -> CenteredMessage(title = null, message = null, loading = true)
            SearchPhase.Results -> {
                val direct = state.directHit
                if (direct != null) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            strings.getString(R.string.code_match),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                        WorkSearchRow(direct, onClick = { onOpenWork(direct.id) })
                    }
                } else {
                    val itemCount = lazyItems.itemCount
                    when {
                        lazyItems.loadState.refresh is LoadState.Loading -> CenteredMessage(
                            title = null, message = null, loading = true,
                        )
                        itemCount == 0 -> CenteredMessage(
                            title = strings.getString(R.string.no_search_results, state.query),
                            message = if (state.scope == WorkSearchScope.ALL) {
                                strings.getString(R.string.search_other_term)
                            } else {
                                strings.getString(R.string.search_other_scope)
                            },
                        )
                        else -> {
                            Text(
                                strings.getString(R.string.search_results),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                            // 底部导航为覆盖层不占位，用实测簇高度补底部留白，
                            // 保证最后一条结果不被遮住。
                            LazyColumn(
                                Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = LocalBottomClusterHeight.current),
                            ) {
                                items(
                                    count = itemCount,
                                    key = lazyItems.safeItemKey { it.id },
                                ) { index ->
                                    val item = lazyItems[index]
                                    if (item != null) {
                                        WorkSearchRow(item, onClick = { onOpenWork(item.id) })
                                        HorizontalDivider()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun WorkSearchScope.label(): String = when (this) {
    WorkSearchScope.ALL -> appString(R.string.all)
    WorkSearchScope.VA -> appString(R.string.voice_actor)
    WorkSearchScope.TITLE -> appString(R.string.title)
    WorkSearchScope.CODE -> appString(R.string.work_code)
    WorkSearchScope.CIRCLE -> appString(R.string.circle)
    WorkSearchScope.TAG -> appString(R.string.tag)
}

@Composable
private fun SearchScopeMenu(scope: WorkSearchScope, onSelect: (WorkSearchScope) -> Unit) {
    val strings = LocalResources.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { expanded = true },
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.semantics { contentDescription = strings.getString(R.string.search_scope, scope.label()) },
        ) {
            Row(
                modifier = Modifier.heightIn(min = 56.dp).padding(start = 14.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 短标签为输入框留出空间，下拉菜单中始终显示全称。
                Text(
                    when (scope) {
                        WorkSearchScope.CODE -> strings.getString(R.string.work_id)
                        WorkSearchScope.VA -> strings.getString(R.string.voice_actor_short)
                        else -> scope.label()
                    },
                    maxLines = 1,
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            WorkSearchScope.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label()) },
                    trailingIcon = if (option == scope) {
                        { Icon(Icons.Filled.Check, contentDescription = strings.getString(R.string.selected)) }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentSearches(terms: List<String>, onPick: (String) -> Unit, onClear: () -> Unit) {
    val strings = LocalResources.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (terms.isEmpty()) {
            Text(
                strings.getString(R.string.search_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    strings.getString(R.string.recent_searches),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClear) { Text(strings.getString(R.string.clear)) }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                terms.forEach { term ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onPick(term) },
                    ) {
                        Text(
                            term,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CenteredMessage(title: String?, message: String?, loading: Boolean = false) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (loading) {
                CircularProgressIndicator()
            } else {
                if (title != null) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                }
                if (message != null) {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Result row (also used for the direct-code hit): Wave B row anatomy. */
@Composable
private fun WorkSearchRow(item: WorkListItem, onClick: () -> Unit) {
    val coverStore = rememberCoverStore()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(
            coverStore = coverStore,
            rjCode = item.rjCode,
            type = CoverType.THUMB_240,
            rootFolderUri = item.rootFolderUri,
            relativeDir = item.relativeDir,
            ageRating = item.ageRating,
            modifier = Modifier
                .size(width = 56.dp, height = 56.dp)
                .clip(MaterialTheme.shapes.small),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(item.rjCode) }
                    item.circleName?.let { append(" · $it") }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        item.rateAverage2dp?.let {
            Text(
                "★ ${String.format(java.util.Locale.US, "%.2f", it)}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
