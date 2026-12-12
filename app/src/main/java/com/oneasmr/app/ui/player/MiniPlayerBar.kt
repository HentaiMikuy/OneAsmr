package com.oneasmr.app.ui.player

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oneasmr.app.R
import com.oneasmr.app.data.repository.CoverStore
import com.oneasmr.app.data.repository.CoverType
import com.oneasmr.app.ui.common.CoverImage
import com.oneasmr.app.ui.common.SingleFileThumb

private const val TAG = "MiniPlayerBar"

/**
 * Global mini player bar (plan Task 21): shown above the library/search/etc.
 * screens whenever a media session with content is active.
 *
 * - Visibility is derived from the session connection ([PlayerSnapshot.hasSession])
 *   — the controller binds the session (auto-reconnects on service restart),
 *   so force-stop mid-play + relaunch shows the restored session, and
 *   swipe-to-dismiss / error-stops hide it via the same channel. No
 *   app-local session state exists anywhere.
 * - Tap -> full player page (route carries the session's CURRENT item, so the
 *   page attaches without rebuilding the queue — plan must-not).
 * - 向左或向右滑 -> 划走 = 停止播放（[MiniPlayerViewModel.stopPlayback]）；
 *   两个方向语义一致（M3 SwipeToDismissBox 只支持横向，故没有“下滑”）。
 * - Playback failure (work folder deleted mid-play) -> one toast, then the
 *   session goes idle (service clears + stops) and the bar disappears.
 */
@Composable
fun MiniPlayerBarHost(
    onOpenPlayer: (workId: String, trackIndex: Int) -> Unit,
    viewModel: MiniPlayerViewModel = hiltViewModel(),
) {
    val strings = LocalResources.current
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val cover by viewModel.cover.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coverStore = rememberMiniCoverStore()

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is PlayerEvent.PlaybackFailed) {
                Log.i(TAG, "playback failed event -> toast: ${event.message}")
                Toast.makeText(context, strings.getString(R.string.playback_stopped, event.message), Toast.LENGTH_LONG).show()
            }
        }
    }

    if (!snapshot.hasSession) return

    val onTap: () -> Unit = {
        val workId = snapshot.workId
        val trackIndex = snapshot.trackIndex
        if (workId != null && trackIndex != null) {
            onOpenPlayer(workId, trackIndex)
        }
    }

    MiniPlayerBar(
        snapshot = snapshot,
        coverStore = coverStore,
        cover = cover,
        onTap = onTap,
        onTogglePlayPause = viewModel::togglePlayPause,
        onStop = viewModel::stopPlayback,
    )
}

/**
 * Wave D visual pass: the bar is now a FLOATING pill (12dp horizontal / 8dp
 * bottom margins, [MaterialTheme.shapes.extraLarge] fully-rounded container,
 * surfaceContainerHigh with an 8dp shadow) instead of a full-width strip.
 * Content is a 44dp circle cover thumb, title + mono work code, and a
 * primary-tinted play/pause button; a 3dp playback-position line rides the
 * pill's bottom edge (clipped to the pill shape by the Surface). The dismiss
 * backdrop mirrors the pill silhouette so the errorContainer flash during the
 * swipe tracks the same footprint. Data sources and interactions are
 * unchanged: tap -> open player, horizontal swipe (either direction) -> stop,
 * button -> play/pause.
 *
 * The thumb is the plain [CoverImage] path fed by [MiniCover]: identical
 * cover chain and identical safe-mode rule as a library card, so the pill can
 * only ever show what the library shows for the same work. Single-file items
 * (Videos tab) show their own thumb instead, the same source the singles list
 * renders.
 */
@Composable
private fun MiniPlayerBar(
    snapshot: PlayerSnapshot,
    coverStore: CoverStore,
    cover: MiniCover,
    onTap: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
) {
    val strings = LocalResources.current
    // Swipe-to-dismiss (horizontal; BOTH directions, since SwipeToDismissBox
    // only supports horizontal here):a swipe past the threshold stops playback,
    // which clears the session queue so the bar leaves composition. Handling
    // both anchors matters: with only EndToStart wired, a start-to-end swipe
    // pushed the pill off-screen while the music kept playing.
    val dismissState = rememberSwipeToDismissBoxState()
    val dismissed = dismissState.currentValue
    LaunchedEffect(dismissed) {
        if (dismissed != SwipeToDismissBoxValue.Settled) {
            onStop()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.errorContainer),
            )
        },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            shadowElevation = 8.dp,
        ) {
            Box(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clickable(onClick = onTap)
                        .testTag("mini player playing=${snapshot.isPlaying}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    snapshot.rjCode?.let { rjCode ->
                        val thumbModifier = Modifier
                            .padding(start = 10.dp, end = 12.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                        when (val art = cover) {
                            is MiniCover.Work -> CoverImage(
                                coverStore = coverStore,
                                rjCode = rjCode,
                                type = CoverType.MAIN,
                                rootFolderUri = art.rootFolderUri,
                                relativeDir = art.relativeDir,
                                ageRating = art.ageRating,
                                modifier = thumbModifier,
                            )
                            is MiniCover.Single -> SingleFileThumb(
                                thumbSource = art.thumbSource,
                                kind = art.kind,
                                modifier = thumbModifier,
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            snapshot.trackTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // Mono work code matches the Wave B/C card language;
                        // the work title is the fallback when no code exists.
                        // Single-file keys carry the row id in the code slot,
                        // so their subtitle is the channel / 单档库 line only.
                        val monoCode = snapshot.rjCode?.takeIf { cover is MiniCover.Work }
                        Text(
                            monoCode ?: snapshot.workTitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = if (monoCode != null) FontFamily.Monospace else null,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.testTag(if (snapshot.isPlaying) "mini pause" else "mini play"),
                    ) {
                        Icon(
                            if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = strings.getString(
                                if (snapshot.isPlaying) R.string.pause_action else R.string.play_action,
                            ),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                // Thin playback-position line along the pill's bottom edge.
                LinearProgressIndicator(
                    progress = { snapshot.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f),
                )
            }
        }
    }
}

/** Hilt EntryPoint for the CoverStore inside the bottom-bar mini player. */
@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface MiniPlayerCoverEntryPoint {
    fun coverStore(): CoverStore
}

@Composable
private fun rememberMiniCoverStore(): CoverStore {
    val context = LocalContext.current
    return remember {
        dagger.hilt.android.EntryPointAccessors.fromApplication(
            context.applicationContext,
            MiniPlayerCoverEntryPoint::class.java,
        ).coverStore()
    }
}
