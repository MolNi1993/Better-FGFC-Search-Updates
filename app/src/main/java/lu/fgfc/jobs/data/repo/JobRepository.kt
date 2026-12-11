package lu.fgfc.jobs.data.repo

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import lu.fgfc.jobs.data.db.SeenJobEntity
import lu.fgfc.jobs.data.db.AppDatabase
import lu.fgfc.jobs.data.db.JobWithDetail
import lu.fgfc.jobs.data.db.LogEntryEntity
import lu.fgfc.jobs.data.db.ScanEntity
import lu.fgfc.jobs.domain.ChangeState
import java.time.LocalDate
import java.time.ZoneId

/** Read access to the local dataset plus the few write operations the UI needs. */
class JobRepository(private val db: AppDatabase) {

    fun observeJobs(): Flow<List<JobWithDetail>> = db.jobDao().observeAll()

    fun observeJob(identityKey: String): Flow<JobWithDetail?> = db.jobDao().observeOne(identityKey)

    /** identityKey -> time the user opened the offer. */
    fun observeSeen(): Flow<Map<String, Long>> =
        db.seenDao().observeAll().map { list -> list.associate { it.identityKey to it.seenAt } }

    suspend fun markSeen(identityKey: String) =
        db.seenDao().upsert(SeenJobEntity(identityKey, System.currentTimeMillis()))

    suspend fun markUnseen(identityKey: String) = db.seenDao().delete(identityKey)

    fun observeActiveCount(): Flow<Int> = db.jobDao().observeActiveCount()

    fun observeLastSuccessfulScan(): Flow<ScanEntity?> = db.scanDao().observeLastSuccessful()

    fun observeRecentScans(limit: Int = 100): Flow<List<ScanEntity>> = db.scanDao().observeRecent(limit)

    fun observeLogs(scanId: Long): Flow<List<LogEntryEntity>> = db.logDao().observeForScan(scanId)

    suspend fun logsFor(scanId: Long): List<LogEntryEntity> = db.logDao().forScan(scanId)

    suspend fun scanById(scanId: Long): ScanEntity? = db.scanDao().findById(scanId)

    suspend fun lastSuccessfulScan(): ScanEntity? = db.scanDao().lastSuccessful()

    suspend fun titlesOf(scanId: Long, states: List<ChangeState>): List<String> =
        db.jobDao().titlesOf(scanId, states.map { it.name })

    /** True when a fully successful scan already happened on the current calendar day. */
    suspend fun hasSuccessfulScanToday(zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val startOfDay = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        val startOfNextDay = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return db.scanDao().countSuccessfulBetween(startOfDay, startOfNextDay) > 0
    }

    /** Closes scan rows that were left in RUNNING state by a killed process. */
    suspend fun recoverInterruptedScans() {
        db.scanDao().failAllRunning(
            System.currentTimeMillis(),
            "Der Scan wurde durch ein Beenden des Prozesses unterbrochen. " +
                "Der vorherige Datenbestand blieb unverändert."
        )
    }

    /** Full reset. Only ever called after an explicit confirmation dialog. */
    suspend fun resetEverything() {
        db.withTransaction {
            db.logDao().deleteAll()
            db.seenDao().deleteAll()
            db.scanDao().deleteAllSnapshots()
            db.scanDao().deleteAllScans()
            db.jobDao().deleteAll()
        }
    }
}
