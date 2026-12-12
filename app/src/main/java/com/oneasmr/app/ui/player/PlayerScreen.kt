package com.oneasmr.app.ui.player

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.oneasmr.app.R
import com.oneasmr.app.appString
import com.oneasmr.app.data.local.KeySpec
import com.oneasmr.app.data.local.Work
import com.oneasmr.app.data.local.WorkDao
import com.oneasmr.app.data.local.settings.QueueStore
import com.oneasmr.app.data.local.settings.ContentSafetySettings
import com.oneasmr.app.data.local.settings.SettingsStore
import com.oneasmr.app.data.lyrics.LyricsLoader
import com.oneasmr.app.data.lyrics.LyricsMatcher
import com.oneasmr.app.data.repository.CoverStore
import com.oneasmr.app.data.repository.CoverType
import com.oneasmr.app.data.scanner.TrackNode
import com.oneasmr.app.data.scanner.TrackNodeType
import com.oneasmr.app.data.scanner.TrackTreeBuilder
import com.oneasmr.app.data.scanner.WorkPathResolver
import com.oneasmr.app.domain.lyrics.LrcLyrics
import com.oneasmr.app.domain.player.AudioRepeatMode
import com.oneasmr.app.domain.player.AudioSkip
import com.oneasmr.app.domain.player.PlayQueue
import com.oneasmr.app.domain.player.PlaybackSpeed
import com.oneasmr.app.domain.player.safeModeTitle
import com.oneasmr.app.navigation.Routes
import com.oneasmr.app.player.PlayQueueBuilder
import com.oneasmr.app.player.withContentSafety
import com.oneasmr.app.player.toMediaItems
import com.oneasmr.app.ui.player.SpeedPickerSheet
import com.oneasmr.app.player.PlaybackService
import com.oneasmr.app.player.ResumePositionResolver
import com.oneasmr.app.player.SessionConnection
import com.oneasmr.app.player.toMedia3
import com.oneasmr.app.ui.common.FrostedCensoredCover
import com.oneasmr.app.ui.common.OneAsmrSeekBar
import com.oneasmr.app.ui.common.rememberPressScale
import com.oneasmr.app.ui.work.DocumentFsFactory
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


/**
 * Full player page state (plan Task 21).
 *
 * Task 18/19/20 fields plus the Task 21 surface: playback position /
 * buffered position / duration (progress bar), current timeline index and
 * the current item's rjCode (cover). [playbackFailed] is the failure-path
 * banner (work folder deleted mid-play -> the session clears itself; the UI
 * just reflects the session).
 */
data class PlayerUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val workTitle: String = "",
    val trackTitle: String = "",
    val isPlaying: Boolean = false,
    val canSeek: Boolean = false,
    val queueSize: Int = 0,
    /** 四档循环(顺序/列表循环/单曲循环/播完暂停);值来自 QueueStore 的合并状态。 */
    val repeatMode: AudioRepeatMode = AudioRepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val speed: Float = 1f,
    val playbackState: Int = Player.STATE_IDLE,
    val currentIndex: Int = 0,
    val currentRjCode: String? = null,
    /** 安全模式:当前作品封面应和谐(评级未知时按敏感处理)。 */
    val censored: Boolean = false,
    val playbackFailed: String? = null,
) {
    val ready: Boolean get() = !loading && error == null
    val isBuffering: Boolean get() = playbackState == Player.STATE_BUFFERING
}

/** Task 20 lyrics state (unchanged semantics from Task 20). */
data class LyricsUiState(
    val loading: Boolean = false,
    val lyrics: LrcLyrics? = null,
    val activeIndex: Int = -1,
) {
    val hasLyrics: Boolean get() = !lyrics?.lines.isNullOrEmpty()
}

/** Queue bottom-sheet state: a display mirror of the SESSION timeline. */
data class QueuePanelUiState(
    val open: Boolean = false,
    val items: List<QueuePanelOps.QueuePanelItem> = emptyList(),
    val currentIndex: Int = 0,
)

