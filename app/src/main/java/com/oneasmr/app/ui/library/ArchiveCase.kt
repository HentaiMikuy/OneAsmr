package com.oneasmr.app.ui.library

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneasmr.app.data.local.WorkListItem
import com.oneasmr.app.data.repository.CoverStore
import com.oneasmr.app.data.repository.CoverType
import com.oneasmr.app.ui.common.sharedWorkCover

@Immutable
internal data class ArchiveColors(
    val paper: Color,
    val ink: Color,
    val muted: Color,
    val rule: Color,
    val glass: Color,
    val edge: Color,
    val metal: Color,
    val signal: Color,
)

private val DayArchive = ArchiveColors(
    Color(0xFFEAE7E2), Color(0xFF171914), Color(0xFF565952), Color(0xFFAAA9A0),
    Color(0xFFE0E0D9), Color(0xFFFAF9F1), Color(0xFF8D9390), Color(0xFFE0AE69),
)
private val NightArchive = ArchiveColors(
    Color(0xFF1B2326), Color(0xFFE6E9E3), Color(0xFFB5BEBA), Color(0xFF5D696A),
    Color(0xFF556164), Color(0xFF8B9898), Color(0xFF303C40), Color(0xFFDCAD72),
)

@Composable
internal fun archiveColors() = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) DayArchive else NightArchive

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
        ?: "暂无作品名"
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ArchiveCase(
    item: WorkListItem?,
    number: Int,
    colors: ArchiveColors,
    opening: Float,
    spineWidth: Dp,
    coverWidth: Dp,
    selected: Boolean,
    coverStore: CoverStore,
    onClick: () -> Unit,
    modifier: Modifier,
    sharedTransitionScope: SharedTransitionScope?,
    animatedContentScope: AnimatedContentScope?,
) {
    val spineTitle = remember(item) { item?.spineTitle().orEmpty() }
    val stock = when (number % 4) {
        0 -> colors.ink
        1 -> colors.edge
        2 -> lerp(colors.glass, colors.metal, 0.20f)
        else -> lerp(colors.edge, colors.signal, 0.24f)
    }
    val lettering = if (stock.luminance() > 0.4f) Color(0xFF2C322F) else Color(0xFFF2F1E8)
    val shape = RoundedCornerShape(1.5.dp)
    Row(
        modifier.graphicsLayer {
            transformOrigin = TransformOrigin(0.5f, 1f)
            rotationZ = -1.8f * opening
        }.shadow(1.dp + 3.dp * opening, shape).clip(shape)
            .background(colors.edge)
            .clickable(enabled = item != null, onClickLabel = if (selected) "打开作品详情" else "抽取档案", onClick = onClick)
            .semantics { if (item != null) contentDescription = spineTitle },
    ) {
        Column(
            Modifier.width(spineWidth * (1f - 0.53f * opening)).fillMaxHeight()
                .background(stock).drawWithCache {
                    val fold = Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 0.12f), 0.08f to Color.White.copy(alpha = 0.13f),
                        0.23f to Color.Transparent, 0.88f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.17f),
                    )
                    onDrawWithContent { drawContent(); drawRect(fold) }
                }.padding(vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.size(9.dp, 2.dp).background(if (selected) colors.signal else lettering.copy(alpha = 0.58f)))
            SpineTitle(
                text = spineTitle, color = lettering,
                modifier = Modifier.weight(1f).padding(vertical = 7.dp),
            )
            Text(number.toString().padStart(2, '0'), color = lettering, fontFamily = FontFamily.Monospace,
                fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1, softWrap = false)
        }
        if (opening > 0f && item != null) {
            val print = remember(item.rjCode) { ArchiveCoverPrint(item.rjCode) }
            Box(Modifier.weight(1f).fillMaxHeight().clipToBounds(), contentAlignment = Alignment.CenterStart) {
                // Reveal the jacket at its final size so the artwork never squeezes into a spine.
                Column(
                    Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                        .width(coverWidth).fillMaxHeight().padding(start = 4.dp, end = 4.dp, top = 4.dp),
                ) {
                    val shared = if (selected) {
                        Modifier.sharedWorkCover(sharedTransitionScope, animatedContentScope, item.id)
                    } else Modifier
                    LibraryCoverImage(
                        item = item, coverStore = coverStore, type = CoverType.MAIN,
                        modifier = Modifier.weight(1f).width(coverWidth).then(shared),
                        archivePrint = print,
                    )
                    Row(Modifier.height(22.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.size(6.dp).background(colors.signal))
                        Spacer(Modifier.width(6.dp))
                        Text(item.rjCode, color = colors.ink, fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Measure the title along the spine while keeping the whole upright sleeve tappable. */
@Composable
private fun SpineTitle(text: String, color: Color, modifier: Modifier) {
    Layout(
        modifier = modifier,
        content = {
            Text(text, color = color, fontSize = 12.sp, lineHeight = 15.sp,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
    ) { children, constraints ->
        val title = children.single().measure(Constraints(maxWidth = constraints.maxHeight))
        layout(constraints.maxWidth, constraints.maxHeight) {
            title.placeWithLayer(
                (constraints.maxWidth - title.width) / 2, (title.width - title.height) / 2,
            ) { rotationZ = 90f }
        }
    }
}
