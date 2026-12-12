package com.oneasmr.app.data.update

import com.oneasmr.app.BuildConfig
import com.oneasmr.app.R
import com.oneasmr.app.appString
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Looks up the latest published release. APK transfers are managed
 * independently by [UpdateDownloader], so they outlive the settings screen.
 */
interface UpdateRepository {
    /**
     * Compares the latest release against the installed version.
     * Returns [UpdateCheckResult.UpToDate] when the app is current (or when
     * the installed version is unparseable), [UpdateCheckResult.NewVersion]
     * when a newer APK release exists, or [UpdateCheckResult.Error] when the
     * check itself failed (network / HTTP / payload) on every source.
     */
    suspend fun checkForUpdate(): UpdateCheckResult
}

/** One place to read the latest release from, in the GitHub "latest release" shape. */
internal data class UpdateSource(val url: String, val timeoutSeconds: Long)

/**
 * Asks each [UpdateSource] in turn and returns the first usable answer.
 *
 * The primary source is a static `latest.json` on Cloudflare Pages, mirrored from every
 * GitHub Release by `.github/workflows/update-feed.yml`; it has no per-IP rate limit and
 * also hosts the APK. The GitHub API (anonymous limit 60 req/h/IP, easily exhausted behind
 * shared proxy or carrier IPs) remains the fallback while the mirror is unreachable.
 */
class ReleaseUpdateRepository internal constructor(
    private val client: OkHttpClient,
    private val sources: List<UpdateSource>,
) : UpdateRepository {

    @Inject
    constructor(client: OkHttpClient) : this(client, DEFAULT_SOURCES)

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        var failure = UpdateCheckResult.Error(appString(R.string.update_source_missing) { "未配置更新源" })
        for (source in sources) {
            when (val result = check(source)) {
                // Only reported when every source fails. The last one is GitHub, whose
                // message (a rate-limit notice, say) is the most telling.
                is UpdateCheckResult.Error -> failure = result
                else -> return@withContext result
            }
        }
        failure
    }

    private fun check(source: UpdateSource): UpdateCheckResult {
        val request = Request.Builder()
            .url(source.url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "OneAsmr/${BuildConfig.VERSION_NAME}")
            .build()
        val call = client.newCall(request)
        call.timeout().timeout(source.timeoutSeconds, TimeUnit.SECONDS)
        val text = try {
            call.execute().use { resp ->
                if (resp.code == 403 || resp.code == 429) {
                    return UpdateCheckResult.Error(appString(R.string.update_rate_limit, resp.code) { "更新服务器限流（HTTP ${resp.code}），请稍后重试" })
                }
                if (!resp.isSuccessful) {
                    return UpdateCheckResult.Error(appString(R.string.update_http_error, resp.code) { "更新服务器响应异常（HTTP ${resp.code}）" })
                }
                resp.body.string()
            }
        } catch (e: IOException) {
            return UpdateCheckResult.Error(appString(R.string.network_retry) { "网络连接失败，请稍后重试" })
        }
        val release = try {
            json.decodeFromString<GithubRelease>(text)
        } catch (e: Exception) {
            return UpdateCheckResult.Error(appString(R.string.update_parse_error) { "更新数据解析失败" })
        }
        return evaluate(release)
    }

    private fun evaluate(release: GithubRelease): UpdateCheckResult {
        val remoteVersion = AppVersion.parse(release.tagName)
            ?: return UpdateCheckResult.Error(appString(R.string.update_unknown_version, release.tagName) { "远端版本号格式无法识别（${release.tagName}）" })
        val currentVersion = AppVersion.parse(BuildConfig.VERSION_NAME)
            ?: return UpdateCheckResult.UpToDate
        if (remoteVersion <= currentVersion) return UpdateCheckResult.UpToDate
        val asset = release.assets.firstOrNull { it.name.endsWith(".apk") }
            ?: return UpdateCheckResult.Error(appString(R.string.update_missing_apk) { "最新版本未附带 APK 安装包" })
        return UpdateCheckResult.NewVersion(
            UpdateInfo(
                versionName = release.tagName.removePrefix("v"),
                downloadUrl = asset.browserDownloadUrl,
                sizeBytes = asset.size,
                changelog = release.body.orEmpty().trim(),
                sha256 = asset.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
            ),
        )
    }

    private companion object {
        /** Cloudflare Pages mirror; keep in step with UPDATE_FEED_BASE_URL in update-feed.yml. */
        const val FEED_URL = "https://oneasmr.pages.dev/latest.json"
        const val GITHUB_LATEST_RELEASE_URL =
            "https://api.github.com/repos/HentaiMikuy/OneAsmr/releases/latest"

        val DEFAULT_SOURCES = listOf(
            // A short budget, so an unreachable mirror hands over to GitHub quickly.
            UpdateSource(FEED_URL, timeoutSeconds = 10),
            UpdateSource(GITHUB_LATEST_RELEASE_URL, timeoutSeconds = 30),
        )
    }
}
