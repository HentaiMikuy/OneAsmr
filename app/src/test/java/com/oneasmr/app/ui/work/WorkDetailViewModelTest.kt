package com.oneasmr.app.ui.work

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.oneasmr.app.data.local.AgeRating
import com.oneasmr.app.data.local.Circle
import com.oneasmr.app.data.local.OneAsmrDatabase
import com.oneasmr.app.data.local.PlaybackState
import com.oneasmr.app.data.local.ProgressState
import com.oneasmr.app.data.local.Review
import com.oneasmr.app.data.local.ScrapeStatus
import com.oneasmr.app.data.local.Tag
import com.oneasmr.app.data.local.TestDataStoreFile
import com.oneasmr.app.data.local.Va
import com.oneasmr.app.data.local.Work
import com.oneasmr.app.data.local.WorkTag
import com.oneasmr.app.data.local.WorkVa
import com.oneasmr.app.data.remote.dlsite.DlsiteScrapeException
import com.oneasmr.app.data.repository.RootDisplayNameResolver
import com.oneasmr.app.data.repository.ScanRootPermissionStore
import com.oneasmr.app.data.repository.ScanRootRepository
import com.oneasmr.app.data.repository.ScrapeOutcome
import com.oneasmr.app.data.repository.SingleWorkScraper
import com.oneasmr.app.data.scanner.FakeDocumentFs
import com.oneasmr.app.data.scanner.TrackNodeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Task 14 WorkDetailViewModel over REAL Room + real ScanRootRepository (fakes
 * only for the Android-only bits) + a fake in-memory filesystem for the track
 * tree. Virtual scheduler everywhere — no real-time waits (repo flake
 * convention).
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN")
class WorkDetailViewModelTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var scheduler: TestCoroutineScheduler
    private lateinit var db: OneAsmrDatabase
    private lateinit var rootRepository: ScanRootRepository
    private lateinit var rootsStore: TestDataStoreFile
    private lateinit var fs: FakeDocumentFs
    private lateinit var scraper: FakeSingleWorkScraper
    private lateinit var viewModel: WorkDetailViewModel

    private val workId = "local:RJ000001"
    private val rootUri = "content://tree/primary%3AAsmrLib"

    @Before
    fun setUp() {
        scheduler = TestCoroutineScheduler()
        Dispatchers.setMain(StandardTestDispatcher(scheduler))
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            OneAsmrDatabase::class.java,
        ).build()
        rootsStore = TestDataStoreFile(tmp.newFile("roots.preferences_pb"))
        rootRepository = ScanRootRepository(
            permissionStore = FakePermissionStore(),
            rootsStore = com.oneasmr.app.data.repository.ScanRootsStore(rootsStore.open()),
            displayNameResolver = FakeResolver(),
        )
        fs = FakeDocumentFs()
        scraper = FakeSingleWorkScraper()
        newViewModel()
    }

    private fun newViewModel() {
        cancelScope()
        viewModel = WorkDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("workId" to workId)),
            workDao = db.workDao(),
            db = db,
            circleDao = db.circleDao(),
            tagDao = db.tagDao(),
            vaDao = db.vaDao(),
            workTagDao = db.workTagDao(),
            workVaDao = db.workVaDao(),
            reviewDao = db.reviewDao(),
            playbackStateDao = db.playbackStateDao(),
            rootRepository = rootRepository,
            scraper = scraper,
            fsFactory = DocumentFsFactory { fs },
            ioDispatcher = StandardTestDispatcher(scheduler),
            clock = { 1_000_000L },
        )
    }

    private fun cancelScope() {
        if (!::viewModel.isInitialized) return
        viewModel.viewModelScope.coroutineContext[Job]?.cancel()
        scheduler.advanceUntilIdle()
    }

    @After
    fun tearDown() {
        cancelScope()
        rootsStore.restart()
        db.close()
        Dispatchers.resetMain()
    }

    private fun seedWork(
        id: String = workId,
        title: String = "测试作品",
        titleSortKey: String = "ceshi zuopin",
        relativeDir: String = "RJ000001",
        rootFolderUri: String = rootUri,
        missing: Boolean = false,
        scrapeStatus: ScrapeStatus = ScrapeStatus.NOT_SCRAPED,
        circleId: String? = null,
        seriesName: String? = null,
        releaseDate: String? = "2024-03-15",
        dlCount: Int? = 1234,
        price: Int? = 1210,
        rateAverage2dp: Double? = 4.52,
        reviewCount: Int? = 88,
    ) {
        kotlinx.coroutines.runBlocking {
            db.workDao().upsert(
                Work(
                    id = id,
                    rootFolderUri = rootFolderUri,
                    relativeDir = relativeDir,
                    title = title,
                    titleSortKey = titleSortKey,
                    circleId = circleId,
                    nsfw = false,
                    releaseDate = releaseDate,
                    dlCount = dlCount,
                    price = price,
                    reviewCount = reviewCount,
                    rateCount = 100,
                    rateAverage2dp = rateAverage2dp,
                    rateCountDetailJson = null,
                    seriesName = seriesName,
                    scrapeStatus = scrapeStatus,
                    missing = missing,
                    addedAt = 1L,
                    updatedAt = 1L,
                ),
            )
        }
    }

    private fun seedMetadata() {
        kotlinx.coroutines.runBlocking {
            db.circleDao().upsertAll(listOf(Circle("社团A", "社团A", "shetuan a")))
            db.tagDao().upsertAll(listOf(Tag("催眠", "催眠"), Tag("バイノーラル", "バイノーラル")))
            db.vaDao().upsertAll(listOf(Va("声优酱", "声优酱", "shengyou jiang")))
            db.workTagDao().insertAll(listOf(WorkTag(workId, "催眠"), WorkTag(workId, "バイノーラル")))
            db.workVaDao().insertAll(listOf(WorkVa(workId, "声优酱")))
            db.workDao().upsert(db.workDao().getById(workId)!!.copy(circleId = "社团A"))
        }
    }

    /** Builds the multi-level mixed-type fixture from plan Task 14 QA. */
    private fun seedWorkFolder() {
        val work = fs.addDirectory(emptyList(), "RJ000001")
        fs.addFile(work, "track1.mp3")
        fs.addFile(work, "track2.wav")
        fs.addFile(work, "readme.txt")
        val cd1 = fs.addDirectory(work, "CD1")
        fs.addFile(cd1, "track3.flac")
        fs.addFile(cd1, "cover.jpg")
        val sub = fs.addDirectory(cd1, "Sub")
        fs.addFile(sub, "track4.ogg")
        fs.addFile(sub, "lyrics.lrc")
    }

    private suspend fun awaitState(): WorkDetailUiState =
        viewModel.uiState.first { !it.loading }

    /** Awaits the WORK row (Room emissions land on real threads — never trust advanceUntilIdle alone). */
    private suspend fun awaitWork(): WorkDetailUiState =
        viewModel.uiState.first { it.work != null }

    private suspend fun awaitTreeReady(): TrackTreeUiState.Ready =
        viewModel.uiState.first { it.tree is TrackTreeUiState.Ready }.tree as TrackTreeUiState.Ready

    /** Authorizes a root so refreshWork has something to scan. */
    private fun addRoot(treeUri: String) {
        kotlinx.coroutines.runBlocking { rootRepository.addRoot(treeUri, null) }
        // entries stateIn runs on the repository's real Default scope — await the
        // recompute instead of racing refreshWork's entries.value read.
        kotlinx.coroutines.runBlocking {
            rootRepository.entries.first {
                it.any { entry -> entry.root.treeUri == treeUri && entry.status == com.oneasmr.app.data.repository.RootGrantStatus.AUTHORIZED }
            }
        }
    }

    private fun assertFileTypes(tree: TrackTreeUiState.Ready) {
        val types = mutableListOf<TrackNodeType>()
        fun walk(node: com.oneasmr.app.data.scanner.TrackNode) {
            node.children.forEach { walk(it) }
            if (!node.isFolder) types += node.type
        }
        walk(tree.root)
        assertEquals(4, types.count { it == TrackNodeType.AUDIO })
        assertEquals(2, types.count { it == TrackNodeType.TEXT })
        assertEquals(1, types.count { it == TrackNodeType.IMAGE })
        assertEquals(7, types.size)
    }

    @Test
    fun `loads work with full metadata`() = runTest(scheduler) {
        seedWork(seriesName = "系列X")
        seedMetadata()
        scheduler.advanceUntilIdle()

        val state = awaitState()
        assertEquals("测试作品", state.work?.title)
        assertEquals("RJ000001", state.work?.id?.let { com.oneasmr.app.data.local.KeySpec.parseWorkId(it)?.rjCode })
        assertEquals("系列X", state.work?.seriesName)
        assertEquals("2024-03-15", state.work?.releaseDate)
        assertEquals(1234, state.work?.dlCount)
        assertEquals(1210, state.work?.price)
        assertEquals(4.52, state.work?.rateAverage2dp)
        assertEquals(88, state.work?.reviewCount)
        assertNull(state.invalid)
        // metadata join; tags/vas come from getTagIdsByWork which orders by id (= name)
        val meta = viewModel.uiState.first { it.circleName != null }
        assertEquals("社团A", meta.circleName)
        assertEquals(listOf("バイノーラル", "催眠"), meta.tags.map { it.name })
        assertEquals(listOf("声优酱"), meta.vas.map { it.name })
    }

    @Test
    fun `builds track tree from fake fs with default deep-collapsed folders`() = runTest(scheduler) {
        seedWork()
        seedWorkFolder()
        scheduler.advanceUntilIdle()

        val tree = awaitTreeReady()
        assertEquals("RJ000001", tree.root.name)
        assertFileTypes(tree)
        assertEquals(7, countFiles(tree.root))
        // natural order: CD1 first (C < t), then readme < track (r < t)
        val topNames = tree.root.children.map { it.name }
        assertEquals(listOf("CD1", "readme.txt", "track1.mp3", "track2.wav"), topNames)
        // default expansion: root + depth-1 folders; deep folders collapsed
        assertTrue(tree.expanded.contains(""))
        assertTrue(tree.expanded.contains("CD1"))
        assertFalse("deep folder must default to collapsed", tree.expanded.contains("CD1/Sub"))
    }

    @Test
    fun `toggleFolder expands and collapses a folder`() = runTest(scheduler) {
        seedWork()
        seedWorkFolder()
        scheduler.advanceUntilIdle()
        awaitTreeReady()

        viewModel.toggleFolder("CD1/Sub")
        val expanded = awaitTreeReady()
        assertTrue(expanded.expanded.contains("CD1/Sub"))

        viewModel.toggleFolder("CD1/Sub")
        val collapsed = viewModel.uiState.first {
            val t = it.tree as? TrackTreeUiState.Ready
            t != null && !t.expanded.contains("CD1/Sub")
        }
        assertFalse((collapsed.tree as TrackTreeUiState.Ready).expanded.contains("CD1/Sub"))
    }

    @Test
    fun `remembered playback positions surface per track index`() = runTest(scheduler) {
        seedWork()
        seedWorkFolder()
        scheduler.advanceUntilIdle()
        awaitTreeReady()

        // Task 19: playback_state rows drive the detail-page progress bars.
        db.playbackStateDao().upsert(
            PlaybackState("local:RJ000001:1", positionMs = 30_000, durationMs = 300_000, updatedAt = 1L),
        )
        db.playbackStateDao().upsert(
            PlaybackState("local:RJ000001:4", positionMs = 2_000, durationMs = 300_000, updatedAt = 1L),
        )

        val state = viewModel.uiState.first { it.trackProgress.isNotEmpty() }
        assertEquals(30_000L, state.trackProgress[1]?.positionMs)
        assertEquals(300_000L, state.trackProgress[1]?.durationMs)
        assertEquals(0.1f, state.trackProgress[1]?.fraction)
        assertNull("track without a row has no progress", state.trackProgress[2])
        assertNull(state.trackProgress[3])
        assertEquals(2_000L, state.trackProgress[4]?.positionMs)
    }

    @Test
    fun `missing work shows invalid state and no tree build`() = runTest(scheduler) {
        seedWork(missing = true)
        scheduler.advanceUntilIdle()

        val state = awaitState()
        assertEquals(InvalidReason.MissingWork, state.invalid)
        assertTrue(state.tree is TrackTreeUiState.Idle)
    }

    @Test
    fun `folder gone shows FolderUnavailable invalid state`() = runTest(scheduler) {
        seedWork() // fs has no RJ000001 folder
        scheduler.advanceUntilIdle()

        val state = viewModel.uiState.first { it.tree is TrackTreeUiState.Error }
        assertTrue(state.invalid is InvalidReason.FolderUnavailable)
        assertTrue(state.tree is TrackTreeUiState.Error)
    }

    @Test
    fun `refreshWork finds the folder and reloads the tree`() = runTest(scheduler) {
        seedWork(missing = true)
        seedWorkFolder()
        addRoot(rootUri)
        scheduler.advanceUntilIdle()
        awaitWork()
        assertEquals(InvalidReason.MissingWork, awaitState().invalid)

        viewModel.refreshWork()
        val state = viewModel.uiState.first {
            it.rescanMessage == "已重新找到该作品并刷新" && it.invalid == null && it.tree is TrackTreeUiState.Ready
        }

        assertEquals("已重新找到该作品并刷新", state.rescanMessage)
        assertNull(state.invalid)
        assertFalse("missing flag must be cleared in the DB", kotlinx.coroutines.runBlocking { db.workDao().getById(workId)!!.missing })
        assertTrue(state.tree is TrackTreeUiState.Ready)
    }

    @Test
    fun `refreshWork marks missing when the folder is gone`() = runTest(scheduler) {
        seedWork()
        addRoot(rootUri)
        scheduler.advanceUntilIdle()
        awaitWork()

        viewModel.refreshWork()
        val state = viewModel.uiState.first {
            it.rescanMessage == "未找到该作品文件夹，已标记为失效" && it.invalid == InvalidReason.MissingWork
        }

        assertEquals("未找到该作品文件夹，已标记为失效", state.rescanMessage)
        assertEquals(InvalidReason.MissingWork, state.invalid)
        assertTrue(kotlinx.coroutines.runBlocking { db.workDao().getById(workId)!!.missing })
    }

    @Test
    fun `refreshWork fails without authorized roots`() = runTest(scheduler) {
        seedWork()
        seedWorkFolder()
        scheduler.advanceUntilIdle()
        awaitWork()

        viewModel.refreshWork()
        val state = viewModel.uiState.first { it.rescanMessage != null }

        assertTrue(state.rescanMessage!!.contains("没有已授权"))
        assertNull(state.invalid)
    }

    @Test
    fun `refreshWork unchanged still rebuilds a stale error tree`() = runTest(scheduler) {
        // Work row exists but fs is empty -> tree Error (FolderUnavailable).
        // Row must be byte-identical to what commitWork would write, so the
        // refresh returns CommitKind.UNCHANGED (no Room emission at all).
        val sortKey = com.oneasmr.app.data.local.SortKeyGenerator.generate("RJ000001")
        seedWork(title = "RJ000001", titleSortKey = sortKey)
        addRoot(rootUri)
        scheduler.advanceUntilIdle()
        viewModel.uiState.first { it.tree is TrackTreeUiState.Error }

        // Folder appears; refreshWork finds it but commits NOTHING (row already
        // identical -> CommitKind.UNCHANGED -> no Room emission). The stale
        // error tree must still rebuild.
        seedWorkFolder()
        viewModel.refreshWork()
        val state = viewModel.uiState.first {
            it.rescanMessage == "作品位置未变化" && it.tree is TrackTreeUiState.Ready
        }

        assertEquals("作品位置未变化", state.rescanMessage)
        assertNull(state.invalid)
        assertTrue(state.tree is TrackTreeUiState.Ready)
    }

    @Test
    fun `scrape success shows message and metadata stays`() = runTest(scheduler) {
        seedWork()
        seedWorkFolder()
        scheduler.advanceUntilIdle()
        awaitWork()
        scraper.outcome = ScrapeOutcome.Success("RJ000001", emptyList())

        viewModel.scrape()
        val state = viewModel.uiState.first { it.scrapeMessage != null }

        assertEquals("刮削成功：RJ000001", state.scrapeMessage)
        assertFalse(state.scraping)
    }

    @Test
    fun `scrape failure shows failure label`() = runTest(scheduler) {
        seedWork()
        scheduler.advanceUntilIdle()
        awaitWork()
        scraper.outcome = ScrapeOutcome.Failed("RJ000001", DlsiteScrapeException.Kind.NETWORK, "timeout")

        viewModel.scrape()
        val state = viewModel.uiState.first { it.scrapeMessage != null }

        assertEquals("刮削失败：网络错误", state.scrapeMessage)
        assertFalse(state.scraping)
    }

    @Test
    fun `concurrent scrape is ignored while running`() = runTest(scheduler) {
        seedWork()
        scheduler.advanceUntilIdle()
        awaitWork()
        scraper.hold = true

        viewModel.scrape()
        viewModel.uiState.first { it.scraping }
        // Drain so the launched scrape actually runs (and suspends on the hold).
        scheduler.advanceUntilIdle()
        assertEquals(1, scraper.calls)

        viewModel.scrape() // second call must be a no-op
        scheduler.advanceUntilIdle()
        assertEquals(1, scraper.calls)
    }

    @Test
    fun `unknown work id shows not-in-library`() = runTest(scheduler) {
        // No seed: workId never appears in the DB.
        val state = viewModel.uiState.first { !it.loading && it.work == null }
        assertNull(state.work)
    }

    private fun seedReview(rating: Int? = null, progress: ProgressState = ProgressState.none, text: String? = null, updatedAt: Long = 100L) {
        kotlinx.coroutines.runBlocking {
            db.reviewDao().upsert(Review(workId, rating, text, progress, updatedAt))
        }
    }

    @Test
    fun `existing review loads into the detail state with the draft initialized`() = runTest(scheduler) {
        seedWork()
        seedReview(rating = 4, progress = ProgressState.listening, text = "很好听", updatedAt = 500L)
        scheduler.advanceUntilIdle()

        val state = viewModel.uiState.first { it.review != null && it.reviewInitialized }
        assertEquals(4, state.review?.rating)
        assertEquals(ProgressState.listening, state.review?.progress)
        assertEquals("很好听", state.review?.reviewText)
        assertEquals("很好听", state.reviewText)
    }

    @Test
    fun `setRating persists the rating through the dao`() = runTest(scheduler) {
        seedWork()
        scheduler.advanceUntilIdle()
        viewModel.uiState.first { it.reviewInitialized }

        viewModel.setRating(5)
        val state = viewModel.uiState.first { it.review?.rating == 5 }
        assertEquals(1_000_000L, state.review?.updatedAt) // injectable clock
        val row = kotlinx.coroutines.runBlocking { db.reviewDao().getByWorkId(workId)!! }
        assertEquals(5, row.rating)
        assertEquals(ProgressState.none, row.progress)
    }

    @Test
    fun `setRating keeps an existing rating and progress`() = runTest(scheduler) {
        seedWork()
        seedReview(rating = 3, progress = ProgressState.replay, text = "老评语")
        scheduler.advanceUntilIdle()
        viewModel.uiState.first { it.review != null && it.reviewInitialized }

        viewModel.setRating(4)
        viewModel.uiState.first { it.review?.rating == 4 }
        val row = kotlinx.coroutines.runBlocking { db.reviewDao().getByWorkId(workId)!! }
        assertEquals(4, row.rating)
        assertEquals(ProgressState.replay, row.progress)
        assertEquals("老评语", row.reviewText)
    }

    @Test
    fun `setProgress persists the state and preserves rating and text`() = runTest(scheduler) {
        seedWork()
        seedReview(rating = 2, text = "还行")
        scheduler.advanceUntilIdle()
        viewModel.uiState.first { it.review != null && it.reviewInitialized }

        viewModel.setProgress(ProgressState.listened)
        viewModel.uiState.first { it.review?.progress == ProgressState.listened }
        val row = kotlinx.coroutines.runBlocking { db.reviewDao().getByWorkId(workId)!! }
        assertEquals(ProgressState.listened, row.progress)
        assertEquals(2, row.rating)
        assertEquals("还行", row.reviewText)
    }

    @Test
    fun `setAgeRating persists the manual rating through the dao`() = runTest(scheduler) {
        seedWork()
        scheduler.advanceUntilIdle()
        viewModel.uiState.first { it.work != null }

        viewModel.setAgeRating(AgeRating.R18)
        // The row flow re-emits with the DB write: updatedAt = injectable clock.
        val state = viewModel.uiState.first { it.work?.updatedAt == 1_000_000L }
        assertEquals(AgeRating.R18, state.work?.ageRating)
        val row = kotlinx.coroutines.runBlocking { db.workDao().getById(workId)!! }
        assertEquals(AgeRating.R18, row.ageRating)
        assertEquals(1_000_000L, row.updatedAt)
    }

    @Test
    fun `setAgeRating null clears the manual rating`() = runTest(scheduler) {
        seedWork()
        kotlinx.coroutines.runBlocking { db.workDao().updateAgeRating(workId, AgeRating.R15, 500L) }
        scheduler.advanceUntilIdle()
        viewModel.uiState.first { it.work?.ageRating == AgeRating.R15 }

        viewModel.setAgeRating(null)
        val state = viewModel.uiState.first { it.work?.updatedAt == 1_000_000L }
        assertNull(state.work?.ageRating)
        assertNull(kotlinx.coroutines.runBlocking { db.workDao().getById(workId)!!.ageRating })
    }

    @Test
    fun `typing a draft and saving persists the text`() = runTest(scheduler) {
        seedWork()
        scheduler.advanceUntilIdle()
        viewModel.uiState.first { it.reviewInitialized }

        viewModel.onReviewTextChange("夜里听很助眠")
        viewModel.saveReviewText()
        viewModel.uiState.first { it.review?.reviewText == "夜里听很助眠" }
        val row = kotlinx.coroutines.runBlocking { db.reviewDao().getByWorkId(workId)!! }
        assertEquals("夜里听很助眠", row.reviewText)
        assertEquals(1_000_000L, row.updatedAt)
    }

    @Test
    fun `rating tap persists the current draft text as well`() = runTest(scheduler) {
        seedWork()
        scheduler.advanceUntilIdle()
        viewModel.uiState.first { it.reviewInitialized }

        viewModel.onReviewTextChange("草稿还没点保存")
        viewModel.setRating(4)
        viewModel.uiState.first { it.review?.rating == 4 }
        val row = kotlinx.coroutines.runBlocking { db.reviewDao().getByWorkId(workId)!! }
        assertEquals(4, row.rating)
        assertEquals("草稿还没点保存", row.reviewText)
    }

    @Test
    fun `draft initializes once and later db writes never clobber typing`() = runTest(scheduler) {
        seedWork()
        seedReview(text = "旧评语")
        scheduler.advanceUntilIdle()
        val state = viewModel.uiState.first { it.reviewInitialized }
        assertEquals("旧评语", state.reviewText)

        // A direct DB write (e.g. another screen) updates state.review but
        // must NOT reset the user's in-progress draft.
        kotlinx.coroutines.runBlocking {
            db.reviewDao().upsert(Review(workId, rating = 1, reviewText = "别处改的", progress = ProgressState.none, updatedAt = 999L))
        }
        val after = viewModel.uiState.first { it.review?.updatedAt == 999L }
        assertEquals("别处改的", after.review?.reviewText)
        assertEquals("旧评语", after.reviewText)
    }

    @Test
    fun `clearReview deletes the row and resets the draft`() = runTest(scheduler) {
        seedWork()
        seedReview(rating = 5, progress = ProgressState.marked, text = "删我")
        scheduler.advanceUntilIdle()
        viewModel.uiState.first { it.review != null && it.reviewInitialized }

        viewModel.clearReview()
        val state = viewModel.uiState.first { it.review == null }
        assertNull(kotlinx.coroutines.runBlocking { db.reviewDao().getByWorkId(workId) })
        assertEquals("", state.reviewText)
    }

    @Test
    fun `missing work keeps its review viewable and clearable`() = runTest(scheduler) {
        seedWork(missing = true)
        seedReview(rating = 4, progress = ProgressState.postponed, text = "文件没了但标记还在")
        scheduler.advanceUntilIdle()

        // The work and review flows emit from separate Room collectors that
        // race under full-suite load; wait for BOTH before deriving `invalid`
        // (the review emission alone can land while loading is still true).
        val state = viewModel.uiState.first { it.review != null && it.reviewInitialized && it.work?.missing == true }
        assertEquals(InvalidReason.MissingWork, state.invalid)
        assertEquals(4, state.review?.rating)

        viewModel.clearReview()
        viewModel.uiState.first { it.review == null }
        assertNull(kotlinx.coroutines.runBlocking { db.reviewDao().getByWorkId(workId) })
        assertEquals(InvalidReason.MissingWork, viewModel.uiState.value.invalid)
    }

    private class FakePermissionStore : ScanRootPermissionStore {
        var persisted: Set<String> = emptySet()
        override fun takePersistable(treeUri: String): Boolean {
            persisted = persisted + treeUri
            return true
        }

        override fun releasePersistable(treeUri: String) {
            persisted = persisted - treeUri
        }

        override fun persistedTreeUris(): Set<String> = persisted
    }

    private class FakeResolver : RootDisplayNameResolver {
        override fun resolve(treeUri: String, fallback: String): String =
            treeUri.substringAfterLast('/').ifEmpty { fallback }
    }

    private class FakeSingleWorkScraper : SingleWorkScraper {
        var outcome: ScrapeOutcome = ScrapeOutcome.Failed("RJ000001", null, "not configured")
        var hold = false
        var calls = 0

        override suspend fun scrapeOne(workId: String): ScrapeOutcome {
            calls++
            if (hold) {
                kotlinx.coroutines.awaitCancellation()
            }
            return outcome
        }
    }
}
