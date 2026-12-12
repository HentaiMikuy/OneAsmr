package com.oneasmr.app.ui.singles

import com.oneasmr.app.R
import com.oneasmr.app.appString

/** 排序字段与方向分开，切换字段时沿用原有的默认方向。 */
enum class SinglesOrder(private val labelRes: Int, val defaultDescending: Boolean) {
    ADDED(R.string.added_date, true),
    TITLE(R.string.title, false),
    DURATION(R.string.duration, true),
    ;

    val label: String get() = appString(labelRes)

    fun directionLabel(descending: Boolean): String {
        val detail = when (this) {
            ADDED -> if (descending) appString(R.string.newest_first) else appString(R.string.oldest_first)
            TITLE -> if (descending) appString(R.string.title_desc) else appString(R.string.title_asc)
            DURATION -> if (descending) appString(R.string.longest_first) else appString(R.string.shortest_first)
        }
        val direction = if (descending) appString(R.string.descending) else appString(R.string.ascending)
        return appString(R.string.sort_direction, direction, detail)
    }
}

/** 与原有排序一样仅在会话内保存；字段与方向作为同一份状态更新。 */
internal data class SinglesSort(
    val order: SinglesOrder = SinglesOrder.ADDED,
    val descending: Boolean = order.defaultDescending,
) {
    /** 重复选择当前字段时反转方向，新字段使用其默认方向。 */
    fun select(newOrder: SinglesOrder): SinglesSort =
        if (newOrder == order) copy(descending = !descending) else SinglesSort(newOrder)

    fun sort(rows: List<SingleFileRow>): List<SingleFileRow> {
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
}
