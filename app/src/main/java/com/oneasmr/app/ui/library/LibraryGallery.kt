package com.oneasmr.app.ui.library

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.oneasmr.app.R
import com.oneasmr.app.data.local.KeySpec
import com.oneasmr.app.data.local.ProgressState
import com.oneasmr.app.data.local.ScrapeStatus
import com.oneasmr.app.data.local.WorkListItem
import com.oneasmr.app.data.repository.CoverStore
import com.oneasmr.app.navigation.LocalBottomClusterHeight
import com.oneasmr.app.player.SessionConnection
import com.oneasmr.app.ui.common.progressLabel
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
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
    locateWork: suspend (workId: String) -> Int?,
    sharedTransitionScope: SharedTransitionScope?,
    animatedContentScope: AnimatedContentScope?,
) {
    val strings = LocalResources.current
    var selection by rememberSaveable { mutableIntStateOf(0) }
    // Turn to the work in the player whenever it changes. Remembering the one already shown
    // keeps a return from its detail page, or browsing elsewhere on the shelf, from snapping back.
    val playingWorkId = rememberPlayingWorkId()
    var locatedWorkId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(playingWorkId) {
        val workId = playingWorkId?.takeIf { it != locatedWorkId } ?: return@LaunchedEffect
        locateWork(workId)?.let {
            selection = it
            locatedWorkId = workId
        }
    }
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
                    Text(strings.getString(R.string.library_load_error), color = colors.ink)
                    TextButton(onClick = items::retry) { Text(strings.getString(R.string.retry)) }
                }
                is LoadState.NotLoading -> Text(strings.getString(R.string.no_filtered_works), color = colors.ink)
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

// Tracks shelf speed in works per second while dragging; a finger held still settles it to zero.
private class DragSpeed {
    var value by mutableFloatStateOf(0f)
        private set
    private var lastNanos = 0L
    private var settle: Job? = null

    fun track(scope: CoroutineScope, moved: Float) {
        val now = System.nanoTime()
        val seconds = ((now - lastNanos) / 1e9f).coerceIn(0.004f, 0.1f)
        lastNanos = now
        value += (moved / seconds - value) * 0.4f
        settle?.cancel()
        settle = scope.launch { delay(90); value = 0f }
    }

    fun reset() {
        settle?.cancel()
        value = 0f
        lastNanos = System.nanoTime()
    }
}

