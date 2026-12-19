package com.oneasmr.app.ui.singles

import com.oneasmr.app.R
import com.oneasmr.app.appString
import com.oneasmr.app.data.local.settings.SinglesOrder
import com.oneasmr.app.data.local.settings.SinglesSort

internal val SinglesOrder.label: String
    get() = when (this) {
        SinglesOrder.ADDED -> appString(R.string.added_date)
        SinglesOrder.TITLE -> appString(R.string.title)
        SinglesOrder.DURATION -> appString(R.string.duration)
    }

internal fun SinglesOrder.directionLabel(descending: Boolean): String {
    val detail = when (this) {
        SinglesOrder.ADDED -> if (descending) appString(R.string.newest_first) else appString(R.string.oldest_first)
        SinglesOrder.TITLE -> if (descending) appString(R.string.title_desc) else appString(R.string.title_asc)
        SinglesOrder.DURATION -> if (descending) appString(R.string.longest_first) else appString(R.string.shortest_first)
    }
    val direction = if (descending) appString(R.string.descending) else appString(R.string.ascending)
    return appString(R.string.sort_direction, direction, detail)
}

internal fun SinglesSort.sort(rows: List<SingleFileRow>): List<SingleFileRow> {
    var comparator = when (order) {
        SinglesOrder.ADDED -> compareBy<SingleFileRow> { it.file.addedAt }
        SinglesOrder.TITLE -> compareBy<SingleFileRow> { it.file.titleSortKey }
        SinglesOrder.DURATION -> compareBy<SingleFileRow> { it.file.durationMs }
    }
    if (descending) comparator = comparator.reversed()
    if (order == SinglesOrder.DURATION) {
        // 未知时长在两个方向下都沉底，不能直接反转整个列表。
        comparator = compareBy<SingleFileRow> { it.file.durationMs == null }.then(comparator)
    }
    return rows.sortedWith(comparator.thenBy { it.file.id })
}
