package com.oneasmr.app.data.stats

import com.oneasmr.app.data.local.ListeningSession
import java.io.ByteArrayOutputStream
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningBackupFileTest {
    private val session = ListeningSession(
        id = "first",
        trackKey = "local:RJ123456:1",
        workId = "local:RJ123456",
        trackTitle = "第一曲\nRain \"night\"",
        workTitle = "雨の音 🌧️",
        startedAt = 86_399_000L,
        endedAt = 86_401_000L,
        durationMs = 2_000L,
    )
    private val second = session.copy(
        id = "second",
        trackKey = "single:12:1",
        workId = "single:12",
        workTitle = "field recording",
    )
    private val now = 86_500_000L

    private fun snapshot(vararg rows: ListeningSession) =
        checkNotNull(ListeningBackupFile.snapshot(rows.toList(), now))

    private fun encode(backup: ListeningBackupFile): ByteArray =
        ByteArrayOutputStream().apply { backup.write(this) }.toByteArray()

    @Test
    fun `restored sessions reproduce every chart without the original library`() {
        val original = snapshot(session, second)
        val restored = ListeningBackupFile.read(encode(original).inputStream())
        assertEquals(original, restored)
        assertEquals(
            ListeningStatsCalculator.calculate(original.sessions, now, ZoneOffset.UTC),
            ListeningStatsCalculator.calculate(restored.sessions, now, ZoneOffset.UTC),
        )
    }

    @Test
    fun `empty or just started playback never produces a replacement file`() {
        val empty = session.copy(endedAt = session.startedAt, durationMs = 0L)
        assertNull(ListeningBackupFile.snapshot(emptyList(), now))
        assertNull(ListeningBackupFile.snapshot(listOf(empty), now))
        assertEquals(listOf(second), snapshot(empty, second).sessions)
    }

    @Test
    fun `only a complete superset may replace an earlier snapshot`() {
        val previous = snapshot(session, second)
        val longer = session.copy(endedAt = session.endedAt + 1, durationMs = session.durationMs + 1)
        assertTrue(snapshot(second, longer).includes(previous))
        assertFalse(previous.includes(snapshot(longer)))
        assertFalse(snapshot(session).includes(previous))
        assertFalse(snapshot(session.copy(workTitle = "changed"), second).includes(previous))
    }

    @Test
    fun `corrupt or incompatible files fail before merging`() {
        val valid = encode(snapshot(session)).decodeToString()
        for (bad in listOf(
            "{}",
            valid.dropLast(1),
            valid.replace("OneAsmr.listening", "unrelated"),
            valid.replace("\"version\":1", "\"version\":2"),
            valid.replace("\"durationMs\":2000", "\"durationMs\":9999"),
            valid.replace("\"workId\":\"local:RJ123456\"", "\"workId\":\"wrong\""),
        )) {
            assertTrue(runCatching { ListeningBackupFile.read(bad.byteInputStream()) }.isFailure)
        }
        assertTrue(runCatching { snapshot(session, session) }.isFailure)
        assertTrue(runCatching { snapshot(session.copy(endedAt = Long.MAX_VALUE)) }.isFailure)
    }
}
