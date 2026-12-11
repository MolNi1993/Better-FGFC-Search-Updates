package lu.fgfc.jobs.parser

import lu.fgfc.jobs.data.parser.FgfcListParser
import lu.fgfc.jobs.data.parser.LinkKind
import lu.fgfc.jobs.data.parser.UrlNormalizer
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs against the real FGFC job board as captured on 23 October 2026. */
class FgfcListParserTest {

    private fun load(name: String, base: String = "https://www.fgfc.lu/fr-lu/jobs/"): Document {
        val stream = javaClass.classLoader!!.getResourceAsStream(name) ?: error("missing fixture $name")
        return stream.use { Jsoup.parse(it, "UTF-8", base) }
    }

    private val result by lazy { FgfcListParser().parse(load("fgfc_jobs_2026-10-23.html")) }

    @Test
    fun readsEveryOfferOfTheLivePage() {
        assertEquals(53, result.jobs.size)
        assertNull(result.structureProblem)
        assertNull("FGFC shows everything on one page", result.nextPageUrl)
    }

    @Test
    fun identitiesAreUnique() {
        val keys = result.jobs.map { it.identityKey }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun readsAllLabelledFields() {
        val job = result.jobs.first { it.title == "1 Poste Conciergerie (M/F/D)" }
        assertEquals("Ouest", job.region)
        assertEquals("ADMINISTRATION COMMUNALE MAMER", job.employer)
        assertEquals("Administration communale", job.sector)
        assertEquals("Conciergerie", job.service)
        assertEquals("Salarié manuel", job.status)
        assertEquals("Convention collective", job.careerGroupRaw)
        assertEquals("Kollektivvertrag", job.normalizedCareerGroup)
        assertEquals("Tâche à temps plein", job.workload)
        assertEquals("CDI", job.contractType)
        assertEquals("1", job.vacancies)
        assertEquals("23/10/2026", job.applicationDeadline)
        assertEquals("https://jobs.mamer.lu?ref=2610FCDCS", job.linkUrl)
        assertEquals("https://jobs.mamer.lu?ref=2610FCDCS", job.applyUrl)
        assertTrue(job.extraFields.isEmpty())
        assertEquals(64, job.contentHash.length)
    }

    @Test
    fun emptyValuesStayNull() {
        // "Groupe de traitement" without text and "poste(s) vacant(s)" without number.
        val job = result.jobs.first { it.title.startsWith("Accompagnateur Pédibus") }
        assertNull(job.careerGroupRaw)
        assertNull(job.vacancies)
        assertEquals("31/12/2026", job.applicationDeadline)
        assertEquals(LinkKind.SKEELED, UrlNormalizer.kindOf(job.linkUrl))
    }

    @Test
    fun cardsWithoutLinkUseTitleIdentity() {
        val linkless = result.jobs.filter { it.linkUrl == null }
        assertEquals(2, linkless.size)
        linkless.forEach {
            assertTrue(it.identityKey, it.identityKey.contains("|t:"))
            assertTrue(it.warnings.any { w -> w.contains("Kein Link") })
        }
    }

    @Test
    fun sameTitleDifferentEmployerAreDifferentOffers() {
        val b1 = result.jobs.filter { it.title == "FONCTIONNAIRE B1 (M/F/D)" }
        assertEquals(2, b1.size)
        assertTrue(b1[0].identityKey != b1[1].identityKey)
        b1.forEach { assertEquals("B1", it.normalizedCareerGroup) }
    }

    @Test
    fun homepageLinksFallBackToTitleIdentity() {
        val job = result.jobs.first { it.title == "SALARIE CARRIERE E (M/F/D)" }
        assertEquals("https://www.mersch.lu", job.linkUrl)
        assertTrue(job.identityKey.contains("|t:"))
    }

    @Test
    fun pdfLinksAreRecognised() {
        val job = result.jobs.first { it.title.startsWith("2 instructeurs de natation") }
        assertEquals(LinkKind.PDF, UrlNormalizer.kindOf(job.linkUrl))
        assertEquals("2", job.vacancies)
    }

    @Test
    fun offerWithoutDeadlineBoxHasNoDeadline() {
        val job = result.jobs.first { it.title == "SALARIE (M/F/D)" }
        assertNull(job.applicationDeadline)
        assertNull(job.service)
    }

    @Test
    fun hashIsStableAndContentSensitive() {
        val again = FgfcListParser().parse(load("fgfc_jobs_2026-10-23.html"))
        assertEquals(result.jobs.map { it.contentHash }, again.jobs.map { it.contentHash })

        val doc = load("fgfc_jobs_2026-10-23.html")
        doc.select("div.application-deadline-box i:containsOwn(23/10/2026)").first()!!.text("30/10/2026")
        val changed = FgfcListParser().parse(doc)
        val before = result.jobs.associate { it.identityKey to it.contentHash }
        val diff = changed.jobs.count { before[it.identityKey] != it.contentHash }
        assertEquals(1, diff)
    }

    @Test
    fun changedMarkupIsAStructureProblem() {
        val r = FgfcListParser().parse(load("fgfc_structure_broken.html"))
        assertTrue(r.jobs.isEmpty())
        assertNotNull(r.structureProblem)
    }

    @Test
    fun maintenancePageIsAStructureProblem() {
        val r = FgfcListParser().parse(load("fgfc_maintenance.html"))
        assertTrue(r.jobs.isEmpty())
        assertNotNull(r.structureProblem)
    }

    @Test
    fun emptyBoardIsNotAnError() {
        val r = FgfcListParser().parse(load("fgfc_empty_board.html"))
        assertTrue(r.jobs.isEmpty())
        assertNull(r.structureProblem)
    }
}
