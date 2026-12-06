package com.oneasmr.app.data.update

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Source fallback for [ReleaseUpdateRepository]: the Pages mirror answers first, and any
 * failure there (network, HTTP, payload, missing APK) hands the check over to GitHub.
 */
class ReleaseUpdateRepositoryTest {

    private lateinit var mirror: MockWebServer
    private lateinit var github: MockWebServer

    @Before
    fun setUp() {
        mirror = MockWebServer().apply { start() }
        github = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        mirror.shutdown()
        github.shutdown()
    }

    private fun repository(mirrorUrl: String = mirror.url("/latest.json").toString()) = ReleaseUpdateRepository(
        OkHttpClient(),
        listOf(
            UpdateSource(mirrorUrl, timeoutSeconds = 5),
            UpdateSource(github.url("/releases/latest").toString(), timeoutSeconds = 5),
        ),
    )

    private fun release(tag: String, apkUrl: String? = "https://example.com/OneAsmr-$tag.apk"): String {
        val assets = apkUrl?.let {
            """[{"name":"OneAsmr-$tag.apk","browser_download_url":"$it","size":1234,"digest":"sha256:$SHA"}]"""
        } ?: "[]"
        return """{"tag_name":"$tag","name":"OneAsmr $tag","body":"  notes  ","assets":$assets,"extra":1}"""
    }

    private fun ok(body: String) = MockResponse().setResponseCode(200).setBody(body)

    @Test
    fun `mirror answer wins without touching GitHub`() = runBlocking {
        mirror.enqueue(ok(release("v999.0.0", apkUrl = "https://oneasmr.pages.dev/apk/OneAsmr-v999.0.0.apk")))

        val result = repository().checkForUpdate()

        val info = (result as UpdateCheckResult.NewVersion).info
        assertEquals("999.0.0", info.versionName)
        assertEquals("https://oneasmr.pages.dev/apk/OneAsmr-v999.0.0.apk", info.downloadUrl)
        assertEquals(1234L, info.sizeBytes)
        assertEquals("notes", info.changelog)
        assertEquals(SHA, info.sha256)
        assertEquals(0, github.requestCount)
    }

    @Test
    fun `mirror saying up to date is final`() = runBlocking {
        mirror.enqueue(ok(release("v0.0.1")))

        assertEquals(UpdateCheckResult.UpToDate, repository().checkForUpdate())
        assertEquals(0, github.requestCount)
    }

    @Test
    fun `missing mirror falls back to GitHub`() = runBlocking {
        mirror.enqueue(MockResponse().setResponseCode(404))
        github.enqueue(ok(release("v999.0.0")))

        val result = repository().checkForUpdate()

        assertEquals("https://example.com/OneAsmr-v999.0.0.apk", (result as UpdateCheckResult.NewVersion).info.downloadUrl)
        assertEquals(1, github.requestCount)
    }

    @Test
    fun `unreachable mirror falls back to GitHub`() = runBlocking {
        val dead = MockWebServer().apply { start() }
        val deadUrl = dead.url("/latest.json").toString()
        dead.shutdown()
        github.enqueue(ok(release("v999.0.0")))

        val result = repository(mirrorUrl = deadUrl).checkForUpdate()

        assertTrue(result is UpdateCheckResult.NewVersion)
    }

    @Test
    fun `unparseable mirror payload falls back to GitHub`() = runBlocking {
        mirror.enqueue(ok("<!doctype html><title>Not JSON</title>"))
        github.enqueue(ok(release("v999.0.0")))

        assertTrue(repository().checkForUpdate() is UpdateCheckResult.NewVersion)
    }

    @Test
    fun `mirror release without an APK falls back to GitHub`() = runBlocking {
        mirror.enqueue(ok(release("v999.0.0", apkUrl = null)))
        github.enqueue(ok(release("v999.0.0")))

        assertTrue(repository().checkForUpdate() is UpdateCheckResult.NewVersion)
        assertEquals(1, github.requestCount)
    }

    @Test
    fun `every source failing reports the last error`() = runBlocking {
        mirror.enqueue(MockResponse().setResponseCode(500))
        github.enqueue(MockResponse().setResponseCode(403))

        val result = repository().checkForUpdate()

        assertEquals("更新服务器限流（HTTP 403），请稍后重试", (result as UpdateCheckResult.Error).message)
    }

    private companion object {
        val SHA = "ab".repeat(32)
    }
}
