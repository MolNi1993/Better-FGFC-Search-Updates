package lu.fgfc.jobs

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import lu.fgfc.jobs.data.db.AppDatabase
import lu.fgfc.jobs.data.remote.PageFetcher
import lu.fgfc.jobs.data.repo.SettingsRepository
import lu.fgfc.jobs.domain.ChangeState
import lu.fgfc.jobs.domain.ScanEngine
import lu.fgfc.jobs.domain.ScanStatus
import lu.fgfc.jobs.domain.ScanTrigger
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jsoup.Jsoup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * End-to-end test of a scan: real parser, real Room database, real diff – only the network is
 * replaced by an interceptor that serves captured pages.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class ScanEngineIntegrationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var engine: ScanEngine
    private var board: String = ""

    private fun resource(name: String): String =
        javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes().toString(Charsets.UTF_8) }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        lu.fgfc.jobs.i18n.L10n.init(context)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        board = resource("fgfc_jobs_2026-10-23.html")
        val skeeled = resource("skeeled_offer.html")
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.toString()
            val (type, body) = when {
                url.startsWith("https://www.fgfc.lu/") -> "text/html; charset=utf-8" to board
                url.contains(".pdf") -> "application/pdf" to "%PDF-1.7"
                url.contains("skeeled.com") -> "text/html; charset=utf-8" to skeeled
                else -> "text/html; charset=utf-8" to "<html><body><main><p>${"Texte de l'offre. ".repeat(10)}</p></main></body></html>"
            }
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody(type.toMediaType()))
                .build()
        }.build()
        val settings = SettingsRepository(context)
        settings.update { it.copy(politeDelayMs = 300, markAllNewOnFirstImport = false, fetchDetailsOnBaseline = false) }
        engine = ScanEngine(db, PageFetcher(client), settings)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun baselineThenDiffThenFailureLeavesDataIntact() = runBlocking {
        // 1. Baseline
        val first = engine.runScan(ScanTrigger.MANUAL) {}
        assertEquals(ScanStatus.SUCCESS, first.status)
        assertTrue(first.isBaseline)
        assertEquals(53, first.jobsParsed)
        assertEquals(0, first.newCount)
        assertEquals(53, db.jobDao().allJobs().count { it.active })

        // 2. FGFC changes: one offer removed, one deadline changed, one new Skeeled offer.
        val doc = Jsoup.parse(board, "https://www.fgfc.lu/fr-lu/jobs/")
        val cards = doc.select("div.JobBigBox")
        val removedTitle = cards[0].selectFirst("p.heading")!!.text()
        cards[0].remove()
        cards[1].selectFirst("div.application-deadline-box i:containsOwn(/2026)")!!.text("30/11/2026")
        val added = cards[2].clone()
        added.selectFirst("p.heading")!!.text("Rédacteur (m/f/d) – NOUVEAU")
        added.select("a[href]").attr("href", "https://app.skeeled.com/s/NEWJOB01")
        cards[2].after(added)
        board = doc.outerHtml()

        val second = engine.runScan(ScanTrigger.BACKGROUND) {}
        assertEquals(second.errorMessage, ScanStatus.SUCCESS, second.status)
        assertEquals(1, second.newCount)
        assertEquals(1, second.changedCount)
        assertEquals(1, second.removedCount)
        assertEquals(53 - 1 + 1, second.jobsParsed)
        assertEquals(2, second.detailsFetched)

        val jobs = db.jobDao().allJobs()
        val newJob = jobs.single { it.title == "Rédacteur (m/f/d) – NOUVEAU" }
        assertEquals(ChangeState.NEW.name, newJob.lastChangeState)
        val removed = jobs.single { it.title == removedTitle }
        assertEquals(false, removed.active)
        assertEquals(ChangeState.REMOVED.name, removed.lastChangeState)
        val detail = db.jobDao().findOne(newJob.identityKey)!!.detail
        assertNotNull(detail)
        assertTrue(detail!!.description!!.contains("Service hivernal"))
        val changed = jobs.single { it.lastChangeState == ChangeState.CHANGED.name }
        val changedDetail = db.jobDao().findOne(changed.identityKey)!!.detail!!
        assertTrue(changedDetail.note!!.contains("PDF"))
        assertEquals(listOf("Rédacteur (m/f/d) – NOUVEAU"), db.jobDao().titlesOf(second.scanId, listOf("NEW", "REAPPEARED")))

        // 3. Broken markup: scan fails, nothing changes.
        val activeBefore = db.jobDao().allJobs().count { it.active }
        board = resource("fgfc_structure_broken.html")
        val third = engine.runScan(ScanTrigger.MANUAL) {}
        assertEquals(ScanStatus.FAILED, third.status)
        assertEquals(activeBefore, db.jobDao().allJobs().count { it.active })

        // 4. Only a few offers: implausible drop, treated as incomplete, nothing changes.
        val partial = Jsoup.parse(resource("fgfc_jobs_2026-10-23.html"), "https://www.fgfc.lu/fr-lu/jobs/")
        partial.select("div.JobBigBox").drop(5).forEach { it.remove() }
        board = partial.outerHtml()
        val fourth = engine.runScan(ScanTrigger.MANUAL) {}
        assertEquals(ScanStatus.INCOMPLETE, fourth.status)
        assertEquals(activeBefore, db.jobDao().allJobs().count { it.active })
        assertEquals(second.scanId, db.scanDao().lastSuccessful()!!.scanId)
    }
}