/**
 * Full player page (plan Task 21).
 *
 * Queue ownership (must-not "播放页不重建队列"): the session is the single
 * source of truth. Two entry modes:
 * - ATTACH-only: the session already plays the requested work (mini bar tap,
 *   cold-start restore, same-work re-entry) — the page only connects a
 *   controller and observes; NOTHING is rebuilt.
 * - LAUNCH: the session is empty or plays another work (detail-page tap) —
 *   the queue is built from the work's live track tree (Task 17/18 launch
 *   flow) and handed to the session; afterwards the session owns it.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val workDao: WorkDao,
    private val fsFactory: DocumentFsFactory,
    private val resumePositionResolver: ResumePositionResolver,
    private val lyricsLoader: LyricsLoader,
    private val queueStore: QueueStore,
    sessionConnection: SessionConnection,
    private val settingsStore: SettingsStore,
) : ViewModel() {

    private val workId: String = checkNotNull(savedStateHandle[Routes.WORK_DETAIL_ARG])
    private val trackIndex: Int = checkNotNull(savedStateHandle[Routes.TRACK_INDEX_ARG])

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    // 500ms ticker 的专用进度流：与 PlayerUiState 解耦，只让 SeekRow 订阅。
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()
    private val _bufferedPositionMs = MutableStateFlow(0L)
    val bufferedPositionMs: StateFlow<Long> = _bufferedPositionMs.asStateFlow()
    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _lyricsUi = MutableStateFlow(LyricsUiState())
    val lyricsUi: StateFlow<LyricsUiState> = _lyricsUi.asStateFlow()

    private val _queuePanel = MutableStateFlow(QueuePanelUiState())
    val queuePanel: StateFlow<QueuePanelUiState> = _queuePanel.asStateFlow()

    private val _sleepTimerUi = MutableStateFlow(SleepTimerUiState())
    val sleepTimerUi: StateFlow<SleepTimerUiState> = _sleepTimerUi.asStateFlow()

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null

    /** 随设置流更新的显示规则；设置尚未读出时先限制显示。 */
    private val contentSafetyState = MutableStateFlow(ContentSafetySettings.LOADING)

    /** Live track tree of the playing work (lyrics matching needs it). */
    private var treeRoot: TrackNode? = null
    private var audioByIndex: Map<Int, TrackNode> = emptyMap()
    /** 真实曲名缓存(trackIndex → 文件名):和谐后还原用,来自启动队列或音轨树。 */
    private var realTitlesByIndex: Map<Int, String> = emptyMap()
    private var workRow: Work? = null
    private var lyricsJob: Job? = null
    private var loadedForTrackIndex: Int? = null
    private var tickerJob: Job? = null

    private val sleepTimerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            _sleepTimerUi.value = SleepTimerUiState.fromExtras(intent)
        }
    }

    init {
        connectAndDispatch()
        // App-local sleep-timer state push from the service (Task 21 picker).
        ContextCompat.registerReceiver(
            context.applicationContext,
            sleepTimerReceiver,
            IntentFilter(PlaybackService.ACTION_SLEEP_TIMER_STATE),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // 第 4 档「播完暂停」在 media3 的 repeat 枚举里没有对应值:服务端把
        // (repeat 值 + pause-at-end 开关)合并成一个 AudioRepeatMode 写进
        // QueueStore,这里订阅那条流作为唯一权威副本 —— 通知栏/耳机键改档位
        // 也会经服务端回流到这里。
        viewModelScope.launch {
            queueStore.repeatMode.collect { mode ->
                _uiState.update { it.copy(repeatMode = mode) }
            }
        }
        // 安全模式开关变化 → 重算封面和谐状态,并把会话队列曲名同步为
        // 「音频 N」或还原真实曲名(见 syncQueueTitlesToSafeMode)。
        viewModelScope.launch {
            settingsStore.contentSafety.collect { settings ->
                contentSafetyState.value = settings
                refreshFromController()
                syncQueueTitlesToSafeMode()
            }
        }
        // Failure channel (work folder deleted mid-play): the shared session
        // connection's error event is the reliable source — the page's own
        // controller can miss onPlayerError when the service clears+stops
        // right after the error. Same event drives the mini-bar toast.
        viewModelScope.launch {
            sessionConnection.events.collect { event ->
                if (event is PlayerEvent.PlaybackFailed) {
                    _uiState.update { it.copy(playbackFailed = event.message) }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Connection + entry-mode dispatch
    // ------------------------------------------------------------------

    /**
     * Connects the controller and dispatches the entry mode. The controller's
     * own connection runs on the main looper — reading the future via
     * `future.get()` on the main thread would deadlock it, so the get() lives
     * INSIDE the completion listener (which runs after the future resolved).
     */
    private fun connectAndDispatch() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val controller = try {
                future.get()
            } catch (e: Exception) {
                _uiState.update { it.copy(loading = false, error = appString(R.string.playback_connection_error, e.message)) }
                return@addListener
            }
            this.controller = controller
            val parts = controller.currentMediaItem?.mediaId?.let(KeySpec::parseTrackKey)
            val sameWork = parts != null &&
                KeySpec.workId(parts.sourceScope, parts.rjCode) == workId
            if (controller.mediaItemCount > 0 && sameWork) {
                // ATTACH: the session already owns this work's queue (mini bar
                // tap / restored session / same-work re-entry). Never rebuild.
                attachOnly(controller, parts!!)
            } else {
                dispatchSettled(controller)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /**
     * Cold-start race (deep-link straight into the player): the session's
     * [PlaybackService.restoreSession] populates the persisted queue
     * asynchronously, so a just-connected controller can look empty. The
     * persisted queue (QueueStore, Task 18) IS the session's own state —
     * when it belongs to the requested work we WAIT for the restore to land
     * and attach instead of rebuilding (plan must-not). Bounded; on timeout
     * the session is genuinely empty and the launch path takes over.
     */
    private fun dispatchSettled(controller: MediaController) {
        viewModelScope.launch {
            val persisted = withContext(Dispatchers.IO) { queueStore.queue.first() }
            if (persisted?.workId != workId) {
                launchFromTree(controller)
                return@launch
            }
            var waited = 0L
            while (waited < RESTORE_SETTLE_MS) {
                val p = controller.currentMediaItem?.mediaId?.let(KeySpec::parseTrackKey)
                if (controller.mediaItemCount > 0 && p != null &&
                    KeySpec.workId(p.sourceScope, p.rjCode) == workId
                ) {
                    attachOnly(controller, p)
                    return@launch
                }
                delay(RESTORE_POLL_MS)
                waited += RESTORE_POLL_MS
            }
            Log.w(TAG, "persisted session for $workId never landed; falling back to launch")
            launchFromTree(controller)
        }
    }

    private fun attachOnly(controller: MediaController, parts: KeySpec.TrackKeyParts) {
        Log.i(TAG, "attach-only: session already plays $workId (queue=${controller.mediaItemCount}, index=${controller.currentMediaItemIndex})")
        registerSessionListener(controller)
        refreshFromController()
        viewModelScope.launch {
            // 同作品内换音轨:会话已经在放这个作品时,请求的音轨与当前曲目不同
            // 就必须真的切过去(点音轨 = 播放该音轨),否则"再点一条就静默失效"。
            // 断点续播要读 playback_state,失败只降级为不切歌,不能连累整页。
            val switchedTrackIndex = try {
                switchToRequestedTrack(controller)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "attach-only: track switch failed (${e.message})")
                null
            }
            val playingTrackIndex = switchedTrackIndex ?: parts.trackIndex
            // Lyrics need the work tree; load it lazily (never blocks the UI).
            runCatching { loadWorkTree() }
                .onFailure { Log.w(TAG, "attach-only: tree unavailable (${it.message}); lyrics entry hidden") }
            loadLyricsFor(playingTrackIndex)
            // 会话队列可能来自开关开启时的旧构建:按当前开关重同步曲名。
            syncQueueTitlesToSafeMode()
        }
        startTicker()
    }

    /**
     * 会话里已有本作品的队列时,把播放位置切到导航参数请求的音轨。
     *
     * attach 路径原本只接管控制器、从不碰队列(见 plan 的"播放页不重建队列"),
     * 于是"点另一条音轨"会退化成"打开播放页看当前曲目"。这里按 mediaId 里的
     * trackIndex 在会话队列里找到目标条目,套用与首次启动相同的断点续播策略
     * (resumePositionResolver)后 seek + play。
     *
     * @return 切换后的音轨号;没有切换(请求的就是当前曲目 / 队列里找不到该音轨)
     * 时返回 null,调用方沿用当前曲目。
     */
    private suspend fun switchToRequestedTrack(controller: MediaController): Int? {
        if (controller.mediaItemCount == 0) return null
        val currentKey = controller.currentMediaItem?.mediaId?.let(KeySpec::parseTrackKey)
        if (currentKey?.trackIndex == trackIndex) return null
        val targetQueueIndex = (0 until controller.mediaItemCount).firstOrNull { index ->
            KeySpec.parseTrackKey(controller.getMediaItemAt(index).mediaId)?.trackIndex == trackIndex
        } ?: run {
            Log.w(
                TAG,
                "attach-only: track $trackIndex not in session queue " +
                    "(${controller.mediaItemCount} items, current=${currentKey?.trackIndex}); staying put",
            )
            return null
        }
        val targetKey = KeySpec.parseTrackKey(controller.getMediaItemAt(targetQueueIndex).mediaId)
        val startPositionMs = resumePositionResolver.resolve(
            targetKey?.let { KeySpec.trackKey(it.sourceScope, it.rjCode, it.trackIndex) },
        )
        controller.seekTo(targetQueueIndex, startPositionMs)
        controller.play()
        Log.i(
            TAG,
            "attach-only: switched to track $trackIndex " +
                "(queue index=$targetQueueIndex, start=${startPositionMs}ms)",
        )
        return trackIndex
    }

    private fun launchFromTree(controller: MediaController) {
        viewModelScope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) { buildLaunch() }
            }
            outcome
                .onSuccess { launch -> applyLaunch(controller, launch) }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    _uiState.update { it.copy(loading = false, error = e.message ?: appString(R.string.playback_start_failed)) }
                }
        }
    }

    private suspend fun buildLaunch(): PlaybackLaunch {
        val work = workDao.getById(workId)
            ?: throw IllegalStateException(appString(R.string.work_not_in_library, workId))
        workRow = work
        val fs = fsFactory.create(work.rootFolderUri)
        return when (val resolved = WorkPathResolver(fs).resolve(work.relativeDir)) {
            is WorkPathResolver.Result.NotFound ->
                throw IllegalStateException(appString(R.string.work_folder_error, resolved.message))
            is WorkPathResolver.Result.Found -> {
                val tree = TrackTreeBuilder(fs).build(
                    resolved.path, resolved.displayName, resolved.documentUri,
                )
                treeRoot = tree.root
                audioByIndex = collectAudioNodes(tree.root)
                val queue = PlayQueueBuilder().build(
                    workId = work.id,
                    workTitle = work.title,
                    root = tree.root,
                    startTrackIndex = trackIndex,
                )
                // 真实曲名先缓存，解除限制时靠它还原。
                realTitlesByIndex = queue.items.associate { it.trackIndex to it.trackTitle }
                if (!queue.isPlayable) {
                    throw IllegalStateException(appString(R.string.no_audio_tracks))
                }
                // 按统一显示规则，在队列交给会话前把曲名
                // 和谐为「音频 N」,通知栏封面同刻换默认占位 —— 和谐决策
                // 编码进 artworkUri 的 censored 参数(见 MediaItemMapper)。
                val censoredArt = settingsStore.contentSafety.first().shouldCensor(work.ageRating)
                val startItem = queue.items[queue.startIndex]
                val startPositionMs = resumePositionResolver.resolve(
                    KeySpec.trackKey(startItem.sourceScope, startItem.rjCode, startItem.trackIndex),
                )
                PlaybackLaunch(queue, startPositionMs, work, censoredArt)
            }
        }
    }

    private suspend fun applyLaunch(controller: MediaController, launch: PlaybackLaunch) {
        _uiState.update {
            it.copy(
                workTitle = launch.work.title,
                trackTitle = launch.queue.items[launch.queue.startIndex].let { item ->
                    safeModeTitle(item.trackIndex, item.trackTitle, item.trackTitle, launch.censoredArt).orEmpty()
                },
            )
        }
        controller.setMediaItems(
            launch.queue.toMediaItems(censored = launch.censoredArt),
            launch.queue.startIndex,
            launch.startPositionMs,
        )
        controller.prepare()
        // 共享播放器上的 repeat/pauseAtEnd 可能还留着上一个视频会话的结束策略
        // (见 VideoPlayerScreen 的退出续播契约:视频条目退出页面后继续播,
        // 并保留自己的「播完暂停」)。音频队列接管时间线时必须把 QueueStore
        // 里的音频档位重新落地,否则音频会继承视频的档位。
        val audioMode = withContext(Dispatchers.IO) { queueStore.repeatMode.first() }
        _uiState.update { it.copy(repeatMode = audioMode) }
        sendAudioRepeatMode(controller, audioMode)
        val shuffle = withContext(Dispatchers.IO) { queueStore.shuffleEnabled.first() }
        if (shuffle && !controller.shuffleModeEnabled) {
            controller.shuffleModeEnabled = true
        }
        controller.play()
        registerSessionListener(controller)
        refreshFromController()
        loadLyricsFor(launch.queue.items[launch.queue.startIndex].trackIndex)
        startTicker()
    }

    private data class PlaybackLaunch(
        val queue: PlayQueue,
        val startPositionMs: Long,
        val work: Work,
        val censoredArt: Boolean,
    )

    /**
     * 重算当前封面和谐状态：绝对限制，或 NSFW 关且评级敏感时隐藏。
     * 评级写入后(详情页设置年龄分级)
     * 刷新即生效。
     */
    private fun updateCensored() {
        val censored = contentSafetyState.value.shouldCensor(workRow?.ageRating)
        _uiState.update { it.copy(censored = censored) }
    }

    /**
     * 显示规则变化后同步会话队列：需要限制显示时，曲名全部替换
     * 为「音频 N」且 artworkUri 换和谐形态;重新打开 → 还原真实曲名与真实
     * 封面 URI(真实曲名依赖 [realTitlesByIndex],缺失时先补加载音轨树)。
     * 只换 metadata 里的 title/artworkUri,mediaId/uri 不变;保留当前曲目、
     * 进度与播放状态。两者都无变化时直接返回,不触碰会话。
     */
    private suspend fun syncQueueTitlesToSafeMode() {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return
        var harmonize = contentSafetyState.value.shouldCensor(workRow?.ageRating)
        if (!harmonize && realTitlesByIndex.isEmpty()) {
            loadWorkTree()
            if (realTitlesByIndex.isEmpty()) return
            // 补加载后 workRow 已从库刷新(评级可能已变),重新决策,避免用旧评级。
            harmonize = contentSafetyState.value.shouldCensor(workRow?.ageRating)
        }
        val timeline = c.currentTimeline
        val replacement = mutableListOf<Pair<Int, androidx.media3.common.MediaItem>>()
        var currentItemTitle: String? = null
        for (i in 0 until timeline.windowCount) {
            val window = androidx.media3.common.Timeline.Window()
            timeline.getWindow(i, window)
            val item = window.mediaItem ?: continue
            val parts = item.mediaId?.let(KeySpec::parseTrackKey)
            val trackIndex = parts?.trackIndex
            val updated = item.withContentSafety(
                censored = harmonize,
                realTitle = trackIndex?.let(realTitlesByIndex::get),
            )
            if (i == c.currentMediaItemIndex) {
                currentItemTitle = updated.mediaMetadata.title?.toString()
            }
            if (updated !== item) replacement += i to updated
        }
        if (replacement.isEmpty()) return
        replacement.forEach { (index, item) -> c.replaceMediaItem(index, item) }
        // 元数据替换异步落地，此刻 refreshFromController 读到的还是旧标题；
        // 曲名按预期值乐观更新,队列面板由 onTimelineChanged 落地后自动刷新。
        _uiState.update { it.copy(trackTitle = currentItemTitle ?: it.trackTitle) }
    }

    /** Loads the work row + live track tree (shared by launch + attach paths). */
    private suspend fun loadWorkTree() {
        // 每次从库读:年龄评级等元数据可被详情页修改,VM 存活期间也要拿到新值。
        val work = workDao.getById(workId) ?: return
        workRow = work
        updateCensored()
        // SAF 全树走 IO:attach 进入/NSFW 切换路径都不再冻结主线程。
        val (root, byIndex) = withContext(Dispatchers.IO) {
            val fs = fsFactory.create(work.rootFolderUri)
            val resolved = WorkPathResolver(fs).resolve(work.relativeDir)
            if (resolved is WorkPathResolver.Result.Found) {
                val tree = TrackTreeBuilder(fs).build(
                    resolved.path, resolved.displayName, resolved.documentUri,
                )
                tree.root to collectAudioNodes(tree.root)
            } else {
                null to emptyMap()
            }
        }
        treeRoot = root
        audioByIndex = byIndex
        realTitlesByIndex = audioByIndex.mapValues { (_, node) -> node.name }
    }

    private fun registerSessionListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _uiState.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _uiState.update { it.copy(playbackState = playbackState) }
            }

            override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
                _uiState.update {
                    it.copy(canSeek = availableCommands.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
                }
            }

            override fun onEvents(player: Player, events: Player.Events) {
                // 跳转后立即同步进度和字幕高亮，不等下一次 500ms 轮询。
                if (events.containsAny(Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_TIMELINE_CHANGED)) {
                    refreshProgress(player)
                }
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                mediaItem?.mediaMetadata?.title?.toString()?.let { title ->
                    _uiState.update { it.copy(trackTitle = title, playbackFailed = null) }
                }
                mediaItem?.mediaMetadata?.artist?.toString()?.let { artist ->
                    _uiState.update { it.copy(workTitle = artist) }
                }
                val trackKey = mediaItem?.mediaId?.let(KeySpec::parseTrackKey)
                _uiState.update { it.copy(currentRjCode = trackKey?.rjCode) }
                if (trackKey != null) loadLyricsFor(trackKey.trackIndex)
                refreshQueuePanelSilently()
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                _uiState.update { it.copy(queueSize = timeline.windowCount) }
                refreshQueuePanelSilently()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _uiState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
                _uiState.update { it.copy(speed = playbackParameters.speed) }
            }

            override fun onPlayerError(error: PlaybackException) {
                // Session clears itself on fatal errors (PlaybackService); the
                // page just surfaces the failure banner — no ANR, no retry loop.
                _uiState.update { it.copy(playbackFailed = error.message ?: error.errorCodeName) }
            }
        })
    }

    private fun refreshFromController() {
        val c = controller ?: return
        val current = c.currentMediaItem
        val parts = current?.mediaId?.let(KeySpec::parseTrackKey)
        refreshProgress(c)
        _uiState.update {
            it.copy(
                loading = false,
                workTitle = current?.mediaMetadata?.artist?.toString() ?: it.workTitle,
                trackTitle = current?.mediaMetadata?.title?.toString() ?: it.trackTitle,
                isPlaying = c.isPlaying,
                canSeek = c.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM),
                queueSize = c.mediaItemCount,
                shuffleEnabled = c.shuffleModeEnabled,
                speed = c.playbackParameters.speed,
                playbackState = c.playbackState,
                currentIndex = c.currentMediaItemIndex,
                currentRjCode = parts?.rjCode,
            )
        }
        updateCensored()
    }

    private fun refreshProgress(player: Player) {
        _positionMs.value = player.currentPosition.coerceAtLeast(0L)
        _bufferedPositionMs.value = player.bufferedPosition.coerceAtLeast(0L)
        _durationMs.value = player.duration.coerceAtLeast(0L)
    }

    /** 500ms position/buffer ticker — the media-session getters are
     *  main-thread affine; the ViewModel scope runs on Main.immediate.
     *  只写三个进度流，PlayerUiState 不参与，避免整页每 500ms 重组。 */
    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                val c = controller ?: break
                refreshProgress(c)
                delay(POSITION_TICK_MS)
            }
        }
    }

    override fun onCleared() {
        lyricsJob?.cancel()
        tickerJob?.cancel()
        runCatching { context.applicationContext.unregisterReceiver(sleepTimerReceiver) }
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        super.onCleared()
    }

    // ------------------------------------------------------------------
    // Task 20 synced lyrics
    // ------------------------------------------------------------------

    private fun collectAudioNodes(root: TrackNode): Map<Int, TrackNode> {
        val byIndex = mutableMapOf<Int, TrackNode>()
        fun walk(node: TrackNode) {
            if (node.isFolder) {
                node.children.forEach { walk(it) }
                return
            }
            if (node.type == TrackNodeType.AUDIO && node.trackIndex != null) {
                byIndex[node.trackIndex] = node
            }
        }
        walk(root)
        return byIndex
    }

    private fun loadLyricsFor(trackIndex: Int) {
        if (loadedForTrackIndex == trackIndex) return
        val root = treeRoot
        val audio = audioByIndex[trackIndex]
        if (root == null || audio == null) {
            // 树还没就绪(会话内切歌时,transition 回调可能早于 loadWorkTree
            // 完成)时**不能**占用 loadedForTrackIndex —— 否则树加载完成后那次
            // 补加载会被上面的早退挡掉,歌词在本页再也出不来。
            _lyricsUi.value = LyricsUiState()
            return
        }
        loadedForTrackIndex = trackIndex
        lyricsJob?.cancel()
        val lyricsNode = LyricsMatcher.findLyrics(root, audio.relativePath)
        if (lyricsNode == null) {
            Log.i(TAG, "lyrics: no matching lyrics/subtitle for track $trackIndex (${audio.relativePath})")
            _lyricsUi.value = LyricsUiState()
            return
        }
        _lyricsUi.value = LyricsUiState(loading = true)
        lyricsJob = viewModelScope.launch {
            val lyrics = withContext(Dispatchers.IO) {
                lyricsLoader.load(lyricsNode.documentUri, lyricsNode.name)
            }
            if (lyrics == null) {
                Log.w(TAG, "lyrics: unavailable for track $trackIndex (${lyricsNode.name})")
                _lyricsUi.value = LyricsUiState()
                return@launch
            }
            _lyricsUi.update { it.copy(loading = false, lyrics = lyrics) }
            // 高亮跟随 positionMs 流（500ms 节拍），不再 100ms 轮询 MediaController。
            positionMs.collect { pos ->
                val index = lyrics.indexAt(pos)
                if (index != _lyricsUi.value.activeIndex) {
                    _lyricsUi.update { it.copy(activeIndex = index) }
                }
            }
        }
    }

    fun seekToLyric(timestampMs: Long) {
        controller?.seekTo(timestampMs)
    }

    // ------------------------------------------------------------------
    // Transport + modes (session commands; Task 18 semantics)
    // ------------------------------------------------------------------

    /**
     * 直接选择四档播放策略，仍通过原有会话命令原子应用并持久化。
     * 返回已下发的档位供 UI 提示；控制器不可用时返回 null。
     */
    fun setRepeatMode(mode: AudioRepeatMode): AudioRepeatMode? {
        val c = controller ?: return null
        sendAudioRepeatMode(c, mode)
        _uiState.update { it.copy(repeatMode = mode) }
        Log.i(TAG, "audio repeat -> $mode")
        return mode
    }

    /**
     * 整档一次性下发:基档(media3 repeat int)+「播完暂停」开关打包进同一条
     * 会话命令,由服务端原子落地并合并持久化 —— 分两步写会让 UI 先闪一个
     * 中间档(见 PlaybackService.ACTION_AUDIO_SET_REPEAT_MODE)。
     */
    private fun sendAudioRepeatMode(c: MediaController, mode: AudioRepeatMode) {
        c.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_AUDIO_SET_REPEAT_MODE, Bundle.EMPTY),
            Bundle().apply {
                putInt(PlaybackService.EXTRA_AUDIO_REPEAT_BASE, mode.baseMode.toMedia3())
                putBoolean(PlaybackService.EXTRA_AUDIO_PAUSE_AT_END, mode.pauseAtEnd)
            },
        )
    }

    /** 随机开关：返回已应用的开关状态，不可用时返回 null。 */
    fun toggleShuffle(): Boolean? {
        val c = controller ?: return null
        val next = !c.shuffleModeEnabled
        c.shuffleModeEnabled = next
        return next
    }

    fun setSpeed(speed: Float) {
        val c = controller ?: return
        c.setPlaybackSpeed(PlaybackSpeed.normalize(speed))
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun prevTrack() {
        val c = controller ?: return
        if (c.mediaItemCount > 0) c.seekToPreviousMediaItem()
    }

    fun nextTrack() {
        val c = controller ?: return
        if (c.mediaItemCount > 0) c.seekToNextMediaItem()
    }

    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        c.seekTo(c.currentMediaItemIndex, positionMs.coerceAtLeast(0L))
    }

    fun skip(direction: AudioSkip) {
        val c = controller ?: return
        if (c.mediaItemCount == 0 || !c.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) return
        // 连点时以控制器的实时位置为准，不能从上次界面刷新的位置起算。
        val target = direction.targetMs(c.currentPosition, c.duration) ?: return
        c.seekTo(target)
    }

    // ------------------------------------------------------------------
    // Queue panel (Task 21): edits the SESSION queue via QueueOps semantics
    // ------------------------------------------------------------------

    fun openQueuePanel() {
        refreshQueuePanel()
        _queuePanel.update { it.copy(open = true) }
    }

    fun closeQueuePanel() {
        _queuePanel.update { it.copy(open = false) }
    }

    fun moveQueueItem(from: Int, to: Int) {
        val c = controller ?: return
        val move = QueuePanelOps.resolveMove(queueMirror(), from, to) ?: return
        c.moveMediaItem(move.first, move.second)
        refreshQueuePanel()
    }

    fun removeQueueItem(index: Int) {
        val c = controller ?: return
        val remove = QueuePanelOps.resolveRemove(queueMirror(), index) ?: return
        c.removeMediaItem(remove)
        refreshQueuePanel()
    }

    fun seekToQueueItem(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) c.seekTo(index, 0L)
    }

    private fun queueMirror(): PlayQueue =
        QueuePanelOps.mirror(currentTimelineEntries(), controller?.currentMediaItemIndex ?: 0)

    private fun currentTimelineEntries(): List<QueuePanelOps.Entry> {
        val c = controller ?: return emptyList()
        val entries = mutableListOf<QueuePanelOps.Entry>()
        val timeline = c.currentTimeline
        for (i in 0 until timeline.windowCount) {
            val window = androidx.media3.common.Timeline.Window()
            timeline.getWindow(i, window)
            val mediaItem = window.mediaItem ?: continue
            entries += QueuePanelOps.Entry(
                mediaId = mediaItem.mediaId,
                trackTitle = mediaItem.mediaMetadata.title?.toString().orEmpty(),
                workTitle = mediaItem.mediaMetadata.artist?.toString().orEmpty(),
            )
        }
        return entries
    }

    private fun refreshQueuePanel() {
        val c = controller ?: return
        val currentIndex = c.currentMediaItemIndex
        _queuePanel.value = _queuePanel.value.copy(
            items = QueuePanelOps.rows(currentTimelineEntries(), currentIndex),
            currentIndex = currentIndex,
        )
    }

    private fun refreshQueuePanelSilently() {
        if (_queuePanel.value.open) refreshQueuePanel()
    }

    // ------------------------------------------------------------------
    // Sleep timer (Task 19 presets; Task 21 picker UI)
    // ------------------------------------------------------------------

    fun startSleepTimerMs(ms: Long) {
        sendSleepTimerCommand(
            Bundle().apply { putLong(PlaybackService.EXTRA_SLEEP_TIMER_MS, ms) },
        )
    }

    fun startSleepTimerEndOfTrack() {
        sendSleepTimerCommand(
            Bundle().apply { putString(PlaybackService.EXTRA_SLEEP_TIMER_MODE, PlaybackService.MODE_END_OF_TRACK) },
        )
    }

    fun cancelSleepTimer() {
        sendSleepTimerCommand(
            Bundle().apply { putBoolean(PlaybackService.EXTRA_SLEEP_TIMER_CANCEL, true) },
        )
    }

    /** Pulls the current timer state (first open; then the broadcast ticks). */
    fun querySleepTimerState() {
        val c = controller ?: return
        val future = c.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_SLEEP_TIMER_STATE, Bundle.EMPTY),
            Bundle.EMPTY,
        )
        future.addListener({
            val result = try {
                future.get()
            } catch (e: Exception) {
                Log.w(TAG, "sleep timer state query failed: ${e.message}")
                null
            }
            result?.extras?.let { _sleepTimerUi.value = SleepTimerUiState.fromBundle(it) }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun sendSleepTimerCommand(args: Bundle) {
        val c = controller ?: return
        c.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_SLEEP_TIMER_SET, Bundle.EMPTY),
            args,
        )
    }

    companion object {
        private const val TAG = "PlayerViewModel"
        private const val POSITION_TICK_MS = 500L
        private const val RESTORE_SETTLE_MS = 2_000L
        private const val RESTORE_POLL_MS = 100L
    }
}

