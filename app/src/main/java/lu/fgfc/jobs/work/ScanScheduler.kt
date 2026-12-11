package lu.fgfc.jobs.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import lu.fgfc.jobs.debug.DebugLog
import java.util.concurrent.TimeUnit

/** Keeps the periodic WorkManager job in line with the settings. */
class ScanScheduler(private val context: Context) {

    /**
     * @param reschedule true when the user changed the interval: the new rhythm then starts now.
     *                   false (app start) keeps an already planned next run.
     */
    fun apply(enabled: Boolean, intervalHours: Int, reschedule: Boolean = false) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(UNIQUE_NAME)
            DebugLog.i("Planung", "Hintergrundscan abgemeldet.")
            return
        }
        val hours = intervalHours.coerceIn(1, 24).toLong()
        val flexMinutes = (hours * 60 / 4).coerceAtLeast(15)
        val request = PeriodicWorkRequestBuilder<BackgroundScanWorker>(hours, TimeUnit.HOURS, flexMinutes, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 20, TimeUnit.MINUTES)
            .addTag(UNIQUE_NAME)
            .build()
        val policy = if (reschedule) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.UPDATE
        wm.enqueueUniquePeriodicWork(UNIQUE_NAME, policy, request)
        DebugLog.i("Planung", "Hintergrundscan geplant: alle $hours h (Flex $flexMinutes min, Richtlinie ${policy.name}).")
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
    }

    /** State of the periodic job, incl. the next planned run (if Android reports one). */
    fun observe(): Flow<WorkInfo?> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(UNIQUE_NAME).map { it.firstOrNull() }

    private companion object {
        const val UNIQUE_NAME = "fgfc-background-scan"
    }
}
