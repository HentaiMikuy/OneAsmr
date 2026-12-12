package com.oneasmr.app.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.oneasmr.app.R
import com.oneasmr.app.data.local.ProgressState
import com.oneasmr.app.data.local.ScrapeStatus
import com.oneasmr.app.data.local.WorkListItem
import com.oneasmr.app.data.repository.CoverStore
import com.oneasmr.app.data.repository.CoverType

/**
 * Task 12 list row, restyled to the Wave B row anatomy (Wave F): 56dp cover
 * thumb clipped to [androidx.compose.material3.Shapes.small], titleMedium
 * title + labelSmall mono work code / circle line, trailing primary rating
 * and a tonal progress pill. Shared verbatim by the browse pages (reuse,
 * never duplicate; the library page owns its own Wave B row). [showActions]
 * gates the per-row scrape / remove buttons — the library screen owns those
 * flows; browse pages render read-only rows (missing works still show the
 * 已失效 badge).
 */
@Composable
internal fun WorkListRow(
    item: WorkListItem,
    coverStore: CoverStore,
    onClick: () -> Unit,
    onRemove: (WorkListItem) -> Unit = {},
    onScrape: (WorkListItem) -> Unit = {},
    scrapingWorkId: String? = null,
    showActions: Boolean = true,
) {
    val strings = LocalResources.current
    val greyed = item.missing
    val contentColor = if (greyed) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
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
                color = contentColor,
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
        if (item.progress != null && item.progress != ProgressState.none) {
            Spacer(Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Text(
                    progressLabel(item.progress),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
        if (greyed) {
            Spacer(Modifier.width(8.dp))
            AssistChip(
                onClick = {},
                label = { Text(strings.getString(R.string.missing), style = MaterialTheme.typography.labelMedium) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
            )
            if (showActions) {
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = { onRemove(item) }) { Text(strings.getString(R.string.remove)) }
            }
        } else if (showActions) {
            Spacer(Modifier.width(8.dp))
            ScrapeRowActions(
                item = item,
                scrapingWorkId = scrapingWorkId,
                onScrape = onScrape,
            )
        }
    }
}

/** Task 11 per-row scrape actions: status chip + 刮削/重试/重新刮削 button. */
@Composable
internal fun ScrapeRowActions(
    item: WorkListItem,
    scrapingWorkId: String?,
    onScrape: (WorkListItem) -> Unit,
) {
    val strings = LocalResources.current
    val busy = scrapingWorkId == item.id
    val buttonLabel = when (item.scrapeStatus) {
        ScrapeStatus.OK -> strings.getString(R.string.scrape_again)
        ScrapeStatus.FAILED -> strings.getString(R.string.retry)
        ScrapeStatus.NOT_SCRAPED -> strings.getString(R.string.scrape)
    }
    when (item.scrapeStatus) {
        ScrapeStatus.OK -> Unit
        ScrapeStatus.NOT_SCRAPED -> {
            AssistChip(onClick = {}, label = { Text(strings.getString(R.string.not_scraped), style = MaterialTheme.typography.labelMedium) })
            Spacer(Modifier.width(4.dp))
        }
        ScrapeStatus.FAILED -> {
            AssistChip(
                onClick = {},
                label = { Text(strings.getString(R.string.scrape_failed), style = MaterialTheme.typography.labelMedium) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
            )
            Spacer(Modifier.width(4.dp))
        }
    }
    TextButton(onClick = { onScrape(item) }, enabled = !busy) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
        } else {
            Text(buttonLabel)
        }
    }
}

/** Chinese label for the six listening states (aligned with kikoeru semantics). */
internal fun progressLabel(state: ProgressState): String = state.uiLabel()