private class ShelfSlot(val index: Int, val book: ArchiveBook, val turn: Float, val center: Float, val span: Float)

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
    val scope = rememberCoroutineScope()
    val dragSpeed = remember { DragSpeed() }
    fun alongDragAxis(x: Float, y: Float) = if (dragAxis == Orientation.Horizontal) x * horizontalSign else y
    val drag = rememberDraggable2DState { delta ->
        if (delta == Offset.Zero) return@rememberDraggable2DState
        // Lock to the initial direction so a diagonal swipe turns the shelf only once.
        if (dragAxis == null) {
            dragAxis = if (abs(delta.x) >= abs(delta.y)) Orientation.Horizontal else Orientation.Vertical
        }
        val previous = dragPosition
        dragPosition = (dragPosition - alongDragAxis(delta.x, delta.y) / stepPx).coerceIn(0f, last.toFloat())
        dragSpeed.track(scope, dragPosition - previous)
        onSelect(dragPosition.roundToInt())
    }
    // The turned book leans a little further into a fast swipe and eases back as it settles.
    val speed = if (dragging) dragSpeed.value else motion.velocity
    val tilt by animateFloatAsState(
        (speed * 1.5f).coerceIn(-14f, 14f), spring(stiffness = Spring.StiffnessMediumLow), label = "tilt",
    )
    var fingerX by remember { mutableFloatStateOf(0.5f) }
    val idleGloss = if (ArchiveGlossSupported) {
        rememberInfiniteTransition(label = "gloss").animateFloat(
            0.18f, 0.82f, infiniteRepeatable(tween(4700, easing = EaseInOutSine), RepeatMode.Reverse), label = "gloss",
        )
    } else null
    // Read while drawing so the drifting highlight never recomposes the shelf.
    val gloss: (() -> Float)? = idleGloss?.let { idle -> { if (dragging) fingerX else idle.value } }

    // Lay out by the continuous position so the focus sits on the stage midline. Only the
    // neighbourhood is measured; books far from the focus are plain spines of known width.
    val focus = position.coerceIn(0f, last.toFloat())
    val low = floor(focus).toInt()
    val high = minOf(last, low + 1)
    val from = maxOf(0, low - 10)
    val shelf = ArrayList<ShelfSlot>()
    var run = 0f
    for (i in from..minOf(last, high + 10)) {
        val book = archiveBook(items.peek(i))
        val turn = (1f - abs(i - focus)).coerceIn(0f, 1f)
        val span = book.span(ARCHIVE_TURN * turn) + 8f * turn
        if (i > from) run += 3f + 9f * maxOf(turn, shelf.last().turn)
        shelf += ShelfSlot(i, book, turn, run + span / 2f, span)
        run += span
    }
    val anchor = shelf[low - from].center + (shelf[high - from].center - shelf[low - from].center) * (focus - low)
    val shift = 180f - anchor
    val shadow = shelf.maxOf { it.turn } * 0.9f
    val shown = items.peek(focus.roundToInt())
    val glow by animateColorAsState(
        shown?.let { ArchiveTones.observe(it.rjCode) }.ambient(colors.night, shown?.missing == true),
        tween(500), label = "glow",
    )
    Box(
        Modifier.size(width, unit * 300).clipToBounds()
            .then(
                if (gloss == null) Modifier else Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: continue
                            fingerX = (change.position.x / size.width).coerceIn(0f, 1f)
                        }
                    }
                },
            )
            .draggable2D(
                state = drag, enabled = last > 0,
                onDragStarted = {
                    dragAxis = null
                    dragPosition = motion.value.coerceIn(0f, last.toFloat())
                    dragSpeed.reset()
                    dragging = true
                },
                onDragStopped = { velocity ->
                    val fling = (alongDragAxis(velocity.x, velocity.y) / stepPx * 0.075f).coerceIn(-1f, 1f)
                    onSelect((dragPosition - fling).roundToInt().coerceIn(0, last))
                    dragging = false
                    dragSpeed.reset()
                },
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val u = size.width / 360f
            val glowCenter = Offset(size.width / 2f, size.height * 0.46f)
            val glowRadius = size.width * 0.6f
            scale(1f, size.height * 0.52f / glowRadius, glowCenter) {
                drawCircle(
                    Brush.radialGradient(0f to glow, 0.72f to glow.copy(alpha = 0f), center = glowCenter, radius = glowRadius),
                    glowRadius, glowCenter,
                )
            }
            // The deck receding behind the books.
            val deckTop = 196f * u
            val deckSize = Size(size.width, 36f * u)
            drawRect(Brush.verticalGradient(listOf(colors.deckBack, colors.deckFront), deckTop, deckTop + deckSize.height),
                Offset(0f, deckTop), deckSize)
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.10f), Color.Transparent), deckTop, deckTop + deckSize.height),
                Offset(0f, deckTop), deckSize)
            val shadowCenter = Offset(size.width / 2f, 231f * u)
            scale(1f, 22f / 200f, shadowCenter) {
                drawCircle(
                    Brush.radialGradient(
                        0f to Color.Black.copy(alpha = 0.32f * shadow), 0.55f to Color.Black.copy(alpha = 0.2f * shadow),
                        1f to Color.Transparent, center = shadowCenter, radius = 100f * u,
                    ),
                    100f * u, shadowCenter,
                )
            }
        }
        for (slot in shelf) {
            val left = slot.center + shift - slot.span / 2f
            if (left + slot.span < -24f || left > 384f) continue
            val i = slot.index
            val item = items[i]
            key(item?.id ?: i) {
                ArchiveCase(
                    item = item, number = i + 1, colors = colors, book = slot.book, unit = unit,
                    turn = slot.turn, tilt = tilt, selected = i == selected, coverStore = coverStore, gloss = gloss,
                    onClick = { if (i == selected && item != null) onOpenWork(item.id) else onSelect(i) },
                    modifier = Modifier
                        .offset(unit * (left + 4f * slot.turn), unit * (232f - slot.book.height))
                        .size(unit * slot.book.span(ARCHIVE_TURN * slot.turn), unit * slot.book.height)
                        .zIndex((100f - abs(i - focus) * 10f).coerceAtLeast(1f)),
                    sharedTransitionScope = sharedTransitionScope, animatedContentScope = animatedContentScope,
                )
            }
        }
        // The ledge lip and the edge fades sit in front of the books.
        Canvas(Modifier.fillMaxSize().zIndex(1000f)) {
            val u = size.width / 360f
            val ledgeTop = 232f * u
            val ledgeBottom = ledgeTop + 12f * u
            drawRect(Brush.verticalGradient(listOf(colors.ledgeTop, colors.ledgeBottom), ledgeTop, ledgeBottom),
                Offset(0f, ledgeTop), Size(size.width, ledgeBottom - ledgeTop))
            drawRect(Color.White.copy(alpha = 0.35f), Offset(0f, ledgeTop), Size(size.width, u))
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent), ledgeBottom, ledgeBottom + 8f * u),
                Offset(0f, ledgeBottom), Size(size.width, 8f * u))
            val fade = 34f * u
            drawRect(Brush.horizontalGradient(listOf(colors.paper, colors.paper.copy(alpha = 0f)), 0f, fade),
                size = Size(fade, size.height))
            drawRect(Brush.horizontalGradient(listOf(colors.paper.copy(alpha = 0f), colors.paper), size.width - fade, size.width),
                Offset(size.width - fade, 0f), Size(fade, size.height))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArchiveIndex(index: Int, count: Int, colors: ArchiveColors, onSelect: (Int) -> Unit) {
    val strings = LocalResources.current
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
            modifier = Modifier.weight(1f).semantics { contentDescription = strings.getString(R.string.archive_index) },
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
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, strings.getString(R.string.previous_record), tint = colors.ink.copy(alpha = if (index > 0) 1f else 0.25f))
        }
        IconButton(onClick = { onSelect(index + 1) }, enabled = index + 1 < count) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, strings.getString(R.string.next_record), tint = colors.ink.copy(alpha = if (index + 1 < count) 1f else 0.25f))
        }
    }
}