/** Sleep-timer picker view state — driven by the service broadcast/query. */
data class SleepTimerUiState(
    val active: Boolean = false,
    val modeName: String = "COUNTDOWN",
    val remainingMs: Long = 0L,
    val display: String = "",
) {
    companion object {
        fun fromExtras(intent: Intent): SleepTimerUiState = SleepTimerUiState(
            active = intent.getBooleanExtra(PlaybackService.EXTRA_SLEEP_TIMER_ACTIVE, false),
            modeName = intent.getStringExtra(PlaybackService.EXTRA_SLEEP_TIMER_MODE) ?: "COUNTDOWN",
            remainingMs = intent.getLongExtra(PlaybackService.EXTRA_SLEEP_TIMER_REMAINING_MS, 0L),
            display = intent.getStringExtra(PlaybackService.EXTRA_SLEEP_TIMER_DISPLAY).orEmpty(),
        )

        fun fromBundle(bundle: Bundle): SleepTimerUiState = SleepTimerUiState(
            active = bundle.getBoolean(PlaybackService.EXTRA_SLEEP_TIMER_ACTIVE, false),
            modeName = bundle.getString(PlaybackService.EXTRA_SLEEP_TIMER_MODE) ?: "COUNTDOWN",
            remainingMs = bundle.getLong(PlaybackService.EXTRA_SLEEP_TIMER_REMAINING_MS, 0L),
            display = bundle.getString(PlaybackService.EXTRA_SLEEP_TIMER_DISPLAY).orEmpty(),
        )
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PlayerCoverEntryPoint {
    fun coverStore(): CoverStore
}

@Composable
private fun rememberPlayerCoverStore(): CoverStore {
    val context = LocalContext.current
    return remember {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            PlayerCoverEntryPoint::class.java,
        ).coverStore()
    }
}

/**
 * Full player screen (plan Task 21): cover, track/work
 * titles, buffered seek slider, ±5s buttons, prev/play/next, repeat /
 * shuffle / speed, sleep-timer picker (Task 19 presets), lyrics panel toggle
 * (Task 20 — entry hidden when the track has no .lrc) and the queue bottom
 * sheet (Task 18 reorder surface). Lock-screen styling is the MediaSession
 * notification (Task 17) — no custom work here.
 *
 * Wave D visual pass (cover-forward, dark-immersive): the current track's
 * cover doubles as a blurred full-bleed backdrop under a heavier scrim (see
 * [PlayerBackdrop]); the hero cover floats centered on a 32dp shadow;
 * play/pause is a 64dp primary circle flanked by shuffle/prev/next/repeat;
 * secondary actions (speed, sleep, lyrics, queue) are tonal pills. All
 * playback behavior, session flows and semantics strings are unchanged.
 *
 * 布局为上下两段式：中区 weight(1f) 承载全屏歌词（卡拉OK模式）或自适应英雄区
 * （按有无字幕自动调节封面比例与弹性间距，使封面、曲名/作品信息、三行字幕与
 * 进度条在视觉上均匀分布）；滑杆/时间/传输键/功能丸组成底部控制簇固定停靠屏幕底部。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    onBack: () -> Unit = {},
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val strings = LocalResources.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsUi.collectAsStateWithLifecycle()
    val queuePanel by viewModel.queuePanel.collectAsStateWithLifecycle()
    val sleepTimer by viewModel.sleepTimerUi.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coverStore = rememberPlayerCoverStore()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* granted or denied — playback proceeds either way */ }

    var showSpeedDialog by rememberSaveable { mutableStateOf(false) }
    var showSleepDialog by rememberSaveable { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var failureDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(showSleepDialog) {
        if (showSleepDialog) viewModel.querySleepTimerState()
    }
    LaunchedEffect(state.playbackFailed) {
        failureDismissed = state.playbackFailed == null
    }

    // Wave D: the hero cover decodes the full-size MAIN cover; the full-bleed
    // backdrop resolves the THUMB_360 file separately — it is blurred at 32dp,
    // so a full-size decode there only wastes memory and frame time (the same
    // local-first CoverStore.coverModelFor resolution CoverImage runs
    // internally; the fallback chain guarantees a model either way).
    val currentRjCode = state.currentRjCode
    var coverModel by remember(currentRjCode) { mutableStateOf<Any?>(null) }
    var backdropModel by remember(currentRjCode) { mutableStateOf<Any?>(null) }
    LaunchedEffect(currentRjCode) {
        if (currentRjCode.isNullOrBlank()) {
            coverModel = null
            backdropModel = null
        } else {
            coverModel = coverStore.coverModelFor(currentRjCode, CoverType.MAIN, null, null)
            backdropModel = coverStore.coverModelFor(currentRjCode, CoverType.THUMB_360, null, null)
        }
    }
    val overBackdrop = !currentRjCode.isNullOrBlank()

    Box(Modifier.fillMaxSize()) {
        if (overBackdrop) {
            PlayerBackdrop(backdropModel, censored = state.censored)
        }
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .playerSwipeNavigation(
                    onOpenLyrics = { if (state.ready && lyricsState.hasLyrics) showLyrics = true },
                    onBack = onBack,
                ),
        ) {
        Row(
            Modifier
                .fillMaxWidth()
                // 浅色封面下白色返回键/标题会融进去：沉浸背景时垫黑->透明 scrim。
                .then(
                    if (overBackdrop) {
                        Modifier.background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent),
                            ),
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = strings.getString(R.string.back),
                    // White over the immersive backdrop (Wave C language);
                    // default content color when no cover backs the page.
                    tint = if (overBackdrop) Color.White else Color.Unspecified,
                )
            }
            Text(
                state.workTitle.ifEmpty { strings.getString(R.string.playback) },
                style = MaterialTheme.typography.titleMedium,
                color = if (overBackdrop) Color.White else Color.Unspecified,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (state.playbackFailed != null && !failureDismissed) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("playback failed"),
            ) {
                Row(
                    Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        strings.getString(R.string.playback_error, state.playbackFailed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { failureDismissed = true }) { Text(strings.getString(R.string.got_it)) }
                }
            }
        }

        when {
            state.loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(strings.getString(R.string.playback_starting), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            state.error != null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        state.error!!,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            else -> {
                PlayerContent(
                    state = state,
                    sleepTimer = sleepTimer,
                    lyricsState = lyricsState,
                    showLyrics = showLyrics,
                    onToggleLyrics = { showLyrics = !showLyrics },
                    coverModel = coverModel,
                    censored = state.censored,
                    positionMs = viewModel.positionMs,
                    bufferedPositionMs = viewModel.bufferedPositionMs,
                    durationMs = viewModel.durationMs,
                    onSeek = viewModel::seekTo,
                    onSkip = viewModel::skip,
                    onPrev = viewModel::prevTrack,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onNext = viewModel::nextTrack,
                    onSelectRepeat = viewModel::setRepeatMode,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onSpeedClick = { showSpeedDialog = true },
                    onSleepClick = { showSleepDialog = true },
                    onQueueClick = viewModel::openQueuePanel,
                    onSeekToLyric = viewModel::seekToLyric,
                )
            }
        }
        }
    }

    if (showSpeedDialog) {
        SpeedPickerSheet(
            current = state.speed,
            onSelect = { viewModel.setSpeed(it) },
            onDismiss = { showSpeedDialog = false },
        )
    }

    if (showSleepDialog) {
        SleepTimerDialog(
            state = sleepTimer,
            onPreset = { viewModel.startSleepTimerMs(it); showSleepDialog = false },
            onEndOfTrack = { viewModel.startSleepTimerEndOfTrack(); showSleepDialog = false },
            onCancelTimer = { viewModel.cancelSleepTimer() },
            onDismiss = { showSleepDialog = false },
        )
    }

    if (queuePanel.open) {
        ModalBottomSheet(onDismissRequest = viewModel::closeQueuePanel) {
            QueuePanelSheet(
                queuePanel = queuePanel,
                onMove = viewModel::moveQueueItem,
                onRemove = viewModel::removeQueueItem,
                onSeek = viewModel::seekToQueueItem,
            )
        }
    }
}

