package lu.fgfc.jobs.parser

import lu.fgfc.jobs.data.parser.CareerGroupNormalizer
import lu.fgfc.jobs.data.parser.ExternalDetailParser
import lu.fgfc.jobs.data.parser.LinkKind
import lu.fgfc.jobs.data.parser.UrlNormalizer
import lu.fgfc.jobs.domain.JobQuery
import lu.fgfc.jobs.domain.SnapshotDiff
import lu.fgfc.jobs.domain.WorkloadKind
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HelpersTest {

    @Test
    fun careerGroups() {
        assertEquals("B1", CareerGroupNormalizer.normalize("Groupe de traitement B1"))
        assertEquals("C1", CareerGroupNormalizer.normalize("Groupe d'indemnité C1"))
        assertEquals("C2bis", CareerGroupNormalizer.normalize("Groupe de traitement C2bis"))
        assertEquals("B1", CareerGroupNormalizer.normalize("Carrière B1"))
        assertEquals("A2", CareerGroupNormalizer.normalize("Groupe de traitement A2"))
        assertEquals("Carrière E", CareerGroupNormalizer.normalize("Carrière E"))
        assertEquals("H3bis", CareerGroupNormalizer.normalize("Carrière H3 bis"))
        assertEquals("Carrière A", CareerGroupNormalizer.normalize("Carrière A"))
        assertEquals("Kollektivvertrag", CareerGroupNormalizer.normalize("Convention collectif SAS"))
        assertEquals("Kollektivvertrag", CareerGroupNormalizer.normalize("Convention collectif de l'Etat"))
        assertNull(CareerGroupNormalizer.normalize("défini sur base des dossiers de candidature"))
        assertNull(CareerGroupNormalizer.normalize("contrat d'étudiant"))
        assertNull(CareerGroupNormalizer.normalize(""))
        assertTrue(CareerGroupNormalizer.sortKey("A1") < CareerGroupNormalizer.sortKey("B1"))
        assertTrue(CareerGroupNormalizer.sortKey("C2bis") < CareerGroupNormalizer.sortKey("Carrière A"))
    }

    @Test
    fun workloadKinds() {
        assertEquals(WorkloadKind.FULL_TIME, WorkloadKind.of("Tâche à temps plein"))
        assertEquals(WorkloadKind.FULL_TIME, WorkloadKind.of("40 heures par semaine"))
        assertEquals(WorkloadKind.PART_TIME, WorkloadKind.of("16 heures par semaine"))
        assertEquals(WorkloadKind.PART_TIME, WorkloadKind.of("Tâche à temps partiel (60%)"))
        assertEquals(WorkloadKind.OTHER, WorkloadKind.of("temps plein ou temps partiel"))
        assertEquals(WorkloadKind.OTHER, WorkloadKind.of("Autre"))
    }

    @Test
    fun deadlines() {
        assertEquals(LocalDate.of(2026, 11, 14), JobQuery.parseDeadline("14/11/2026"))
        assertEquals(LocalDate.of(2026, 1, 5), JobQuery.parseDeadline("5.1.2026"))
        assertNull(JobQuery.parseDeadline("dès que possible"))
    }

    @Test
    fun contractBuckets() {
        assertEquals("CDD", JobQuery.contractBucket("CDD 12 mois"))
        assertEquals("CDI", JobQuery.contractBucket("CDI"))
        assertEquals("Contrat étudiant", JobQuery.contractBucket("contrat d'étudiant"))
    }

    @Test
    fun employerDisplay() {
        assertEquals("Administration communale Mamer", JobQuery.prettyEmployer("ADMINISTRATION COMMUNALE MAMER"))
        assertEquals("Administration communale Bous-Waldbredimus", JobQuery.prettyEmployer("ADMINISTRATION COMMUNALE BOUS-WALDBREDIMUS"))
        assertEquals("Sicona", JobQuery.prettyEmployer("SICONA"))
    }

    @Test
    fun urls() {
        assertEquals(
            "https://app.skeeled.com/offer/c/6aad1dc4b9a9f0a39718f690",
            UrlNormalizer.canonicalize("https://app.skeeled.com/offer/c/6aad1dc4b9a9f0a39718f690?language=lb&show_description=true")
        )
        assertEquals("https://mersch.lu", UrlNormalizer.canonicalize("https://www.mersch.lu/"))
        assertFalse(UrlNormalizer.isSpecific("https://mersch.lu"))
        assertTrue(UrlNormalizer.isSpecific("https://jobs.mamer.lu?ref=2610FCDCS"))
        assertTrue(UrlNormalizer.isSpecific("https://app.skeeled.com/s/gO2tTNiU"))
        assertEquals("https://example.lu/x", UrlNormalizer.absolute("//example.lu/x"))
        assertEquals("https://www.fgfc.lu/fr-lu/jobs/a", UrlNormalizer.absolute("a", "https://www.fgfc.lu/fr-lu/jobs/"))
        assertNull(UrlNormalizer.absolute("javascript:void(0)"))
        assertEquals(LinkKind.PDF, UrlNormalizer.kindOf("https://bouswaldbredimus.lu/documents/2026/10/x.pdf/"))
        assertEquals(LinkKind.NONE, UrlNormalizer.kindOf(null))
    }

    @Test
    fun suspiciousDrop() {
        assertFalse(SnapshotDiff.isSuspiciousDrop(0, 0))
        assertFalse(SnapshotDiff.isSuspiciousDrop(5, 0))
        assertFalse(SnapshotDiff.isSuspiciousDrop(53, 40))
        assertFalse(SnapshotDiff.isSuspiciousDrop(20, 10))
        assertTrue(SnapshotDiff.isSuspiciousDrop(20, 9))
        assertTrue(SnapshotDiff.isSuspiciousDrop(53, 3))
    }

    @Test
    fun externalPageText() {
        val html = javaClass.classLoader!!.getResourceAsStream("skeeled_offer.html")!!.use {
            Jsoup.parse(it, "UTF-8", "https://app.skeeled.com/offer/c/1")
        }
        val d = ExternalDetailParser().parse(html)
        val text = d.description!!
        assertTrue(text.contains("Date de fermeture 25/10/2026"))
        assertTrue(text.contains("• Service hivernal"))
        assertTrue(text.contains("Profil"))
        assertFalse(text.contains("ne doit pas apparaître"))
        assertFalse(text.contains("Accueil"))
        assertEquals("personnel@niederanven.lu", d.contactEmail)
        assertEquals("+35234110", d.contactPhone)
        assertTrue(d.pageTitle!!.startsWith("Salarié(e) pour le service"))
    }
}
