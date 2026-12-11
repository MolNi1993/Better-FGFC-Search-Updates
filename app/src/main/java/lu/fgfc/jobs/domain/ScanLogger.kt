package lu.fgfc.jobs.domain

import lu.fgfc.jobs.data.db.LogDao
import lu.fgfc.jobs.data.db.LogEntryEntity
import lu.fgfc.jobs.debug.DebugLog

/**
 * Buffered debug log for one scan. Everything a scan does — every URL, HTTP status, per-page count,
 * retry, parser warning and stack trace — ends up here and stays available in the scan history.
 * Every entry is mirrored into the session file of [DebugLog].
 */
class ScanLogger(
    private val logDao: LogDao,
    private val scanId: Long,
    private val now: () -> Long
) {
    private val buffer = ArrayList<LogEntryEntity>(64)
    private val collectedWarnings = ArrayList<String>()

    val warnings: List<String> get() = collectedWarnings.toList()

    suspend fun debug(message: String) = add("DEBUG", message)
    suspend fun info(message: String) = add("INFO", message)

    suspend fun warn(message: String) {
        if (collectedWarnings.size < MAX_TRACKED_WARNINGS) collectedWarnings += message
        add("WARN", message)
    }

    suspend fun error(message: String, throwable: Throwable? = null) {
        val text = if (throwable == null) message else "$message\n${throwable.stackTraceToString()}"
        if (collectedWarnings.size < MAX_TRACKED_WARNINGS) collectedWarnings += message
        add("ERROR", text)
    }

    private suspend fun add(level: String, message: String) {
        DebugLog.write(level, "Scan#$scanId", message, null)
        buffer += LogEntryEntity(scanId = scanId, timestamp = now(), level = level, message = message)
        if (buffer.size >= FLUSH_AT) flush()
    }

    suspend fun flush() {
        if (buffer.isEmpty()) return
        val copy = ArrayList(buffer)
        buffer.clear()
        runCatching { logDao.insertAll(copy) }
    }

    private companion object {
        const val FLUSH_AT = 25
        const val MAX_TRACKED_WARNINGS = 200
    }
}
