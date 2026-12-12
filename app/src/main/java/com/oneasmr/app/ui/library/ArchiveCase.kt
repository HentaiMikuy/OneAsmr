package com.oneasmr.app.ui.library

import android.os.Build
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.oneasmr.app.R
import com.oneasmr.app.appString
import com.oneasmr.app.data.local.WorkListItem
import com.oneasmr.app.data.repository.CoverStore
import com.oneasmr.app.data.repository.CoverType
import com.oneasmr.app.ui.common.sharedWorkCover
import java.text.BreakIterator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
internal data class ArchiveColors(
    val paper: Color,
    val ink: Color,
    val muted: Color,
    val rule: Color,
    val signal: Color,
    val night: Boolean,
    val deckBack: Color,
    val deckFront: Color,
    val ledgeTop: Color,
    val ledgeBottom: Color,
)

private val DayArchive = ArchiveColors(
    paper = Color(0xFFEAE7E2), ink = Color(0xFF171914), muted = Color(0xFF565952), rule = Color(0xFFAAA9A0),
    signal = Color(0xFFE0AE69), night = false,
    deckBack = Color(0xFFE2DDD4), deckFront = Color(0xFFD6D0C5),
    ledgeTop = Color(0xFFDCD6CB), ledgeBottom = Color(0xFFC9C2B5),
)
private val NightArchive = ArchiveColors(
    paper = Color(0xFF1B2326), ink = Color(0xFFE6E9E3), muted = Color(0xFFB5BEBA), rule = Color(0xFF5D696A),
    signal = Color(0xFFDCAD72), night = true,
    deckBack = Color(0xFF263034), deckFront = Color(0xFF20292C),
    ledgeTop = Color(0xFF2B3639), ledgeBottom = Color(0xFF212A2D),
)

@Composable
internal fun archiveColors() = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) DayArchive else NightArchive

/** How far a fully selected book turns its cover towards the reader, in degrees. */
internal const val ARCHIVE_TURN = 50f

/** A book's proportions in shelf units (a 360-wide shelf); stable per work, slightly varied across works. */
@Immutable
internal data class ArchiveBook(val spine: Float, val cover: Float) {
    val height: Float get() = cover * 0.75f

    fun spineSpan(angle: Float) = spine * cos(Math.toRadians(angle.toDouble())).toFloat()

    fun span(angle: Float) = spineSpan(angle) + cover * sin(Math.toRadians(angle.toDouble())).toFloat()
}

internal fun archiveBook(item: WorkListItem?): ArchiveBook {
    item ?: return ArchiveBook(23.75f, 207.5f)
    val hash = abs(item.rjCode.hashCode().toLong())
    return ArchiveBook(spine = 21f + (hash % 4) * 2.5f, cover = 200f + ((hash shr 3) % 4) * 5f)
}

private fun WorkListItem.spineTitle(): String {
    val code = Regex.escape(rjCode)
    val tag = """(?:\[\s*$code\s*]|【\s*$code\s*】|\(\s*$code\s*\)|（\s*$code\s*）|$code(?![0-9]))"""
    val separator = """[\s_\-–—:：·]*"""
    val catalogAffix = Regex("""^$tag$separator|$separator$tag$""", RegexOption.IGNORE_CASE)
    // Unify scraped names and scan-time directory names such as "[RJ123456] 雨夜".
    val folderName = relativeDir.trimEnd('/').substringAfterLast('/')
    return sequenceOf(title, folderName)
        .map { it.trim().replace(catalogAffix, "").trim() }
        .firstOrNull { it.isNotEmpty() }
        ?: appString(R.string.untitled)
}

