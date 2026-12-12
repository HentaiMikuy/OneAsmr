package com.oneasmr.app.data.stats

import com.oneasmr.app.data.local.KeySpec
import com.oneasmr.app.data.local.ListeningSession
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

/**
 * Portable history only. No folder grants, media, settings or database files.
 * All fields are required so an unrelated JSON file can never be treated as a backup.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ListeningBackupFile(
    val format: String,
    val version: Int,
    val savedAt: Long,
    val sessions: List<ListeningSession>,
) {
    init {
        require(format == FORMAT && version == VERSION && savedAt > 0)
        require(sessions.isNotEmpty())
        val ids = HashSet<String>()
        // Stats splits sessions at each hour. Reject bogus time ranges before they
        // can turn a tiny, malformed file into years of work in the calculator.
        var remaining = TimeUnit.DAYS.toMillis(365L * 150)
        for (row in sessions) {
            require(row.id.isNotBlank() && ids.add(row.id))
            val key = requireNotNull(KeySpec.parseTrackKey(row.trackKey))
            require(row.workId == KeySpec.workId(key.sourceScope, key.rjCode))
            require(row.startedAt in 0L until MAX_TIMESTAMP && row.endedAt in (row.startedAt + 1)..MAX_TIMESTAMP)
            require(row.durationMs == row.endedAt - row.startedAt && row.durationMs in 1L..remaining)
            remaining -= row.durationMs
        }
    }

    fun write(output: OutputStream) = Json.encodeToStream(this, output)

    /** Only retire a previous snapshot if the new one preserves all of its history. */
    fun includes(previous: ListeningBackupFile): Boolean {
        val current = sessions.associateBy { it.id }
        return previous.sessions.all { old ->
            val row = current[old.id] ?: return@all false
            row.durationMs >= old.durationMs &&
                row.copy(durationMs = old.durationMs, endedAt = old.endedAt) == old
        }
    }

    companion object {
        private const val FORMAT = "OneAsmr.listening"
        private const val VERSION = 1
        private const val MAX_TIMESTAMP = 32_503_680_000_000L // 3000-01-01 UTC
        private const val MAX_BYTES = 32 * 1024 * 1024

        fun snapshot(rows: List<ListeningSession>, now: Long): ListeningBackupFile? {
            val played = rows.filter { it.durationMs > 0 }
            return if (played.isEmpty()) null else ListeningBackupFile(FORMAT, VERSION, now, played)
        }

        fun read(input: InputStream): ListeningBackupFile {
            // SAF providers may omit the size or report an inaccurate value.
            val bounded = object : FilterInputStream(input) {
                var remaining = MAX_BYTES

                override fun read(): Int = super.read().also {
                    if (it >= 0) require(--remaining >= 0)
                }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                    super.read(buffer, offset, minOf(length, remaining + 1)).also {
                        if (it > 0) {
                            remaining -= it
                            require(remaining >= 0)
                        }
                    }
            }
            return Json.decodeFromStream(bounded)
        }
    }
}