private fun Modifier.playerSwipeNavigation(
    onOpenLyrics: () -> Unit,
    onBack: () -> Unit,
): Modifier = pointerInput(onOpenLyrics, onBack) {
    val minDistance = 64.dp.toPx()
    lateinit var down: PointerInputChange
    detectDragGestures(
        orientationLock = Orientation.Vertical,
        onDragStart = { firstDown, _, _ -> down = firstDown },
        onDragEnd = { up ->
            val delta = up.position - down.position
            val distanceY = abs(delta.y)
            if (up.id == down.id && distanceY >= minDistance && distanceY > abs(delta.x)) {
                if (delta.y < 0f) onOpenLyrics() else onBack()
            }
        },
        onDrag = { _, _ -> },
    )
}

/**
 * Wave D backdrop: the current track's own cover, full-bleed and blurred.
 * Modifier.blur is RenderEffect-backed and only exists on API 31+, so below
 * 31 the scrim alone carries the melt-into-the-page effect. The scrim runs
 * background @ 0.55 (top) → background @ 0.85 (bottom) — darker than Wave C's
 * 0.3 → 1.0 because transport controls and lyrics sit directly on it and
 * need guaranteed contrast over any cover art.
 */
@Composable
private fun PlayerBackdrop(coverModel: Any?, censored: Boolean) {
    val backdropModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.fillMaxSize().blur(32.dp)
    } else {
        Modifier.fillMaxSize()
    }
    if (censored) {
        FrostedCensoredCover(model = coverModel, modifier = backdropModifier)
    } else {
        AsyncImage(
            model = coverModel,
            contentDescription = null,
            modifier = backdropModifier,
            contentScale = ContentScale.Crop,
            placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceVariant),
            error = ColorPainter(MaterialTheme.colorScheme.surfaceVariant),
        )
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                        MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                    ),
                ),
            ),
    )
}