/**
 * A book with a spine and a cover hinged on one vertical edge. [turn] (0..1) swings the cover
 * towards the reader; the caller sizes [modifier] to the book's projected footprint.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ArchiveCase(
    item: WorkListItem?,
    number: Int,
    colors: ArchiveColors,
    book: ArchiveBook,
    unit: Dp,
    turn: Float,
    tilt: Float,
    selected: Boolean,
    coverStore: CoverStore,
    gloss: (() -> Float)?,
    onClick: () -> Unit,
    modifier: Modifier,
    sharedTransitionScope: SharedTransitionScope?,
    animatedContentScope: AnimatedContentScope?,
) {
    val strings = LocalResources.current
    val spineTitle = remember(item) { item?.spineTitle().orEmpty() }
    val tone = rememberArchiveTone(item, coverStore)
    val cloth by animateColorAsState(tone.cloth(colors.night, item?.missing == true), tween(500), label = "cloth")
    val lettering = clothLettering(cloth)
    val layoutAngle = ARCHIVE_TURN * turn
    val angle = layoutAngle + tilt * turn
    val lift = 1f + 0.06f * turn
    Layout(
        content = {
            // Both faces pivot on the shared hinge with one camera distance, so their perspectives meet.
            SpineFace(
                title = spineTitle, number = number, cloth = cloth, lettering = lettering,
                mark = if (selected) colors.signal else lettering.copy(alpha = 0.55f), unit = unit,
                modifier = Modifier.graphicsLayer {
                    transformOrigin = TransformOrigin(1f, 0.5f)
                    rotationY = -angle
                    cameraDistance = 12f * density * unit.value
                },
            )
            // Edge-on at rest: skip the cover entirely until it starts to turn.
            if (turn > 0.001f && item != null) {
                // Share the upright slot rather than the turned face, so the transition does not
                // snap the cover flat before it moves.
                val shared = if (selected) {
                    Modifier.sharedWorkCover(sharedTransitionScope, animatedContentScope, item.id)
                } else Modifier
                Box(shared) {
                    CoverFace(
                        item = item, coverStore = coverStore, width = unit * book.cover, unit = unit, gloss = gloss,
                        modifier = Modifier.graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            rotationY = 90f - angle
                            cameraDistance = 12f * density * unit.value
                        },
                    )
                }
            }
        },
        modifier = modifier
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 1f)
                scaleX = lift
                scaleY = lift
                translationY = -6f * turn * unit.toPx()
            }
            .clickable(enabled = item != null, onClickLabel = if (selected) strings.getString(R.string.open_details) else strings.getString(R.string.pull_record), onClick = onClick)
            .semantics { if (item != null) contentDescription = spineTitle },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val spineWidth = (unit * book.spine).roundToPx()
        val hinge = (spineWidth * cos(Math.toRadians(layoutAngle.toDouble()))).roundToInt()
        val spine = measurables[0].measure(Constraints.fixed(spineWidth, height))
        val cover = measurables.getOrNull(1)?.measure(Constraints.fixed((width - hinge).coerceAtLeast(1), height))
        layout(width, height) {
            spine.place(hinge - spineWidth, 0)
            cover?.place(hinge, 0)
        }
    }
}

@Composable
private fun SpineFace(
    title: String,
    number: Int,
    cloth: Color,
    lettering: Color,
    mark: Color,
    unit: Dp,
    modifier: Modifier,
) {
    Column(
        modifier.fillMaxSize().clipToBounds().background(cloth).drawWithCache {
            val fold = Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = 0.12f), 0.08f to Color.White.copy(alpha = 0.13f),
                0.23f to Color.Transparent, 0.88f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.17f),
            )
            onDrawWithContent { drawContent(); drawRect(fold) }
        }.padding(vertical = unit * 9),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.size(unit * 9, unit * 2).background(mark))
        SpineTitle(
            text = title, color = lettering,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(top = unit * 8, bottom = unit * 6),
        )
        Text(number.toString().padStart(2, '0'), color = lettering.copy(alpha = 0.85f), fontFamily = FontFamily.Monospace,
            fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1, softWrap = false)
    }
}

// Soft-light needs API 29; drawn plainly it would be a white smear.
internal val ArchiveGlossSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

@Composable
private fun CoverFace(
    item: WorkListItem,
    coverStore: CoverStore,
    width: Dp,
    unit: Dp,
    gloss: (() -> Float)?,
    modifier: Modifier,
) {
    val print = remember(item.rjCode) { ArchiveCoverPrint(item.rjCode) }
    Box(
        // The face keeps its full width while its slot only spans the turned projection.
        Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(width).fillMaxHeight()
            .then(modifier)
            .drawWithCache {
                val groove = 7f * unit.toPx()
                val gutter = Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.35f), 0.55f to Color.White.copy(alpha = 0.12f),
                    1f to Color.Black.copy(alpha = 0.08f), startX = 0f, endX = groove,
                )
                // CSS-style 115° sheen spanning the whole face.
                val direction = Math.toRadians(115.0).let { Offset(sin(it).toFloat(), -cos(it).toFloat()) }
                val reach = (abs(size.width * direction.x) + abs(size.height * direction.y)) / 2f
                val middle = Offset(size.width / 2f, size.height / 2f)
                val sheen = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.18f), 0.4f to Color.White.copy(alpha = 0f),
                    start = middle - direction * reach, end = middle + direction * reach,
                )
                onDrawWithContent {
                    drawContent()
                    if (gloss != null && ArchiveGlossSupported) {
                        val x = gloss().coerceIn(0f, 1f)
                        val radius = hypot(maxOf(x, 1f - x) * size.width, 0.82f * size.height)
                        drawRect(
                            Brush.radialGradient(
                                0f to Color.White.copy(alpha = 0.75f), 0.46f to Color.White.copy(alpha = 0f),
                                center = Offset(size.width * x, size.height * 0.18f), radius = radius,
                            ),
                            blendMode = BlendMode.Softlight,
                        )
                        drawRect(sheen, blendMode = BlendMode.Softlight)
                    }
                    drawRect(gutter, size = Size(groove, size.height))
                }
            },
    ) {
        LibraryCoverImage(
            item = item, coverStore = coverStore, type = CoverType.MAIN, modifier = Modifier.fillMaxSize(),
            archivePrint = print, contentScale = ContentScale.Crop,
        )
    }
}

private class SpineGlyph(val text: String, val sideways: Boolean)

// Vertical presentation forms keep punctuation where vertical text expects it.
private val VerticalForms = mapOf("、" to "︑", "。" to "︒", "，" to "︐", "…" to "︙", "‥" to "︰")

// Full-width marks that run along the line, so they turn with it.
private val SidewaysMarks = "ー－～〜＿＝（）［］｛｝＜＞「」『』【】〔〕〈〉《》".codePoints().toArray().toSet()

private fun isSideways(cluster: String): Boolean {
    val codePoint = cluster.codePointAt(0)
    return when {
        codePoint in SidewaysMarks -> true
        codePoint == 0x203B -> false // ※
        codePoint in 0x1100..0x11FF -> false // Hangul jamo
        codePoint in 0x2460..0x27BF -> false // enclosed numbers, shapes, ★ ♪ ♡, dingbats
        codePoint in 0x2B00..0x2BFF -> false
        codePoint >= 0x2E80 -> false // CJK, kana, full-width forms, emoji
        else -> true // Latin, digits and other horizontal scripts lie on their side
    }
}

private fun spineGlyphs(text: String): List<SpineGlyph> {
    val glyphs = ArrayList<SpineGlyph>(text.length)
    // Whole grapheme clusters, so emoji sequences and surrogate pairs are never split.
    val clusters = BreakIterator.getCharacterInstance().apply { setText(text) }
    var start = clusters.first()
    var end = clusters.next()
    while (end != BreakIterator.DONE) {
        val cluster = text.substring(start, end)
        val vertical = VerticalForms[cluster]
        glyphs += if (vertical != null) SpineGlyph(vertical, false) else SpineGlyph(cluster, isSideways(cluster))
        start = end
        end = clusters.next()
    }
    return glyphs
}

/** Sets the title down the spine with CJK upright, truncating with a vertical ellipsis. */
@Composable
private fun SpineTitle(text: String, color: Color, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val glyphs = remember(text) { spineGlyphs(text) }
    Spacer(
        modifier.drawWithCache {
            val style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            val em = 11.5.sp.toPx()
            val spacing = 0.5.sp.toPx()
            fun measure(glyph: String) = measurer.measure(
                glyph, style, overflow = TextOverflow.Clip, softWrap = false, maxLines = 1,
                density = this, layoutDirection = layoutDirection,
            )
            fun extent(glyph: SpineGlyph, layout: TextLayoutResult) =
                if (glyph.sideways) layout.size.width.toFloat() else em
            val placed = ArrayList<Pair<SpineGlyph, TextLayoutResult>>()
            var used = 0f
            var truncated = false
            for (glyph in glyphs) {
                val layout = measure(glyph.text)
                val next = used + (if (placed.isEmpty()) 0f else spacing) + extent(glyph, layout)
                if (next > size.height) {
                    truncated = true
                    break
                }
                placed += glyph to layout
                used = next
            }
            if (truncated) {
                while (placed.isNotEmpty() && used + spacing + em > size.height) {
                    val (glyph, layout) = placed.removeAt(placed.lastIndex)
                    used -= extent(glyph, layout) + if (placed.isEmpty()) 0f else spacing
                }
                if (used + (if (placed.isEmpty()) 0f else spacing) + em <= size.height) {
                    placed += SpineGlyph("︙", false) to measure("︙")
                }
            }
            onDrawBehind {
                var y = 0f
                for ((glyph, layout) in placed) {
                    val length = extent(glyph, layout)
                    val center = Offset(size.width / 2f, y + length / 2f)
                    // Centre on the glyph body rather than the line box, whose height varies with font fallback.
                    val topLeft = Offset(center.x - layout.size.width / 2f, center.y - (layout.firstBaseline - 0.36f * em))
                    if (glyph.sideways) rotate(90f, center) { drawText(layout, color, topLeft) }
                    else drawText(layout, color, topLeft)
                    y += length + spacing
                }
            }
        },
    )
}
