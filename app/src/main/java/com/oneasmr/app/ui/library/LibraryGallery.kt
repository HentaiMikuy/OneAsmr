package com.oneasmr.app.ui.library

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable2D
import androidx.compose.foundation.gestures.rememberDraggable2DState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.oneasmr.app.data.local.ProgressState
import com.oneasmr.app.data.local.ScrapeStatus
import com.oneasmr.app.data.local.WorkListItem
import com.oneasmr.app.data.repository.CoverStore
import com.oneasmr.app.navigation.LocalBottomClusterHeight
import com.oneasmr.app.ui.common.progressLabel
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun LibraryGallery(
    items: LazyPagingItems<WorkListItem>,
    coverStore: CoverStore,
    onOpenWork: (String) -> Unit,
    onRemove: (WorkListItem) -> Unit,
    onScrape: (WorkListItem) -> Unit,
    scrapingWorkIds: Set<String>,
    sharedTransitionScope: SharedTransitionScope?,
    animatedContentScope: AnimatedContentScope?,
) {
    var selection by rememberSaveable { mutableIntStateOf(0) }
    val colors = archiveColors()
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(colors.paper).padding(bottom = LocalBottomClusterHeight.current),
        contentAlignment = Alignment.Center,
    ) {
        val count = items.itemCount
        if (count == 0) {
            when (items.loadState.refresh) {
                is LoadState.Loading -> CircularProgressIndicator(Modifier.size(28.dp))
                is LoadState.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("作品加载失败", color = colors.ink)
                    TextButton(onClick = items::retry) { Text("重试") }
                }
                is LoadState.NotLoading -> Text("没有符合条件的作品", color = colors.ink)
            }
            return@BoxWithConstraints
        }
        val index = selection.coerceIn(0, count - 1)
        LaunchedEffect(count) { selection = index }
        val work = items[index]
        val wide = maxWidth >= 620.dp && maxWidth > maxHeight
        val arrayWidth = if (wide) minOf(maxWidth * 0.53f, 540.dp) else minOf(maxWidth, 480.dp)
        val infoWidth = if (wide) minOf(maxWidth - arrayWidth, 400.dp) else arrayWidth
        val array = @Composable {
            ArchiveArray(
                items, index, arrayWidth, colors, coverStore, onSelect = { selection = it },
                onOpenWork = onOpenWork, sharedTransitionScope = sharedTransitionScope,
                animatedContentScope = animatedContentScope,
            )
        }
        val info = @Composable {
            Column(Modifier.width(infoWidth).padding(horizontal = 20.dp)) {
                ArchiveIndex(index, count, colors, onSelect = { selection = it })
                if (work != null) {
                    ArchiveEntry(
                        work, colors, work.id in scrapingWorkIds,
                        onOpen = { onOpenWork(work.id) }, onRemove = { onRemove(work) }, onScrape = { onScrape(work) },
                    )
                }
            }
        }
        if (wide) {
            Row(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                array()
                info()
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                array()
                info()
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ArchiveArray(
    items: LazyPagingItems<WorkListItem>,
    selected: Int,
    width: Dp,
    colors: ArchiveColors,
    coverStore: CoverStore,
    onSelect: (Int) -> Unit,
    onOpenWork: (String) -> Unit,
    sharedTransitionScope: SharedTransitionScope?,
    animatedContentScope: AnimatedContentScope?,
) {
    val last = items.itemCount - 1
    if (last < 0) return
    val unit = width / 360
    val stepPx = with(LocalDensity.current) { (unit * 85).toPx() }
    val horizontalSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    var dragAxis by remember { mutableStateOf<Orientation?>(null) }
    var dragPosition by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val target = if (dragging) dragPosition.coerceIn(0f, last.toFloat()) else selected.toFloat()
    val motion = remember { Animatable(target) }
    LaunchedEffect(target, dragging) {
        // A jump on the index ruler should not page in all the intervening works.
        if (dragging || abs(target - motion.value) > 5f) motion.snapTo(target)
        else motion.animateTo(target, tween(300))
    }
    val position = if (dragging) target else motion.value
    fun alongDragAxis(x: Float, y: Float) = if (dragAxis == Orientation.Horizontal) x * horizontalSign else y
    val drag = rememberDraggable2DState { delta ->
        if (delta == Offset.Zero) return@rememberDraggable2DState
        // Lock to the initial direction so a diagonal swipe turns the shelf only once.
        if (dragAxis == null) {
            dragAxis = if (abs(delta.x) >= abs(delta.y)) Orientation.Horizontal else Orientation.Vertical
        }
        dragPosition = (dragPosition - alongDragAxis(delta.x, delta.y) / stepPx).coerceIn(0f, last.toFloat())
        onSelect(dragPosition.roundToInt())
    }
    // A sleeve opens in place. During a flip the two moving covers share exactly
    // one cover's extra width, keeping their neighbours on the same shelf.
    val visible = minOf(last + 1, 5)
    val focus = position.coerceIn(0f, last.toFloat())
    val windowStart = (focus - (visible - 1) / 2f).coerceIn(0f, (last + 1 - visible).toFloat())
    val gap = 2.5f
    val spine = 28f
    val openWidth = if (visible == 1) 210f else 195f
    val extra = openWidth - spine
    val shelfWidth = openWidth + (visible - 1) * (spine + gap)
    val inset = (360f - shelfWidth) / 2f
    Box(
        Modifier.size(width, unit * 250).clipToBounds().draggable2D(
            state = drag, enabled = last > 0,
            onDragStarted = {
                dragAxis = null
                dragPosition = motion.value.coerceIn(0f, last.toFloat())
                dragging = true
            },
            onDragStopped = { velocity ->
                val fling = (alongDragAxis(velocity.x, velocity.y) / stepPx * 0.075f).coerceIn(-1f, 1f)
                onSelect((dragPosition - fling).roundToInt().coerceIn(0, last))
                dragging = false
            },
        ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val u = size.width / 360f
            val left = (inset - 5f) * u
            val ledge = (shelfWidth + 10f) * u
            val y = 222f * u
            drawRect(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.12f), Color.Transparent), y, y + 9f * u),
                topLeft = Offset(left + 2f * u, y), size = Size(ledge - 4f * u, 9f * u),
            )
            drawRect(colors.edge, Offset(left, y - 3f * u), Size(ledge, 3f * u))
            drawRect(colors.metal, Offset(left, y), Size(ledge, 1.2f * u))
        }
        val first = windowStart.toInt()
        val end = minOf(last, kotlin.math.ceil(windowStart + visible - 1).toInt())
        for (i in first..end) {
            val item = items[i]
            val opening = (1f - abs(i - focus)).coerceIn(0f, 1f)
            val left = inset + (i - windowStart) * (spine + gap) + extra * (i - focus).coerceIn(0f, 1f)
            val widthUnits = spine + extra * opening
            val heightUnits = 178f + (i % 3) * 2f + opening * (22f - (i % 3) * 2f)
            key(item?.id ?: i) {
                ArchiveCase(
                    item = item, number = i + 1, colors = colors, opening = opening,
                    spineWidth = unit * spine, coverWidth = unit * (openWidth - spine * 0.47f),
                    selected = i == selected, coverStore = coverStore,
                    onClick = { if (i == selected && item != null) onOpenWork(item.id) else onSelect(i) },
                    modifier = Modifier
                        .offset(unit * left, unit * (219f - heightUnits - 4f * opening))
                        .size(unit * widthUnits, unit * heightUnits)
                        .alpha(1f - maxOf(windowStart - i, i - (windowStart + visible - 1), 0f))
                        .zIndex(opening),
                    sharedTransitionScope = sharedTransitionScope, animatedContentScope = animatedContentScope,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArchiveIndex(index: Int, count: Int, colors: ArchiveColors, onSelect: (Int) -> Unit) {
    var scrub by remember(index, count) { mutableStateOf<Int?>(null) }
    val shown = scrub ?: index
    HorizontalDivider(color = colors.rule, thickness = 0.7.dp)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            (shown + 1).toString().padStart(2, '0'), color = colors.ink,
            fontSize = 33.sp, lineHeight = 38.sp, fontWeight = FontWeight.Light,
        )
        Text(" / $count", color = colors.muted, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.width(16.dp))
        Slider(
            value = shown.toFloat(),
            valueRange = 0f..(count - 1).coerceAtLeast(1).toFloat(),
            onValueChange = { scrub = it.roundToInt().coerceIn(0, count - 1) },
            onValueChangeFinished = { scrub?.let(onSelect); scrub = null },
            enabled = count > 1,
            modifier = Modifier.weight(1f).semantics { contentDescription = "档案索引" },
            thumb = { Spacer(Modifier.size(3.dp, 16.dp).background(colors.signal)) },
            track = {
                Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                    val ticks = minOf(count, 23)
                    for (tick in 0 until ticks) {
                        val x = size.width * tick / (ticks - 1).coerceAtLeast(1)
                        drawLine(colors.rule, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                    }
                }
            },
        )
        IconButton(onClick = { onSelect(index - 1) }, enabled = index > 0) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "上一张唱片", tint = colors.ink.copy(alpha = if (index > 0) 1f else 0.25f))
        }
        IconButton(onClick = { onSelect(index + 1) }, enabled = index + 1 < count) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "下一张唱片", tint = colors.ink.copy(alpha = if (index + 1 < count) 1f else 0.25f))
        }
    }
}