@Composable
private fun ArchiveEntry(
    item: WorkListItem, colors: ArchiveColors, scraping: Boolean,
    onOpen: () -> Unit, onRemove: () -> Unit, onScrape: () -> Unit,
) {
    val strings = LocalResources.current
    val meta = buildList {
        if (item.title != item.rjCode) add(item.rjCode)
        item.circleName?.takeIf { it.isNotBlank() }?.let { add(it) }
        item.rateAverage2dp?.let { add(String.format(Locale.US, "★ %.2f", it)) }
        item.progress?.takeUnless { it == ProgressState.none }?.let { add(progressLabel(it)) }
        when {
            item.missing -> add(strings.getString(R.string.missing))
            item.scrapeStatus == ScrapeStatus.FAILED -> add(strings.getString(R.string.scrape_failed))
            item.scrapeStatus == ScrapeStatus.NOT_SCRAPED -> add(strings.getString(R.string.not_scraped))
        }
    }
    Text(item.title, color = colors.ink, style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (meta.isNotEmpty()) {
        Text(meta.joinToString("  /  "), color = colors.muted, style = MaterialTheme.typography.bodySmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(strings.getString(R.string.swipe_records), color = colors.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        TextButton(onClick = onOpen) {
            Text(strings.getString(R.string.open_work), color = colors.ink)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(16.dp), tint = colors.ink)
        }
        if (item.missing) TextButton(onClick = onRemove) { Text(strings.getString(R.string.remove)) }
        else LibraryScrapeButton(item.scrapeStatus, scraping, onClick = onScrape)
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ArchivePlaybackEntryPoint {
    fun sessionConnection(): SessionConnection
}

/** The library work loaded in the player, or null; play/pause and progress ticks do not recompose. */
@Composable
private fun rememberPlayingWorkId(): String? {
    val context = LocalContext.current
    val playing = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, ArchivePlaybackEntryPoint::class.java)
            .sessionConnection().snapshot
            .map { snapshot ->
                // Single files and remote works are not on the shelf.
                snapshot.workId?.takeIf { KeySpec.parseWorkId(it)?.sourceScope == KeySpec.LOCAL_SOURCE }
            }
            .distinctUntilChanged()
    }
    return playing.collectAsStateWithLifecycle(null).value
}
