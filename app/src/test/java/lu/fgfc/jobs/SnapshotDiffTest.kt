package lu.fgfc.jobs

import lu.fgfc.jobs.domain.ChangeState
import lu.fgfc.jobs.domain.SnapshotDiff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotDiffTest {

    private fun diff(
        current: Map<String, String>,
        previous: Map<String, String>,
        known: Set<String> = previous.keys,
        isBaseline: Boolean = false,
        markAllNew: Boolean = false
    ) = SnapshotDiff.compute(current, previous, known, isBaseline, markAllNew)

    @Test
    fun `classifies new changed unchanged and removed`() {
        val result = diff(
            current = mapOf("a" to "h1", "b" to "h2-neu", "c" to "h3"),
            previous = mapOf("a" to "h1", "b" to "h2-alt", "d" to "h4"),
            known = setOf("a", "b", "d")
        )
        assertEquals(ChangeState.UNCHANGED, result.states["a"])
        assertEquals(ChangeState.CHANGED, result.states["b"])
        assertEquals(ChangeState.NEW, result.states["c"])
        assertEquals(listOf("d"), result.removed)
        assertEquals(1, result.newCount)
        assertEquals(1, result.changedCount)
        assertEquals(1, result.unchangedCount)
        assertEquals(1, result.removedCount)
    }

    @Test
    fun `an offer known from an earlier scan but absent last time counts as reappeared, not new`() {
        val result = diff(
            current = mapOf("a" to "h1"),
            previous = emptyMap(),
            known = setOf("a")
        )
        assertEquals(ChangeState.REAPPEARED, result.states["a"])
        assertEquals(0, result.newCount)
        assertEquals(1, result.reappearedCount)
    }

    @Test
    fun `an offer that reappears with different content is still reappeared`() {
        val result = diff(
            current = mapOf("a" to "anders"),
            previous = emptyMap(),
            known = setOf("a")
        )
        assertEquals(ChangeState.REAPPEARED, result.states["a"])
    }

    @Test
    fun `the first scan only establishes the baseline and marks nothing as new`() {
        val result = diff(
            current = mapOf("a" to "h1", "b" to "h2"),
            previous = emptyMap(),
            known = emptySet(),
            isBaseline = true
        )
        assertEquals(0, result.newCount)
        assertEquals(2, result.unchangedCount)
        assertTrue(result.states.values.all { it == ChangeState.BASELINE })
        assertTrue(result.removed.isEmpty())
    }

    @Test
    fun `the opt-in setting makes the first scan report every offer as new`() {
        val result = diff(
            current = mapOf("a" to "h1", "b" to "h2"),
            previous = emptyMap(),
            known = emptySet(),
            isBaseline = true,
            markAllNew = true
        )
        assertEquals(2, result.newCount)
        assertTrue(result.states.values.all { it == ChangeState.NEW })
    }

    @Test
    fun `an identical crawl produces no change at all`() {
        val snapshot = mapOf("a" to "h1", "b" to "h2", "c" to "h3")
        val result = diff(current = snapshot, previous = snapshot)
        assertEquals(3, result.unchangedCount)
        assertEquals(0, result.newCount + result.changedCount + result.reappearedCount + result.removedCount)
    }

    @Test
    fun `completeness tolerance accepts small drift and rejects large gaps`() {
        assertEquals(5, SnapshotDiff.toleranceFor(286))
        assertEquals(2, SnapshotDiff.toleranceFor(10))

        assertFalse(SnapshotDiff.isSuspiciouslyIncomplete(286, 286))
        assertFalse("Eine Stelle, die während des Crawls verschwindet, darf nicht stören",
            SnapshotDiff.isSuspiciouslyIncomplete(286, 283))
        assertTrue("Eine fehlende Seite muss auffallen", SnapshotDiff.isSuspiciouslyIncomplete(286, 266))
        assertTrue(SnapshotDiff.isSuspiciouslyIncomplete(286, 0))
        assertFalse("Ohne gemeldete Gesamtzahl kann nicht geprüft werden",
            SnapshotDiff.isSuspiciouslyIncomplete(null, 12))
    }
}
