package com.oneasmr.app.player

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ConnectionResult
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.oneasmr.app.AppLanguage
import com.oneasmr.app.MainActivity
import com.oneasmr.app.R
import com.oneasmr.app.appString
import com.oneasmr.app.data.local.KeySpec
import com.oneasmr.app.data.local.ListeningSessionDao
import com.oneasmr.app.data.local.PlaybackStateDao
import com.oneasmr.app.data.local.ProgressState
import com.oneasmr.app.data.local.Review
import com.oneasmr.app.data.local.ReviewDao
import com.oneasmr.app.data.local.WorkDao
import com.oneasmr.app.data.local.settings.PersistedQueue
import com.oneasmr.app.data.local.settings.QueueStore
import com.oneasmr.app.data.local.settings.SettingsStore
import com.oneasmr.app.data.stats.ListeningBackupRepository
import com.oneasmr.app.domain.player.AudioRepeatMode
import com.oneasmr.app.domain.player.FairDeckShuffle
import com.oneasmr.app.domain.player.PlayQueueItem
import com.oneasmr.app.domain.player.PlaybackSpeed
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Playback core (plan Task 17): the app's single [MediaSessionService].
 *
 * - Owns the Hilt-injected ExoPlayer SINGLETON (never inside an Activity —
 *   plan must-not). The player survives service restarts in-process, which is
 *   what enables media-button playback resumption after `stopService`.
 * - Media notification: Media3 default provider + the app's custom action
 *   buttons — 睡眠定时 (sleep-timer countdown display; Task 19 fills the real
 *   timer via [SleepTimerController.onExpired]) and 标记进度 (six-state
 *   toggle through [ProgressStateCycle]). NO "收藏" action — favorites are
 *   explicitly out of scope (plan must-not). Artwork: the session bitmap
 *   loader ([CoverArtBitmapLoader]) resolves the oneasmr-cover: artworkUri
 *   every item carries — scraped work cover, or the default lock placeholder
 *   when the safe-mode decision (encoded at build time) says censored.
 * - Audio focus / noisy / wake mode are configured on the player in
 *   [PlayerModule]; Bluetooth media buttons reach the session through the
 *   manifest MediaButtonReceiver (API 26-32) and the platform session
 *   (API 33+).
 * - Playback resumption (Android 13+): [SessionCallback.onPlaybackResumption]
 *   returns the last queue so a headset/media-button play request with an
 *   empty playlist restarts it. (Cross-process queue persistence is Task 18;
 *   this service keeps an in-process snapshot.)
 * - Task 18 (queue/repeat/shuffle/speed): the service is the SINGLE source
 *   of truth for the session state. Every queue/mode change is persisted to
 *   [QueueStore] (DataStore) via [Player.Listener] callbacks; on cold start
 *   [restoreSession] rebuilds the queue structure + repeat/shuffle/speed.
 *   POSITION restore is Task 19's playback_state table — this task restores
 *   with start position 0 (see [restoreSession] seam comment). Speed changes
 *   go through `player.setPlaybackSpeed` ONLY — the player/session are never
 *   rebuilt (plan must-not); identity logging under "PlaybackService" is the
 *   QA evidence channel (same player/session hash across speed steps).
 * - Foreground service: Media3's [MediaNotificationManager] handles
 *   startForeground for media sessions automatically (see
 *   MediaSessionService.onUpdateNotification default impl); the manifest
 *   declares FOREGROUND_SERVICE_MEDIA_PLAYBACK + foregroundServiceType.
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject
    lateinit var player: ExoPlayer

    @Inject
    lateinit var reviewDao: ReviewDao

    @Inject
    lateinit var queueStore: QueueStore

    @Inject
    lateinit var playbackStateDao: PlaybackStateDao

    @Inject
    lateinit var listeningSessionDao: ListeningSessionDao

    @Inject
    lateinit var listeningBackup: ListeningBackupRepository

    @Inject
    lateinit var resumePositionResolver: ResumePositionResolver

    @Inject
    lateinit var workDao: WorkDao

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var coverArtLoader: CoverArtBitmapLoader

    private lateinit var notificationProvider: DefaultMediaNotificationProvider
    private var mediaSession: MediaSession? = null
    private lateinit var serviceScope: CoroutineScope
    private lateinit var sleepTimer: SleepTimerController

    /** Task 19: debounced per-trackKey position writer (5s cadence + pause flush). */
    private lateinit var progressWriter: PlaybackProgressWriter

    /** Actual-playing intervals for the local statistics page (pause/seek safe). */
    private lateinit var listeningStatsRecorder: ListeningStatsRecorder

    /** Debug-only sleep-timer hook (see [registerDebugSleepTimerHook]); null on release. */
    private var sleepTimerDebugReceiver: BroadcastReceiver? = null

    /** Last queue snapshot for Android 13+ playback resumption. */
    private var lastQueue: List<MediaItem> = emptyList()
    private var lastStartIndex: Int = 0

    /**
     * Task 22 attached-video page: the audio context saved when the video
     * enters the SHARED session player. Playing the video through the same
     * MediaSession/ExoPlayer singleton (plan-recommended choice — the
     * background audio policy of Task 17 stays on the single managed player:
     * audio focus, noisy handling, wake mode, foreground service/notification)
     * means the audio timeline must be saved before the video item replaces
     * it and restored verbatim on exit — "返回音频队列时恢复音频上下文".
     *
     * The video timeline replaces (never merges into) the audio queue. Its
     * repeat mode is the video page's OWN persisted setting (顺序 / 列表循环 /
     * 单集循环 / 播完暂停), not the audio queue preference: [captureSession] and the
     * repeat/shuffle listeners all skip QueueStore persistence while
     * [videoMode] is active, so a force-stop mid-video still cold-restores the
     * AUDIO queue and the AUDIO modes.
     */
    private data class SavedAudioContext(
        val items: List<MediaItem>,
        val startIndex: Int,
        val startPositionMs: Long,
        val playWhenReady: Boolean,
        val speed: Float,
        val repeatMode: Int,
        val pauseAtEnd: Boolean,
        val shuffleEnabled: Boolean,
    )

    private var savedAudioContext: SavedAudioContext? = null
    private var videoMode: Boolean = false
    private var contentSafetyJob: Job? = null
    private var updatingContentSafety: Boolean = false

    override fun onCreate() {
        super.onCreate()
        serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        sleepTimer = SleepTimerController(
            scope = serviceScope,
            onExpired = ::onSleepTimerExpired,
        )
        progressWriter = PlaybackProgressWriter(
            dao = playbackStateDao,
            scope = serviceScope,
            positionProvider = ::positionSample,
        ).apply { start() }
        listeningStatsRecorder = ListeningStatsRecorder(
            dao = listeningSessionDao,
            scope = serviceScope,
            onCheckpoint = listeningBackup::requestSave,
        ).apply { start(::listeningStatsSnapshot) }
        registerDebugSleepTimerHook()
        configureNotifications()

        mediaSession = MediaSession.Builder(this, player)
            .setCallback(SessionCallback())
            .setBitmapLoader(coverArtLoader)
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .setMediaButtonPreferences(mediaButtonPreferences(null))
            .build()

        Log.i(TAG, "onCreate: player@${System.identityHashCode(player)} session@${System.identityHashCode(mediaSession)}")
        player.addListener(queueSnapshotListener)
        // Re-render the notification on every sleep-timer tick (countdown label)
        // AND broadcast the state so the player screen's picker stays live.
        serviceScope.launch {
            sleepTimer.state.collect {
                updateButtonLabels()
                broadcastSleepTimerState()
            }
        }
        // 即使播放页已退出，设置切换仍必须刷新通知栏的封面与曲名。
        serviceScope.launch {
            settingsStore.contentSafety.distinctUntilChanged().collect {
                refreshSessionContentSafety()
            }
        }
        serviceScope.launch {
            AppLanguage.locale.drop(1).collect {
                configureNotifications()
                updateButtonLabels()
                broadcastSleepTimerState()
                refreshSessionContentSafety()
            }
        }
        restoreSession()
    }

    private fun configureNotifications() {
        val context = AppLanguage.localizedContext(this)
        val manager = getSystemService(NotificationManager::class.java)
        // Reuse the existing channel so the listener's notification settings survive.
        manager?.getNotificationChannel(NOTIFICATION_CHANNEL_ID)?.let { channel ->
            val localizedName = context.getString(R.string.playback_channel_name)
            if (channel.name != localizedName) {
                channel.name = localizedName
                manager.createNotificationChannel(channel)
            }
        }
        notificationProvider = DefaultMediaNotificationProvider.Builder(context)
            .setChannelId(NOTIFICATION_CHANNEL_ID)
            .setChannelName(R.string.playback_channel_name)
            .build()
        setMediaNotificationProvider(notificationProvider)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = player
        if (!player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        player.removeListener(queueSnapshotListener)
        sleepTimer.cancel()
        progressWriter.stop()
        listeningStatsRecorder.stop()
        listeningBackup.requestSave()
        unregisterDebugSleepTimerHook()
        serviceScope.cancel()
        mediaSession?.run { release() }
        mediaSession = null
        super.onDestroy()
    }

    // ---------------------------------------------------------------------
    // Task 22 attached-video mode (shared session player)
    // ---------------------------------------------------------------------

    /**
     * VIDEO_ENTER handler: snapshot the current audio session BEFORE the
     * video page replaces the timeline with the single video item. Called by
     * the video page's controller right before its setMediaItems, so the
     * restore point is always the exact pre-video state.
     */
    private fun saveAudioContext() {
        videoMode = true
        if (player.mediaItemCount == 0) {
            Log.i(TAG, "video enter: empty session — nothing to save")
            return
        }
        savedAudioContext = SavedAudioContext(
            items = lastQueue,
            startIndex = player.currentMediaItemIndex,
            startPositionMs = player.currentPosition,
            playWhenReady = player.playWhenReady,
            speed = player.playbackParameters.speed,
            repeatMode = player.repeatMode,
            pauseAtEnd = player.pauseAtEndOfMediaItems,
            shuffleEnabled = player.shuffleModeEnabled,
        )
        Log.i(
            TAG,
            "video enter: audio context saved (${savedAudioContext!!.items.size} items at " +
                "index ${savedAudioContext!!.startIndex}, pos=${savedAudioContext!!.startPositionMs}ms, " +
                "playing=${savedAudioContext!!.playWhenReady}, speed=${savedAudioContext!!.speed})",
        )
    }

    /**
     * VIDEO_EXIT handler: restore the pre-video audio context verbatim
     * (queue, index, position, speed, repeat/shuffle, playWhenReady) so the
     * user returns to the exact audio state — "返回音频队列时恢复音频上下文".
     * The video's final position is flushed FIRST (Task 19 rules: last-write-
     * wins on the video trackKey, same >95%/<3% resume policy on reopen).
     * With no saved context (video entered from an empty session) this is a
     * clean exit: pause + clear, mirroring the mini-bar swipe dismiss.
     */
    private fun exitVideoMode() {
        val saved = savedAudioContext
        videoMode = false
        savedAudioContext = null
        // 音频可能正停在「播完暂停」档(见 AudioRepeatMode):退出视频必须把
        // 这个 player 级开关还原成进入前的值,否则视频留下的 false 会静默把
        // 用户选的第 4 档降级成顺序播放。
        player.pauseAtEndOfMediaItems = saved?.pauseAtEnd ?: false
        serviceScope.launch {
            progressWriter.flush()
            if (saved == null) {
                Log.i(TAG, "video exit: no saved audio context — pausing and clearing")
                player.pause()
                player.clearMediaItems()
                return@launch
            }
            player.setPlaybackSpeed(saved.speed)
            player.repeatMode = saved.repeatMode
            player.shuffleModeEnabled = saved.shuffleEnabled
            player.setMediaItems(saved.items, saved.startIndex, saved.startPositionMs)
            // prepare() also clears a lingering ERROR state from a failed
            // video item (setMediaItems alone leaves the session in ERROR).
            player.prepare()
            player.playWhenReady = saved.playWhenReady
            Log.i(
                TAG,
                "video exit: audio context restored (${saved.items.size} items at index " +
                    "${saved.startIndex}, pos=${saved.startPositionMs}ms, playing=${saved.playWhenReady})",
            )
        }
    }

    /**
     * VIDEO_LEAVE_PLAYING handler (单档页面退出但继续播放): ends the video
     * interruption WITHOUT rolling the audio context back — the item keeps
     * playing as an ordinary session item, so the mini player pill, the
     * notification, the lockscreen controls and the Task 19 position memory
     * all work on it unchanged.
     *
     * Clearing [videoMode] here is required, not cosmetic: the flag means
     * "an attached-video page owns the session" and while set it suppresses
     * queue persistence for EVERY timeline — leaving it on would silently
     * stop persisting whatever the user plays next. The dropped
     * [savedAudioContext] is unreachable anyway (only VIDEO_EXIT reads it,
     * and every VIDEO_ENTER overwrites it), and the user just chose the
     * playing item over the pre-video audio queue.
     */
    private fun leaveVideoModePlaying() {
        val dropped = savedAudioContext?.items?.size ?: 0
        // 队列不回滚,当前条目**仍然是视频条目** —— 它的结束策略必须留着,
        // 这里以前把 pauseAtEndOfMediaItems 还原成音频值(默认 false),于是
        // 单条视频时间线掉回音频档位:音频若是「单曲循环/列表循环」,这一集
        // 播完就会立刻从头再播(用户实测:设了播完暂停却单曲循环)。
        // 音频档位不会丢:音频队列真正接管时间线时由 PlayerViewModel 的
        // applyLaunch 按 QueueStore 重新落地,回滚路径则由 exitVideoMode 还原。
        videoMode = false
        savedAudioContext = null
        serviceScope.launch { progressWriter.flush() }
        Log.i(TAG, "video leave-playing: video mode off, video end policy kept (audio context dropped: $dropped items)")
    }

    // ---------------------------------------------------------------------
    // Notification custom actions
    // ---------------------------------------------------------------------

    private fun mediaButtonPreferences(progress: ProgressState?): List<CommandButton> = listOf(
        CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setSessionCommand(SessionCommand(ACTION_SLEEP_TIMER, Bundle.EMPTY))
            .setDisplayName(sleepTimerButtonLabel())
            .setCustomIconResId(R.drawable.ic_sleep_timer)
            .build(),
        CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_PROGRESS, Bundle.EMPTY))
            .setDisplayName(progressButtonLabel(progress))
            .setCustomIconResId(R.drawable.ic_progress)
            .build(),
    )

    /** Countdown display while active, idle label otherwise. */
    private fun sleepTimerButtonLabel(): String =
        if (sleepTimer.state.value.active) appString(R.string.sleep_active, sleepTimer.state.value.display) else appString(R.string.player_action_sleep_timer)

    /** "标记进度：收听中" for the current work; plain label when idle. */
    private fun progressButtonLabel(progress: ProgressState?): String = progress?.let {
        appString(R.string.player_action_progress_fmt, progressLabel(it))
    } ?: appString(R.string.player_action_progress)

    /**
     * Rebuilds both custom buttons with current labels and re-renders.
     * The progress label reads the review row for the CURRENT work (from the
     * current media item's trackKey) — a DAO read on the service scope.
     */
    private fun updateButtonLabels() {
        val session = mediaSession ?: return
        val trackKey = session.player.currentMediaItem?.mediaId
        val parts = trackKey?.let { KeySpec.parseTrackKey(it) }
        val workId = parts?.let { KeySpec.workId(it.sourceScope, it.rjCode) }
        if (workId == null) {
            applyButtonLabels(null)
            return
        }
        serviceScope.launch {
            applyButtonLabels(reviewDao.getByWorkId(workId)?.progress)
        }
    }

    private fun applyButtonLabels(progress: ProgressState?) {
        val session = mediaSession ?: return
        session.setMediaButtonPreferences(mediaButtonPreferences(progress))
        triggerNotificationUpdate()
    }

    /**
     * Task 19 seam: real fade-out stop lands there; inert (logged) today.
     */
    private fun onSleepTimerExpired() {
        Log.i(TAG, "sleep timer expired — fading out ~1s then pausing and releasing")
        serviceScope.launch {
            val initial = player.volume
            for (step in FADE_STEPS downTo 1) {
                player.volume = initial * step / FADE_STEPS
                Log.i(TAG, "sleep fade: volume=${player.volume} (step $step/$FADE_STEPS)")
                delay(FADE_STEP_MS)
            }
            player.volume = 0f
            // Final position write BEFORE stopping (last-write-wins must hold).
            progressWriter.flush()
            player.pause()
            Log.i(TAG, "sleep timer: paused after fade, stopping foreground service (released)")
            stopSelf()
        }
    }

    /**
     * "播完当前曲" trigger: the player side detects the current track end
     * (media-item transition with a real advance, or STATE_ENDED at queue
     * end) and expires the timer through the same seam as a countdown.
     */
    private fun checkEndOfTrackTimer() {
        if (!sleepTimer.state.value.active) return
        if (sleepTimer.state.value.mode != SleepTimerMode.END_OF_TRACK) return
        Log.i(TAG, "sleep timer END_OF_TRACK: current track finished — expiring")
        sleepTimer.expireNow()
    }

    /** Snapshot for the position writer: mediaId IS the normative trackKey. */
    private fun positionSample(): PlaybackProgressWriter.Sample {
        val key = player.currentMediaItem?.mediaId
        val duration = player.duration
        return if (duration > 0L) {
            PlaybackProgressWriter.Sample(key, player.currentPosition.coerceIn(0L, duration), duration)
        } else {
            PlaybackProgressWriter.Sample(key, 0L, 0L)
        }
    }

    /** Lightweight metadata + actual-playing snapshot for listening statistics. */
    private fun listeningStatsSnapshot(): ListeningStatsRecorder.Snapshot {
        val item = player.currentMediaItem
        return ListeningStatsRecorder.Snapshot(
            trackKey = item?.mediaId,
            trackTitle = item?.mediaMetadata?.title?.toString().orEmpty(),
            workTitle = item?.mediaMetadata?.artist?.toString().orEmpty(),
            isPlaying = player.isPlaying,
        )
    }

    /**
     * Serializes the sleep-timer state (same extras for the ACTION_SLEEP_TIMER_STATE
     * query result AND the app-local broadcast), so the player screen's picker
     * can render "睡眠 14:59" live without polling.
     */
    private fun sleepTimerStateBundle(): Bundle {
        val s = sleepTimer.state.value
        return Bundle().apply {
            putBoolean(EXTRA_SLEEP_TIMER_ACTIVE, s.active)
            putString(EXTRA_SLEEP_TIMER_MODE, s.mode.name)
            putLong(EXTRA_SLEEP_TIMER_REMAINING_MS, s.remainingMs)
            putString(EXTRA_SLEEP_TIMER_DISPLAY, if (s.active) s.display else "")
        }
    }

    /** App-local state push (explicit package: same app only). */
    private fun broadcastSleepTimerState() {
        sendBroadcast(
            Intent(ACTION_SLEEP_TIMER_STATE)
                .setPackage(packageName)
                .putExtras(sleepTimerStateBundle()),
        )
    }

    /**
     * Debug/test hook (plan Task 19 mandates: "可通过测试参数设置任意秒数"):
     * a dynamic broadcast receiver `oneasmr.debug.sleep_timer` with an extra
     * `sleep_timer_seconds` starts the countdown for ANY duration (e.g. 30s)
     * so QA never waits 15 minutes. Registered ONLY on debuggable builds;
     * the receiver's only power is starting/cancelling a sleep timer, so the
     * exported registration is acceptable (documented).
     */
    private fun registerDebugSleepTimerHook() {
        val debuggable = applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (!debuggable) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val seconds = intent.getLongExtra(EXTRA_SLEEP_TIMER_SECONDS, -1L)
                if (seconds > 0L) {
                    sleepTimer.start(seconds * 1000L)
                    Log.i(TAG, "debug hook: sleep timer started for ${seconds}s")
                } else if (seconds == 0L) {
                    sleepTimer.cancel()
                    Log.i(TAG, "debug hook: sleep timer cancelled")
                }
                updateButtonLabels()
            }
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(ACTION_DEBUG_SLEEP_TIMER),
            ContextCompat.RECEIVER_EXPORTED,
        )
        sleepTimerDebugReceiver = receiver
    }

    private fun unregisterDebugSleepTimerHook() {
        sleepTimerDebugReceiver?.let { runCatching { unregisterReceiver(it) } }
        sleepTimerDebugReceiver = null
    }

    /**
     * Six-state progress toggle for the CURRENT work (from the current
     * media item's trackKey, via [KeySpec]). Preserves rating/review text;
     * writes through [ReviewDao] so the detail page sees it live.
     */
    private fun toggleProgress() {
        val session = mediaSession ?: return
        val trackKey = session.player.currentMediaItem?.mediaId
        val parts = trackKey?.let { KeySpec.parseTrackKey(it) }
        if (parts == null) {
            Log.w(TAG, "progress toggle: no current trackKey (mediaId=$trackKey)")
            return
        }
        val workId = KeySpec.workId(parts.sourceScope, parts.rjCode)
        serviceScope.launch {
            val existing = reviewDao.getByWorkId(workId)
            val next = ProgressStateCycle.next(existing?.progress ?: ProgressState.none)
            reviewDao.upsert(
                Review(
                    workId = workId,
                    rating = existing?.rating,
                    reviewText = existing?.reviewText,
                    progress = next,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            Log.i(TAG, "progress toggled: $workId -> $next")
            updateButtonLabels()
        }
    }

    // ---------------------------------------------------------------------
    // Queue snapshot + session persistence (Task 18)
    // ---------------------------------------------------------------------

    private val queueSnapshotListener = object : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (!updatingContentSafety) {
                captureSession()
                refreshSessionContentSafety()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            listeningStatsRecorder.onPlaybackChanged(listeningStatsSnapshot())
            captureSession()
            // The progress button label shows the CURRENT work's six-state
            // progress — refresh it whenever the item changes (a fresh
            // service start has no item yet, so labels start idle).
            updateButtonLabels()
            // "播完当前曲": a real advance (not a repeat-one replay) means the
            // previous track finished. Repeat-one replays are excluded — the
            // track "never ends" while looping.
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                checkEndOfTrackTimer()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                // Queue end (repeat off): flush the final position AND expire
                // an END_OF_TRACK timer — the current track just finished.
                serviceScope.launch { progressWriter.flush() }
                checkEndOfTrackTimer()
            }
        }

        /**
         * Failure path (plan QA: work folder deleted mid-play -> toast + stop,
         * no ANR): a fatal source error stops playback. We clear the session
         * queue (persists the cleared queue via [captureSession], removes the
         * notification) and stop the service; the UI side (SessionConnection
         * controller listener) shows the toast from the same error event.
         * The clear is posted on the service scope — never blocking the main
         * thread inside a listener callback.
         *
         * Task 22 exception: when the failing item is the attached VIDEO and
         * an audio context was saved, restore that context instead of
         * clearing+stopping — the video page surfaces "无法播放" (plan QA:
         * message, no crash) while the audio session survives intact.
         */
        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "player error: ${error.errorCodeName}: ${error.message}")
            listeningStatsRecorder.onPlaybackChanged(listeningStatsSnapshot().copy(isPlaying = false))
            lastQueue = emptyList()
            if (videoMode && savedAudioContext != null) {
                Log.w(TAG, "video playback error — restoring saved audio context")
                // The restore supersedes the transient ERROR state within one
                // main-thread tick, so MediaController listeners can MISS the
                // error event entirely (coalesced into the restore). Surface
                // the failure through an explicit app-local broadcast — the
                // same pattern as the sleep-timer state push.
                sendBroadcast(
                    Intent(ACTION_VIDEO_PLAYBACK_FAILED)
                        .setPackage(packageName)
                        .putExtra(EXTRA_VIDEO_FAILED_MESSAGE, error.message ?: error.errorCodeName),
                )
                exitVideoMode()
                return
            }
            serviceScope.launch {
                if (player.mediaItemCount > 0) {
                    player.clearMediaItems()
                    progressWriter.flush()
                }
                sleepTimer.cancel()
                updateButtonLabels()
                Log.i(TAG, "playback error handled: queue cleared, service stopping")
                stopSelf()
            }
        }

        /**
         * Task 19 must-not: the sleep timer must never outlive manual
         * control. ANY pause/stop (notification, media button, audio-focus
         * loss, noisy) flushes the position and cancels the countdown — a
         * late auto-stop is impossible. The fade-out's own pause is exempt:
         * by then the timer already reset itself (see [SleepTimerController.expire]).
         */
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            listeningStatsRecorder.onPlaybackChanged(listeningStatsSnapshot())
            if (!isPlaying) {
                serviceScope.launch { progressWriter.flush() }
                sleepTimer.cancel()
                updateButtonLabels()
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            // 视频模式借用同一会话:此时 repeat 属于视频页自己的设置(单独
            // 持久化在 SettingsStore),绝不能写回音频的 QueueStore —— 与
            // captureSession 的 videoMode 跳过对称。退出时 videoMode 已复位,
            // 快照还原的音频模式会在那里正常落盘。
            if (videoMode) {
                Log.i(TAG, "repeat mode -> ${repeatMode.toRepeatMode()} (video mode: audio pref untouched)")
                return
            }
            // 「播完暂停」是 player 级的独立开关,与 media3 的 repeat 值正交。
            // 外部(通知栏/耳机键/系统)把档位切到 ALL/ONE 时两套语义不能同时
            // 生效,这里主动清掉开关;OFF 档则保留它,合并成第 4 档落盘。
            if (repeatMode != Player.REPEAT_MODE_OFF && player.pauseAtEndOfMediaItems) {
                player.pauseAtEndOfMediaItems = false
            }
            val merged = AudioRepeatMode.of(repeatMode.toRepeatMode(), player.pauseAtEndOfMediaItems)
            serviceScope.launch { queueStore.setRepeatMode(merged) }
            Log.i(TAG, "repeat mode -> $merged")
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            // Fair-deck first cycle: hand the player OUR seeded permutation
            // (no-repeat-until-exhausted; FairDeckShuffleTest locks the
            // property). When the order is exhausted mid-playback ExoPlayer
            // generates a fresh permutation from the seed — still fair.
            if (shuffleModeEnabled) {
                applyFairShuffleOrder()
                // Enabled at queue end: restart the walk from the deck's first
                // item so the next play runs the WHOLE order instead of the
                // remainder (repeat OFF stops at order end either way).
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekToDefaultPosition()
                    Log.i(TAG, "shuffle enabled at queue end: deck restarted")
                }
            }
            // 同 repeat:视频模式强制 shuffle off,这不是音频偏好,不落盘。
            if (videoMode) {
                Log.i(TAG, "shuffle -> $shuffleModeEnabled (video mode: audio pref untouched)")
                return
            }
            serviceScope.launch { queueStore.setShuffleEnabled(shuffleModeEnabled) }
            Log.i(TAG, "shuffle -> $shuffleModeEnabled")
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            val speed = playbackParameters.speed
            val pitch = playbackParameters.pitch
            // 超过 MAX 的速度只可能来自视频页「长按 3x 加速」这个瞬时态:
            // 它必须随松手消失,绝不落盘 —— 否则异常退出后下次冷启动会以
            // 3x 恢复,而倍速选择器里根本没有这一档。
            if (speed <= PlaybackSpeed.MAX) {
                serviceScope.launch { queueStore.setSpeed(speed) }
            }
            // Identity evidence: same player/session hash on every step proves
            // the speed change never rebuilds the player (plan must-not);
            // pitch=1.0 proves the Sonic pitch-preserving path stayed on.
            Log.i(
                TAG,
                "speed -> ${speed}x pitch=$pitch player@${System.identityHashCode(player)} " +
                    "session@${System.identityHashCode(mediaSession)} (no rebuild)",
            )
        }
    }

    /**
     * Android 13+ resumption snapshot rule (final-wave finding F3): an EMPTY
     * timeline means the queue was cleared (swipe-dismiss / video-exit) — the
     * snapshot must be empty too, so [SessionCallback.onPlaybackResumption]
     * fails cleanly instead of restarting the stale queue. Non-empty
     * timelines are captured verbatim with their start index.
     */
    internal data class ResumptionSnapshot(
        val items: List<MediaItem>,
        val startIndex: Int,
    ) {
        companion object {
            fun fromTimeline(items: List<MediaItem>, startIndex: Int): ResumptionSnapshot =
                if (items.isEmpty()) ResumptionSnapshot(emptyList(), 0)
                else ResumptionSnapshot(items, startIndex)
        }
    }

    /** Snapshot of the CURRENT timeline: fills [lastQueue] (Android 13+ resumption) and persists the session. */
    private fun captureSession() {
        val session = mediaSession ?: return
        val timeline = session.player.currentTimeline
        val mediaItems = mutableListOf<MediaItem>()
        val playQueueItems = mutableListOf<PlayQueueItem>()
        for (i in 0 until timeline.windowCount) {
            val window = Timeline.Window()
            timeline.getWindow(i, window)
            val mediaItem = window.mediaItem ?: continue
            mediaItems += mediaItem
            // mediaId IS the normative trackKey "{scope}:{rjCode}:{index}".
            val parts = KeySpec.parseTrackKey(mediaItem.mediaId)
            if (parts != null) {
                playQueueItems += PlayQueueItem(
                    sourceScope = parts.sourceScope,
                    rjCode = parts.rjCode,
                    trackIndex = parts.trackIndex,
                    trackTitle = mediaItem.originalTrackTitle().orEmpty(),
                    workTitle = mediaItem.mediaMetadata.artist?.toString() ?: "",
                    uri = mediaItem.localConfiguration?.uri?.toString() ?: "",
                )
            }
        }
        val snapshot = ResumptionSnapshot.fromTimeline(mediaItems, session.player.currentMediaItemIndex)
        lastQueue = snapshot.items
        lastStartIndex = snapshot.startIndex
        if (mediaItems.isEmpty()) {
            Log.i(TAG, "queue snapshot cleared (empty timeline)")
        } else {
            Log.i(TAG, "queue snapshot: ${mediaItems.size} items, start index $lastStartIndex")
        }
        // Task 22: while the attached-video page owns the session, never
        // overwrite the persisted AUDIO queue — a force-stop mid-video must
        // cold-restore the audio context, not the video item.
        if (videoMode) {
            Log.i(TAG, "queue snapshot skipped (video mode)")
            return
        }
        // 单档(散音视频)会话同样是瞬态的:PersistedQueue 只存 trackKey/uri,
        // 单档缩略图(thumbSource)与现场解析出的 document uri 不在模型里 ——
        // 写进去只会在冷启动恢复出一个没有封面的残余条目,所以永远保持
        // "冷启动恢复音频队列"的既有语义。进程内恢复快照([lastQueue],上面已
        // 更新)不受影响,仍带完整 MediaItem(含缩略图)。
        if (playQueueItems.isNotEmpty() && playQueueItems.all { it.sourceScope == KeySpec.SINGLE_SOURCE }) {
            Log.i(TAG, "queue snapshot persistence skipped (single-file session)")
            return
        }
        val currentIndex = session.player.currentMediaItemIndex
        serviceScope.launch {
            if (playQueueItems.isEmpty()) {
                queueStore.saveQueue(null)
            } else {
                queueStore.saveQueue(
                    PersistedQueue(
                        workId = KeySpec.workId(playQueueItems[0].sourceScope, playQueueItems[0].rjCode),
                        items = playQueueItems,
                        currentIndex = currentIndex.coerceAtLeast(0),
                    ),
                )
            }
        }
    }

    /** 更新显示元数据，不重建队列，保留播放进度、播放状态和随机顺序。 */
    private fun refreshSessionContentSafety() {
        contentSafetyJob?.cancel()
        contentSafetyJob = serviceScope.launch {
            val settings = settingsStore.contentSafety.first()
            val decisions = mutableMapOf<String, Boolean>()
            val items = (0 until player.mediaItemCount).map(player::getMediaItemAt) +
                savedAudioContext?.items.orEmpty()
            val workIds = items.mapNotNull { item ->
                val parts = KeySpec.parseTrackKey(item.mediaId)
                parts?.takeIf { it.sourceScope == KeySpec.LOCAL_SOURCE }
                    ?.let { KeySpec.workId(it.sourceScope, it.rjCode) }
            }.distinct()
            for (workId in workIds) {
                decisions[workId] = settings.shouldCensor(workDao.getById(workId)?.ageRating)
            }
            // 视频暂存的音频队列也同步，返回音频时直接恢复当前规则下的元数据。
            savedAudioContext = savedAudioContext?.let { saved ->
                saved.copy(items = saved.items.map { item ->
                    val parts = KeySpec.parseTrackKey(item.mediaId)
                    val censored = parts?.let { decisions[KeySpec.workId(it.sourceScope, it.rjCode)] }
                    if (censored == null) item else item.withContentSafety(censored)
                })
            }
            // 查询期间队列可能已改变，只为仍能匹配到本次决策的作品更新。
            var changed = false
            updatingContentSafety = true
            try {
                for (index in 0 until player.mediaItemCount) {
                    val item = player.getMediaItemAt(index)
                    val parts = KeySpec.parseTrackKey(item.mediaId) ?: continue
                    val censored = decisions[KeySpec.workId(parts.sourceScope, parts.rjCode)] ?: continue
                    val updated = item.withContentSafety(censored, hideTrackTitle = !videoMode)
                    if (updated !== item) {
                        changed = true
                        player.replaceMediaItem(index, updated)
                    }
                }
            } finally {
                updatingContentSafety = false
            }
            if (changed) captureSession()
        }
    }

    /**
     * Cold-start restore (plan Task 18): rebuild the queue STRUCTURE and the
     * repeat/shuffle/speed modes from [QueueStore]. Task 19 owns the playback
     * POSITION — its playback_state read plugs in here as the
     * `startPositionMs` argument of the [androidx.media3.session.MediaSession.MediaItemsWithStartPosition]
     * style set (today: position 0). Playback is NOT auto-started; the user
     * or a media-button play resumes (Android 13+ [onPlaybackResumption]).
     */
    private fun restoreSession() {
        serviceScope.launch {
            // 会话里已经有条目(音频/视频正在播)时,这是"服务被重建"而不是
            // 冷启动 —— 绝不能拿 QueueStore 的音频档位覆盖正在生效的会话档位
            // (视频的「播完暂停」就是在这里被静默改回音频档位的)。
            if (player.mediaItemCount > 0) {
                Log.i(TAG, "session restore skipped (queue already on player)")
                return@launch
            }
            val persisted = queueStore.queue.first()
            // Modes are independent of the queue: restore them even when the
            // last queue was cleared (the player singleton starts fresh here).
            // 「播完暂停」必须先于 repeat 落地:onRepeatModeChanged 的合并持久化
            // 读的是这两个值的组合,顺序反过来会先落一个错误的中间态。
            val savedRepeat = queueStore.repeatMode.first()
            player.pauseAtEndOfMediaItems = savedRepeat.pauseAtEnd
            player.repeatMode = savedRepeat.baseMode.toMedia3()
            // Enabling shuffle fires onShuffleModeEnabledChanged, whose
            // listener applies the fair-deck order automatically.
            if (queueStore.shuffleEnabled.first()) player.shuffleModeEnabled = true
            player.setPlaybackSpeed(queueStore.speed.first())
            if (persisted == null) {
                Log.i(TAG, "session restore: no persisted queue (modes only)")
                return@launch
            }
            if (!persisted.isRestorable) {
                Log.w(
                    TAG,
                    "persisted session not restorable (${persisted.items.size} items, index ${persisted.currentIndex})",
                )
                return@launch
            }
            // Task 19: per-trackKey position memory — replace the Task 18
            // placeholder 0L with the playback_state read for the restored
            // item (resume policy applied: <3% / >95% start over).
            val startIndex = persisted.currentIndex
            val startKey = persisted.items.getOrNull(startIndex)
                ?.let { KeySpec.trackKey(it.sourceScope, it.rjCode, it.trackIndex) }
            val startPositionMs = resumePositionResolver.resolve(startKey)
            // 冷恢复同样遵循绝对限制、NSFW 和作品评级的统一显示规则。
            val work = if (KeySpec.parseWorkId(persisted.workId)?.sourceScope == KeySpec.LOCAL_SOURCE) {
                workDao.getById(persisted.workId)
            } else {
                null
            }
            val censoredArt = settingsStore.contentSafety.first().shouldCensor(work?.ageRating)
            player.setMediaItems(persisted.items.map { it.toMediaItem(censoredArt) }, startIndex, startPositionMs)
            Log.i(
                TAG,
                "session restored: ${persisted.items.size} items at index $startIndex " +
                    "repeat=$savedRepeat shuffle=${player.shuffleModeEnabled} " +
                    "speed=${player.playbackParameters.speed} " +
                    "position=$startPositionMs ms (key=$startKey, not started)",
            )
        }
    }

    /**
     * Hands the player a seeded fair-deck permutation as the shuffle order
     * (see [FairDeckShuffle]); skipped on an empty timeline.
     */
    private fun applyFairShuffleOrder() {
        val count = player.mediaItemCount
        if (count == 0) return
        val seed = FairDeckShuffle.newSeed()
        player.setShuffleOrder(
            ShuffleOrder.DefaultShuffleOrder(FairDeckShuffle.permutation(count, Random(seed)), seed),
        )
        Log.i(TAG, "fair shuffle order applied for $count items (seed=$seed)")
    }

    // ---------------------------------------------------------------------
    // Session callback
    // ---------------------------------------------------------------------

    private inner class SessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ConnectionResult {
            val sessionCommands = SessionCommands.Builder()
                .add(SessionCommand(ACTION_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(ACTION_SLEEP_TIMER_SET, Bundle.EMPTY))
                .add(SessionCommand(ACTION_SLEEP_TIMER_STATE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_TOGGLE_PROGRESS, Bundle.EMPTY))
                .add(SessionCommand(ACTION_VIDEO_ENTER, Bundle.EMPTY))
                .add(SessionCommand(ACTION_VIDEO_EXIT, Bundle.EMPTY))
                .add(SessionCommand(ACTION_VIDEO_LEAVE_PLAYING, Bundle.EMPTY))
                .add(SessionCommand(ACTION_VIDEO_SET_PAUSE_AT_END, Bundle.EMPTY))
                .add(SessionCommand(ACTION_AUDIO_SET_REPEAT_MODE, Bundle.EMPTY))
                .build()
            return ConnectionResult.accept(
                sessionCommands,
                Player.Commands.Builder().addAllCommands().build(),
            )
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_SLEEP_TIMER -> {
                    val state = sleepTimer.toggle()
                    Log.i(TAG, "sleep timer toggled: active=${state.active}")
                    updateButtonLabels()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_SLEEP_TIMER_SET -> {
                    handleSleepTimerSet(args)
                    updateButtonLabels()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_SLEEP_TIMER_STATE -> {
                    return Futures.immediateFuture(
                        SessionResult(SessionResult.RESULT_SUCCESS, sleepTimerStateBundle()),
                    )
                }
                ACTION_TOGGLE_PROGRESS -> {
                    toggleProgress()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_VIDEO_ENTER -> {
                    saveAudioContext()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_VIDEO_EXIT -> {
                    exitVideoMode()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_VIDEO_LEAVE_PLAYING -> {
                    leaveVideoModePlaying()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_VIDEO_SET_PAUSE_AT_END -> {
                    player.pauseAtEndOfMediaItems = args.getBoolean(EXTRA_VIDEO_PAUSE_AT_END, false)
                    Log.i(TAG, "video pause-at-end -> ${player.pauseAtEndOfMediaItems}")
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_AUDIO_SET_REPEAT_MODE -> {
                    // 一次性把「基档 + 播完暂停开关」一起落下来:分两步写会让
                    // onRepeatModeChanged 先合并出一个中间档,UI 会闪一下。
                    val mode = AudioRepeatMode.of(
                        baseMode = args.getInt(EXTRA_AUDIO_REPEAT_BASE, Player.REPEAT_MODE_OFF)
                            .toRepeatMode(),
                        pauseAtEnd = args.getBoolean(EXTRA_AUDIO_PAUSE_AT_END, false),
                    )
                    // 先开关、后档位:repeat 赋值可能触发 onRepeatModeChanged,
                    // 那个回调读的正是这两者的组合,顺序保证它合并出的就是这一档。
                    player.pauseAtEndOfMediaItems = mode.pauseAtEnd
                    player.repeatMode = mode.baseMode.toMedia3()
                    // 档位没变时上面的赋值不触发回调,这里补一次落盘。
                    serviceScope.launch { queueStore.setRepeatMode(mode) }
                    Log.i(TAG, "audio repeat mode -> $mode")
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        /**
         * Task 19 presets from the Task 21 player screen: a countdown duration
         * (ms), the end-of-track mode, or a cancel — exactly the same
         * controller [SleepTimerController] the notification toggle drives.
         */
        private fun handleSleepTimerSet(args: Bundle) {
            when {
                args.getBoolean(EXTRA_SLEEP_TIMER_CANCEL, false) -> {
                    sleepTimer.cancel()
                    Log.i(TAG, "sleep timer set: cancelled")
                }
                args.getString(EXTRA_SLEEP_TIMER_MODE) == MODE_END_OF_TRACK -> {
                    sleepTimer.startAtTrackEnd()
                    Log.i(TAG, "sleep timer set: end-of-track")
                }
                else -> {
                    val ms = args.getLong(EXTRA_SLEEP_TIMER_MS, 0L)
                    if (ms > 0L) {
                        sleepTimer.start(ms)
                        Log.i(TAG, "sleep timer set: ${ms}ms")
                    } else {
                        Log.w(TAG, "sleep timer set: no duration/mode/cancel — ignored")
                    }
                }
            }
        }

        /**
         * Android 13+ playback resumption: a headset/media-button play request
         * with an empty playlist calls here — return the last queue so
         * playback restarts from where the session left off. Task 19: the
         * start position comes from playback_state via [ResumePositionResolver]
         * (resolved async on the service scope).
         */
        override fun onPlaybackResumption(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            if (lastQueue.isEmpty()) {
                return Futures.immediateFailedFuture(IllegalStateException("no queue stored for resumption"))
            }
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            serviceScope.launch {
                val key = lastQueue[lastStartIndex].mediaId
                val startPositionMs = resumePositionResolver.resolve(key)
                Log.i(
                    TAG,
                    "playback resumption: ${lastQueue.size} items from index $lastStartIndex " +
                        "at ${startPositionMs}ms (key=$key)",
                )
                future.set(MediaSession.MediaItemsWithStartPosition(lastQueue, lastStartIndex, startPositionMs))
            }
            return future
        }
    }

    companion object {
        private const val TAG = "PlaybackService"

        const val NOTIFICATION_CHANNEL_ID = "playback"

        /** Custom command actions (custom layout buttons in the notification). */
        const val ACTION_SLEEP_TIMER = "oneasmr.command.sleep_timer"
        const val ACTION_TOGGLE_PROGRESS = "oneasmr.command.toggle_progress"

        /** Task 21: sleep-timer preset picker command (player screen -> service). */
        const val ACTION_SLEEP_TIMER_SET = "oneasmr.command.sleep_timer_set"
        const val EXTRA_SLEEP_TIMER_MS = "sleep_timer_ms"
        const val EXTRA_SLEEP_TIMER_MODE = "sleep_timer_mode"
        const val EXTRA_SLEEP_TIMER_CANCEL = "sleep_timer_cancel"
        const val MODE_END_OF_TRACK = "end_of_track"

        /** Task 21: sleep-timer state (query result + app-local broadcast). */
        const val ACTION_SLEEP_TIMER_STATE = "oneasmr.app.sleep_timer_state"
        const val EXTRA_SLEEP_TIMER_ACTIVE = "active"
        const val EXTRA_SLEEP_TIMER_REMAINING_MS = "remaining_ms"
        const val EXTRA_SLEEP_TIMER_DISPLAY = "display"

        /** Task 22: attached-video page enter/exit (shared-session video mode). */
        const val ACTION_VIDEO_ENTER = "oneasmr.command.video_enter"
        const val ACTION_VIDEO_EXIT = "oneasmr.command.video_exit"

        /**
         * 单档页面退出但继续播放:结束视频模式(不再抑制持久化 / 不再回滚
         * 音频上下文),当前条目留在会话里继续播。
         */
        const val ACTION_VIDEO_LEAVE_PLAYING = "oneasmr.command.video_leave_playing"
        const val ACTION_VIDEO_SET_PAUSE_AT_END = "oneasmr.command.video_set_pause_at_end"
        const val EXTRA_VIDEO_PAUSE_AT_END = "video_pause_at_end"

        /**
         * 音频第 4 档「播完暂停」:media3 的 repeat 枚举没有对应值,它落在 player
         * 的 `pauseAtEndOfMediaItems` 开关上(基档为 OFF)。所以设置档位必须带上
         * 两个 extra 一起下发,服务端才能一次性落地并合并持久化。
         */
        const val ACTION_AUDIO_SET_REPEAT_MODE = "oneasmr.command.audio_set_repeat_mode"

        /** media3 的 repeat int(OFF/ALL/ONE),即 [AudioRepeatMode.baseMode]。 */
        const val EXTRA_AUDIO_REPEAT_BASE = "audio_repeat_base"
        const val EXTRA_AUDIO_PAUSE_AT_END = "audio_pause_at_end"

        /** Task 22: video playback failed (service restored the audio context). */
        const val ACTION_VIDEO_PLAYBACK_FAILED = "oneasmr.app.video_playback_failed"
        const val EXTRA_VIDEO_FAILED_MESSAGE = "video_failed_message"

        /** Debug sleep-timer hook (plan-mandated; debuggable builds only). */
        const val ACTION_DEBUG_SLEEP_TIMER = "oneasmr.debug.sleep_timer"
        const val EXTRA_SLEEP_TIMER_SECONDS = "sleep_timer_seconds"

        /** ~1s fade-out: 10 steps x 100ms (plan Task 19 "1s 渐弱"). */
        private const val FADE_STEPS = 10
        private const val FADE_STEP_MS = 100L
    }
}

/** Human label of one progress state for the notification button. */
private fun progressLabel(state: ProgressState): String = when (state) {
    ProgressState.none -> appString(R.string.progress_none)
    ProgressState.marked -> appString(R.string.progress_marked)
    ProgressState.listening -> appString(R.string.progress_listening)
    ProgressState.listened -> appString(R.string.progress_finished)
    ProgressState.replay -> appString(R.string.progress_replaying)
    ProgressState.postponed -> appString(R.string.progress_postponed)
}