@Composable
private fun ArchiveEntry(
    item: WorkListItem, colors: ArchiveColors, scraping: Boolean,
    onOpen: () -> Unit, onRemove: () -> Unit, onScrape: () -> Unit,
) {
    val meta = buildList {
        if (item.title != item.rjCode) add(item.rjCode)
        item.circleName?.takeIf { it.isNotBlank() }?.let { add(it) }
        item.rateAverage2dp?.let { add(String.format(Locale.US, "★ %.2f", it)) }
        item.progress?.takeUnless { it == ProgressState.none }?.let { add(progressLabel(it)) }
        when {
            item.missing -> add("已失效")
            item.scrapeStatus == ScrapeStatus.FAILED -> add("刮削失败")
            item.scrapeStatus == ScrapeStatus.NOT_SCRAPED -> add("未刮削")
        }
    }
    Text(item.title, color = colors.ink, style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (meta.isNotEmpty()) {
        Text(meta.joinToString("  /  "), color = colors.muted, style = MaterialTheme.typography.bodySmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("左右滑动翻找", color = colors.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        TextButton(onClick = onOpen) {
            Text("打开作品", color = colors.ink)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(16.dp), tint = colors.ink)
        }
        if (item.missing) TextButton(onClick = onRemove) { Text("移除") }
        else LibraryScrapeButton(item.scrapeStatus, scraping, onClick = onScrape)
    }
}
