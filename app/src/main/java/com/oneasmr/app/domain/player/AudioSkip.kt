package com.oneasmr.app.domain.player

private const val STEP_MS = 5_000L

/** 音频单步跳转只在当前曲目内生效。时长未知时忽略操作，避免跳回开头。 */
enum class AudioSkip(private val deltaMs: Long) {
    BACKWARD(-STEP_MS),
    FORWARD(STEP_MS);

    fun targetMs(positionMs: Long, durationMs: Long): Long? {
        if (durationMs <= 0L) return null
        return (positionMs + deltaMs).coerceIn(0L, durationMs)
    }
}
