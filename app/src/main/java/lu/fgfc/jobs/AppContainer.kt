package lu.fgfc.jobs

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import lu.fgfc.jobs.data.db.AppDatabase
import lu.fgfc.jobs.data.export.ExportManager
import lu.fgfc.jobs.data.remote.NetworkStatus
import lu.fgfc.jobs.data.remote.PageFetcher
import lu.fgfc.jobs.data.repo.JobRepository
import lu.fgfc.jobs.data.repo.SettingsRepository
import lu.fgfc.jobs.domain.ScanController
import lu.fgfc.jobs.domain.ScanEngine
import lu.fgfc.jobs.work.ScanScheduler

/** Hand-rolled dependency container: one instance per process, no DI framework needed. */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }
    val settings: SettingsRepository by lazy { SettingsRepository(appContext) }
    val repository: JobRepository by lazy { JobRepository(database) }
    val networkStatus: NetworkStatus by lazy { NetworkStatus(appContext) }
    val exportManager: ExportManager by lazy { ExportManager(appContext, settings) }
    val scheduler: ScanScheduler by lazy { ScanScheduler(appContext) }

    private val fetcher: PageFetcher by lazy { PageFetcher() }
    private val engine: ScanEngine by lazy { ScanEngine(database, fetcher, settings) }

    val scanController: ScanController by lazy {
        ScanController(appContext, engine, repository, settings, networkStatus, applicationScope)
    }
}
