package lu.fgfc.jobs

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.runBlocking
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.domain.ScanUiState
import lu.fgfc.jobs.work.BackgroundScanWorker
import lu.fgfc.jobs.work.ScanService
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

/**
 * Exercises the foreground service and the WorkManager worker against the live fgfc.lu page
 * (when the test machine has internet; otherwise the scan ends as FAILED, which must also be handled).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class BackgroundComponentsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun markOnline() {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
    }

    @Test
    fun foregroundServiceRunsAScanToTheEnd() {
        val container = FgfcJobsApp.container(context)
        val controller = Robolectric.buildService(ScanService::class.java, Intent(context, ScanService::class.java))
            .create()
            .startCommand(0, 1)
        val deadline = System.currentTimeMillis() + 90_000
        while (container.scanController.state.value !is ScanUiState.Finished && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(200)
        }
        val state = container.scanController.state.value
        assertTrue("Scan did not finish: $state", state is ScanUiState.Finished)
        val summary = (state as ScanUiState.Finished).summary
        println("SERVICE-SCAN>> ${summary.status} jobs=${summary.jobsParsed} error=${summary.errorMessage}")
        controller.destroy()
        DebugLog.flush()
        val log = DebugLog.currentFile!!.readText()
        assertTrue(log.contains("Vordergrunddienst"))
        assertTrue(log.contains("Scan #${summary.scanId}"))
    }

    @Test
    fun workerRunsAndReportsAResult() {
        markOnline()
        val worker = TestListenableWorkerBuilder<BackgroundScanWorker>(context).build()
        val result = runBlocking { worker.doWork() }
        println("WORKER>> $result")
        assertTrue(result is ListenableWorker.Result.Success || result is ListenableWorker.Result.Retry)
        DebugLog.flush()
        val log = DebugLog.currentFile!!.readText()
        assertTrue(log.contains("Hintergrundscan ausgelöst"))
        println(log.lines().filter { "Hintergrund" in it || "HTTP" in it || "Scan#" in it }.take(40).joinToString("\n"))
    }
}
