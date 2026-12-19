package com.oneasmr.app.data.local.settings

enum class SinglesOrder(val defaultDescending: Boolean) {
    ADDED(true),
    TITLE(false),
    DURATION(true),
}

/** 单档首页的排序字段与方向一起保存，未设置时按加入时间降序排列。 */
data class SinglesSort(
    val order: SinglesOrder = SinglesOrder.ADDED,
    val descending: Boolean = order.defaultDescending,
) {
    /** 重复选择当前字段时反转方向，新字段使用其默认方向。 */
    fun select(newOrder: SinglesOrder): SinglesSort =
        if (newOrder == order) copy(descending = !descending) else SinglesSort(newOrder)
}