/** 模式切换提示浮层的停留时长。 */
private const val MODE_HINT_MS = 1600L

@Composable
private fun PlayerContent(
    state: PlayerUiState,
    sleepTimer: SleepTimerUiState,
    lyricsState: LyricsUiState,
    showLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    coverModel: Any?,
    censored: Boolean,
    positionMs: StateFlow<Long>,
    bufferedPositionMs: StateFlow<Long>,
    durationMs: StateFlow<Long>,
    onSeek: (Long) -> Unit,
    onSkip: (AudioSkip) -> Unit,
    onPrev: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onSelectRepeat: (AudioRepeatMode) -> AudioRepeatMode?,
    onToggleShuffle: () -> Boolean?,
    onSpeedClick: () -> Unit,
    onSleepClick: () -> Unit,
    onQueueClick: () -> Unit,
    onSeekToLyric: (Long) -> Unit,
) {
    val strings = LocalResources.current
    // 应用内模式提示，替代系统 Toast：Android 12+ 文本 Toast 由 SystemUI
    // 渲染，对可见实例重复 setText/show 不刷新，cancel+新建又有移除竞态，
    // 两者都做不到快速连点时"立即替换上一条"。状态写入即时换文案，tick
    // 递增重启 LaunchedEffect 取消旧的消失计时。
    var modeHint by remember { mutableStateOf<String?>(null) }
    var modeHintTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(modeHintTick) {
        if (modeHint != null) {
            delay(MODE_HINT_MS)
            modeHint = null
        }
    }
    // 上下两段式（原整列 verticalScroll 顶部对齐，高屏下功能丸下方留大片空白）：
    // 中区 weight(1f) 吃掉所有剩余高度，底部控制簇固定停靠屏幕底部。
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 中区：歌词模式整体换成 LyricsPanel（卡拉OK视图，封面/标题隐藏，
        // Apple Music 式全屏歌词）；否则使用自适应英雄区，按有无字幕自动
        // 分配封面尺寸与各层级间距。
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Crossfade(
                targetState = showLyrics && lyricsState.hasLyrics,
                label = "lyricsMode",
            ) { lyricsMode ->
                if (lyricsMode && lyricsState.lyrics != null) {
                    // LyricsPanel 的默认 280dp 高度会被这里的 fillMaxSize 约束
                    // 覆盖（后声明的 height 被外层固定约束钳制），无需改动面板。
                    LyricsPanel(
                        lyrics = lyricsState.lyrics,
                        activeIndex = lyricsState.activeIndex,
                        onLineClick = onSeekToLyric,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    PlayerHeroSection(
                        state = state,
                        lyricsState = lyricsState,
                        showLyrics = showLyrics,
                        onToggleLyrics = onToggleLyrics,
                        coverModel = coverModel,
                        censored = censored,
                    )
                }
            }

            // 模式切换提示浮层，悬于中区底缘、紧邻下方控制簇。
            modeHint?.let { hint ->
                Surface(
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp),
                ) {
                    Text(
                        hint,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // ---- 底部控制簇（不参与中区滚动，始终钉在屏幕底部）----
        // OneAsmrSeekBar 的 48dp 触控区已在 3dp 轨道上方自带约 22.5dp 视觉留白，
        // 中区底部弹性留白与之衔接，此处不再重复叠加固定大间距。
        SeekRow(
            positionMs = positionMs,
            bufferedPositionMs = bufferedPositionMs,
            durationMs = durationMs,
            isBuffering = state.isBuffering,
            canSeek = state.queueSize > 0 && state.canSeek,
            onSeek = onSeek,
            onSkip = onSkip,
        )

        Spacer(Modifier.height(4.dp))
        // Transport row: shuffle/repeat flank prev/play/next; play-pause is
        // the 64dp primary FAB-style circle.
        val (playPauseInteractionSource, playPauseScale) = rememberPressScale(0.92f)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlaybackModeButton(
                icon = Icons.Filled.Shuffle,
                label = if (state.shuffleEnabled) strings.getString(R.string.shuffle_on) else strings.getString(R.string.shuffle_off),
                active = state.shuffleEnabled,
                enabled = state.queueSize > 0,
                onClickLabel = if (state.shuffleEnabled) strings.getString(R.string.disable_shuffle) else strings.getString(R.string.enable_shuffle),
                onClick = {
                    // VM 从控制器返回实际应用的开关状态,提示与真实状态一致。
                    onToggleShuffle()?.let { next ->
                        modeHint = if (next) strings.getString(R.string.shuffle_enabled) else strings.getString(R.string.shuffle_disabled)
                        modeHintTick++
                    }
                },
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onPrev,
                enabled = state.queueSize > 0,
                modifier = Modifier.testTag("prev track"),
            ) {
                Icon(
                    Icons.Filled.SkipPrevious,
                    contentDescription = strings.getString(R.string.previous_track),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(42.dp),
                )
            }
            Box(
                Modifier
                    .size(64.dp)
                    .graphicsLayer { scaleX = playPauseScale; scaleY = playPauseScale }
                    .clip(CircleShape)
                    .background(
                        if (state.queueSize > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        },
                    )
                    .clickable(
                        interactionSource = playPauseInteractionSource,
                        indication = LocalIndication.current,
                        enabled = state.queueSize > 0,
                        onClick = onTogglePlayPause,
                    )
                    .testTag(if (state.isPlaying) "player pause" else "player play"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = strings.getString(if (state.isPlaying) R.string.pause_action else R.string.play_action),
                    tint = if (state.queueSize > 0) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    },
                    modifier = Modifier.size(32.dp),
                )
            }
            IconButton(
                onClick = onNext,
                enabled = state.queueSize > 0,
                modifier = Modifier.testTag("next track"),
            ) {
                Icon(
                    Icons.Filled.SkipNext,
                    contentDescription = strings.getString(R.string.next_track),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(42.dp),
                )
            }
            RepeatModeSelector(
                mode = state.repeatMode,
                enabled = state.queueSize > 0,
                onSelect = { selected ->
                    onSelectRepeat(selected)?.let { applied ->
                        modeHint = repeatModeLabel(applied)
                        modeHintTick++
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(16.dp))
        // Secondary actions as tonal pills (secondaryContainer, shapes.small).
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            TonalPill(
                onClick = onSpeedClick,
                modifier = Modifier.semantics { contentDescription = strings.getString(R.string.playback_speed_value, state.speed) },
            ) {
                Icon(Icons.Filled.Speed, contentDescription = null, Modifier.size(18.dp))
                Text("${state.speed}x", style = MaterialTheme.typography.labelLarge)
            }
            TonalPill(
                onClick = onSleepClick,
                active = sleepTimer.active,
                modifier = Modifier
                    .testTag("sleep timer active=${sleepTimer.active} display=${sleepTimer.display}")
                    .semantics { contentDescription = strings.getString(R.string.sleep_timer) },
            ) {
                Icon(Icons.Filled.Timer, contentDescription = null, Modifier.size(18.dp))
                if (sleepTimer.active && sleepTimer.display.isNotEmpty()) {
                    Text(sleepTimer.display, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (lyricsState.hasLyrics) {
                TonalPill(
                    onClick = onToggleLyrics,
                    active = showLyrics,
                    modifier = Modifier.semantics {
                        contentDescription = strings.getString(if (showLyrics) R.string.hide_lyrics else R.string.show_lyrics)
                    },
                ) {
                    Icon(Icons.Filled.Subtitles, contentDescription = null, Modifier.size(18.dp))
                }
            }
            TonalPill(
                onClick = onQueueClick,
                modifier = Modifier.semantics {
                    contentDescription = strings.getString(R.string.play_queue, state.queueSize)
                },
            ) {
                Icon(Icons.Filled.QueueMusic, contentDescription = null, Modifier.size(18.dp))
                Text("${state.queueSize}", style = MaterialTheme.typography.labelLarge)
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

/** 进度区订阅专用进度流，500ms 节拍只重组这一小块。 */
@Composable
private fun SeekRow(
    positionMs: StateFlow<Long>,
    bufferedPositionMs: StateFlow<Long>,
    durationMs: StateFlow<Long>,
    isBuffering: Boolean,
    canSeek: Boolean,
    onSeek: (Long) -> Unit,
    onSkip: (AudioSkip) -> Unit,
) {
    val strings = LocalResources.current
    val positionMs by positionMs.collectAsStateWithLifecycle()
    val bufferedPositionMs by bufferedPositionMs.collectAsStateWithLifecycle()
    val durationMs by durationMs.collectAsStateWithLifecycle()
    val bufferedFraction = if (durationMs > 0L) (bufferedPositionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    // Wave G: the buffered range is now painted inside the seek bar's own
    // track (see OneAsmrSeekBar), so the separate 2dp buffered bar above the
    // slider is gone — one crisp line instead of two stacked bars.
    var dragPosition by remember { mutableFloatStateOf(-1f) }
    val canSkip = canSeek && durationMs > 0L && dragPosition < 0f
    Column(Modifier.fillMaxWidth()) {
        OneAsmrSeekBar(
            value = if (dragPosition >= 0f) dragPosition else positionMs.toFloat(),
            onValueChange = { dragPosition = it },
            onValueChangeFinished = {
                if (dragPosition >= 0f) {
                    onSeek(dragPosition.toLong())
                    dragPosition = -1f
                }
            },
            valueRange = 0f..(durationMs.coerceAtLeast(1L).toFloat()),
            bufferedFraction = bufferedFraction,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("player position=$positionMs duration=$durationMs buffered=${(bufferedFraction * 100).toInt()}%")
                .semantics {
                    contentDescription = strings.getString(R.string.playback_position, formatTime(positionMs), formatTime(durationMs))
                },
        )
        // 两侧时间等宽，切换到「缓冲中」时按钮仍保持居中，方便连续点击。
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatTime(positionMs),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(
                onClick = { onSkip(AudioSkip.BACKWARD) },
                enabled = canSkip && positionMs > 0L,
            ) {
                Icon(Icons.Filled.Replay5, contentDescription = strings.getString(R.string.rewind_five), modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(16.dp))
            IconButton(
                onClick = { onSkip(AudioSkip.FORWARD) },
                enabled = canSkip && positionMs < durationMs,
            ) {
                Icon(Icons.Filled.Forward5, contentDescription = strings.getString(R.string.forward_five), modifier = Modifier.size(28.dp))
            }
            Text(
                if (isBuffering) strings.getString(R.string.buffering) else formatTime(durationMs),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 播放页中区自适应英雄区：根据当前曲目是否展示字幕槽位，协同调整封面边长与
 * 纵向弹性留白，避免原来顶对齐导致的「上方局部拥挤、下方大片空洞」或小屏下
 * 标题与字幕互相挤压的问题：
 * - 无字幕时：封面放大至内容区宽度 88%（受可用高度钳制），「曲名 + 作品信息」
 *   作为一个紧凑整体居中坐落在封面下沿与进度条轨道的视觉正中间；
 * - 有字幕（或正在加载匹配到的字幕文件）时：封面温和收拢至 75%（随屏高自适应），
 *   使「封面 → 曲名/作品信息 → 三行字幕卡片 → 进度条轨道」三段视觉间距近似等分。
 */
@Composable
private fun PlayerHeroSection(
    state: PlayerUiState,
    lyricsState: LyricsUiState,
    showLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    coverModel: Any?,
    censored: Boolean,
) {
    val hasLyrics = lyricsState.hasLyrics
    val showLyricsStrip = !showLyrics && hasLyrics
    val showLyricsLoading = lyricsState.loading && !hasLyrics
    val hasSubtitleSlot = showLyricsStrip || showLyricsLoading

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val minCoverSize = 136.dp
        val nonCoverBudget = (if (hasSubtitleSlot) 224.dp else 132.dp) * fontScale
        val maxCoverWidthFraction = if (hasSubtitleSlot) 0.75f else 0.88f
        val targetCoverSize = minOf(
            maxWidth * maxCoverWidthFraction,
            (maxHeight - nonCoverBudget).coerceAtLeast(minCoverSize),
        )
        val coverSize by animateDpAsState(
            targetValue = targetCoverSize,
            animationSpec = tween(durationMillis = 240),
            label = "playerCoverSize",
        )
        val compactScroll = maxHeight < minCoverSize + nonCoverBudget

        if (compactScroll) {
            // 分屏/极矮窗口兜底：切换为滚动布局，确保封面、曲名与字幕全部可达。
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(8.dp))
                PlayerCover(
                    size = coverSize,
                    coverModel = coverModel,
                    hasCover = !state.currentRjCode.isNullOrBlank(),
                    censored = censored,
                )
                Spacer(Modifier.height(16.dp))
                TrackInfoBlock(
                    trackTitle = state.trackTitle,
                    rjCode = state.currentRjCode,
                    workTitle = state.workTitle,
                )
                if (hasSubtitleSlot) {
                    Spacer(Modifier.height(14.dp))
                    SubtitleSlot(
                        lyricsState = lyricsState,
                        showLoading = showLyricsLoading,
                        onClick = onToggleLyrics,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        } else if (hasSubtitleSlot) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(6.dp))
                Spacer(Modifier.weight(0.5f))
                PlayerCover(
                    size = coverSize,
                    coverModel = coverModel,
                    hasCover = !state.currentRjCode.isNullOrBlank(),
                    censored = censored,
                )
                Spacer(Modifier.height(18.dp))
                Spacer(Modifier.weight(1f))
                TrackInfoBlock(
                    trackTitle = state.trackTitle,
                    rjCode = state.currentRjCode,
                    workTitle = state.workTitle,
                )
                Spacer(Modifier.height(16.dp))
                Spacer(Modifier.weight(1f))
                SubtitleSlot(
                    lyricsState = lyricsState,
                    showLoading = showLyricsLoading,
                    onClick = onToggleLyrics,
                )
                // 下方 SeekBar 触控盒在轨道上方自带约 22.5dp 留白，0.85 权重对齐三段视觉间距。
                Spacer(Modifier.weight(0.85f))
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(8.dp))
                Spacer(Modifier.weight(0.65f))
                PlayerCover(
                    size = coverSize,
                    coverModel = coverModel,
                    hasCover = !state.currentRjCode.isNullOrBlank(),
                    censored = censored,
                )
                Spacer(Modifier.height(22.dp))
                Spacer(Modifier.weight(1f))
                TrackInfoBlock(
                    trackTitle = state.trackTitle,
                    rjCode = state.currentRjCode,
                    workTitle = state.workTitle,
                )
                // 与封面→标题的 22dp 基准对称，叠加 SeekBar 轨道上方约 22.5dp 留白。
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** 当前播放曲目名 + 作品编号徽章与作品名，内部保持紧凑归组、字号层级平滑过渡。 */
@Composable
private fun TrackInfoBlock(
    trackTitle: String,
    rjCode: String?,
    workTitle: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = trackTitle,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 20.sp,
                lineHeight = 26.sp,
            ),
            textAlign = TextAlign.Center,
            minLines = 1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val hasRj = !rjCode.isNullOrBlank()
        // 未刮削作品的标题常直接等于 RJ 号，避免重复渲染「RJxxxxxx · RJxxxxxx」。
        val distinctWorkTitle = workTitle.takeIf {
            it.isNotBlank() && !it.equals(rjCode, ignoreCase = true)
        }
        if (hasRj || distinctWorkTitle != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (hasRj) {
                    Surface(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = rjCode!!,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (distinctWorkTitle != null) {
                        Spacer(Modifier.width(8.dp))
                    }
                }
                if (distinctWorkTitle != null) {
                    Text(
                        text = distinctWorkTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubtitleSlot(
    lyricsState: LyricsUiState,
    showLoading: Boolean,
    onClick: () -> Unit,
) {
    val strings = LocalResources.current
    if (showLoading) {
        // 与三行字幕卡片等高占位，避免异步读取字幕完成瞬间中区元素跳动。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LyricsStripLine(text = null, active = false)
            LyricsStripLine(text = strings.getString(R.string.loading_lyrics), active = false, placeholder = true)
            LyricsStripLine(text = null, active = false)
        }
    } else {
        LyricsStrip(lyricsState = lyricsState, onClick = onClick)
    }
}

/**
 * 三行实时歌词卡片：上一句 / 当前句 / 下一句。当前播放行越界或为负时回落到
 * 第一行；首尾缺少的句子以空行占位，确保当前句始终位于中间，且半透明圆角卡片
 * 外框恒定锚定上下视觉边界（首尾空行不会再造成间距忽大忽小）。行切换仅在卡片
 * 内部做 Crossfade，整卡可点击进入全屏歌词模式；clickable 合并子节点语义，
 * 因此 "lyrics strip" 节点上同时带三行文本。
 */
@Composable
private fun LyricsStrip(
    lyricsState: LyricsUiState,
    onClick: () -> Unit,
) {
    val strings = LocalResources.current
    val lyrics = lyricsState.lyrics ?: return
    if (lyrics.lines.isEmpty()) return
    val lineIndex = if (lyricsState.activeIndex in lyrics.lines.indices) {
        lyricsState.activeIndex
    } else {
        0
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .semantics { contentDescription = strings.getString(R.string.lyrics) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Crossfade(
            targetState = lineIndex,
            label = "lyricsStripLine",
            modifier = Modifier.fillMaxWidth(),
        ) { index ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LyricsStripLine(
                    text = lyrics.lines.getOrNull(index - 1)?.text,
                    active = false,
                )
                LyricsStripLine(
                    text = lyrics.lines.getOrNull(index)?.text,
                    active = true,
                )
                LyricsStripLine(
                    text = lyrics.lines.getOrNull(index + 1)?.text,
                    active = false,
                )
            }
        }
    }
}

@Composable
private fun LyricsStripLine(
    text: String?,
    active: Boolean,
    placeholder: Boolean = false,
) {
    Text(
        text = text?.ifEmpty { "♪" } ?: "",
        style = if (active || placeholder) {
            MaterialTheme.typography.titleMedium
        } else {
            MaterialTheme.typography.bodyMedium
        },
        color = when {
            active -> MaterialTheme.colorScheme.primary
            placeholder -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
        },
        textAlign = TextAlign.Center,
        minLines = 1,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Wave D hero cover: centered 1:1 square of adaptive [size], [MaterialTheme.shapes.large]
 * on a 28dp elevation shadow — it shares the backdrop's resolved model (Coil
 * caches the second decode), so no second CoverStore query runs here.
 *
 * 封面是纯展示元素：早前那颗「旋转封面」角标按钮已随功能一并删除，现在封面
 * 不接受点击，也不做任何动画（旋转会让封面刮削后重新解码时的取景变得难以预期）。
 */
@Composable
private fun PlayerCover(
    size: Dp,
    coverModel: Any?,
    hasCover: Boolean,
    censored: Boolean,
) {
    val shape = MaterialTheme.shapes.large
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        if (!hasCover) {
            // No current item (e.g. the session was cleared after a playback
            // error) — render the placeholder surface, never a blank-rjCode
            // CoverStore call (it requires a non-blank code).
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        } else if (censored) {
            // 安全模式:敏感作品的 hero 封面换毛玻璃(布局/尺寸与真封面一致)。
            FrostedCensoredCover(
                model = coverModel,
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(28.dp, shape)
                    .clip(shape),
            )
        } else {
            AsyncImage(
                model = coverModel,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(28.dp, shape)
                    .clip(shape),
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceVariant),
                error = ColorPainter(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
    }
}

/** Tonal pill for the secondary action row (speed / sleep / lyrics / queue). */
@Composable
private fun TonalPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        color = if (active) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        contentColor = if (active) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        shape = MaterialTheme.shapes.small,
        modifier = modifier,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

@Composable
private fun SleepTimerDialog(
    state: SleepTimerUiState,
    onPreset: (Long) -> Unit,
    onEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalResources.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.getString(R.string.sleep_timer)) },
        text = {
            Column {
                if (state.active) {
                    Text(
                        strings.getString(R.string.timer_remaining, state.display),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = onCancelTimer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(strings.getString(R.string.cancel_timer), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                    }
                    HorizontalDivider()
                }
                SleepTimerPresets.MINUTES.forEach { minutes ->
                    TextButton(
                        onClick = { onPreset(SleepTimerPresets.minutesToMs(minutes)) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            SleepTimerPresets.labelFor(minutes),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Start,
                        )
                    }
                }
                TextButton(
                    onClick = onEndOfTrack,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        SleepTimerPresets.END_OF_TRACK_LABEL,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Start,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(strings.getString(R.string.close)) } },
    )
}

@Composable
private fun QueuePanelSheet(
    queuePanel: QueuePanelUiState,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onSeek: (Int) -> Unit,
) {
    val strings = LocalResources.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("queue panel items=${queuePanel.items.size} current=${queuePanel.currentIndex}"),
    ) {
        Text(
            strings.getString(R.string.play_queue, queuePanel.items.size),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        queuePanel.items.forEach { item ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .clip(MaterialTheme.shapes.small)
                    // Wave D tonal language: the current row reads as a tonal
                    // pill instead of only a colored "▶".
                    .background(
                        if (item.isCurrent) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            Color.Transparent
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (item.isCurrent) "▶" else "${item.index + 1}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (item.isCurrent) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .width(28.dp),
                )
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { onSeek(item.index) }
                        .testTag("queue item ${item.index} current=${item.isCurrent}")
                        .semantics { selected = item.isCurrent },
                ) {
                    Text(
                        item.trackTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (item.isCurrent) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            Color.Unspecified
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        item.workTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val actionTint = MaterialTheme.colorScheme.onSurfaceVariant
                IconButton(
                    onClick = { onMove(item.index, item.index - 1) },
                    enabled = item.index > 0,
                    modifier = Modifier.semantics { contentDescription = strings.getString(R.string.move_up, item.index + 1) },
                ) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null, tint = actionTint)
                }
                IconButton(
                    onClick = { onMove(item.index, item.index + 1) },
                    enabled = item.index < queuePanel.items.lastIndex,
                    modifier = Modifier.semantics { contentDescription = strings.getString(R.string.move_down, item.index + 1) },
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = actionTint)
                }
                IconButton(
                    onClick = { onRemove(item.index) },
                    modifier = Modifier.semantics { contentDescription = strings.getString(R.string.queue_remove, item.index + 1) },
                ) {
                    Icon(Icons.Filled.Clear, contentDescription = null, tint = actionTint)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** "m:ss" / "h:mm:ss" (sleep-timer formatting is already unit-tested). */
private fun formatTime(ms: Long): String = com.oneasmr.app.player.SleepTimerController.formatCountdown(ms)
