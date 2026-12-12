package com.oneasmr.app.ui.common

import com.oneasmr.app.R
import com.oneasmr.app.appString
import com.oneasmr.app.data.remote.dlsite.DlsiteScrapeException
import com.oneasmr.app.data.repository.ScrapeOutcome
import com.oneasmr.app.data.scanner.RescanSummary

/**
 * Pure formatting of the completion-summary counters (Task 8) — unit-tested
 * without any Android dependency. "失效" is the missing-work count.
 */
fun formatScanSummary(summary: RescanSummary): String {
    val base = appString(R.string.scan_result, summary.added, summary.updated, summary.missing) {
        "新增 ${summary.added} · 更新 ${summary.updated} · 失效 ${summary.missing}"
    }
    if (summary.warnings.isEmpty()) return base
    return appString(R.string.scan_result_warnings, base, summary.warnings.size) {
        "$base · 警告 ${summary.warnings.size}"
    }
}

/** Use the same feedback for a metadata request from the library or work details. */
internal fun ScrapeOutcome.scrapeMessage(): String = when (this) {
    is ScrapeOutcome.Success -> appString(R.string.scrape_success, rjCode)
    is ScrapeOutcome.Failed -> {
        val reason = when (kind) {
            DlsiteScrapeException.Kind.NETWORK -> R.string.network_error
            DlsiteScrapeException.Kind.NOT_FOUND -> R.string.work_not_found
            DlsiteScrapeException.Kind.BLOCKED -> R.string.access_denied
            DlsiteScrapeException.Kind.PARSE_ERROR -> R.string.page_parse_error
            null -> R.string.unknown_error
        }
        appString(R.string.scrape_error, appString(reason))
    }
}
