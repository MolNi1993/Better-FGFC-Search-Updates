package lu.fgfc.jobs.domain

import kotlin.math.abs
import kotlin.math.max

/** Outcome of comparing the current crawl against the last fully successful snapshot. */
data class DiffResult(
    val states: Map<String, ChangeState>,
    val removed: List<String>
) {
    val newCount: Int get() = states.count { it.value == ChangeState.NEW }
    val changedCount: Int get() = states.count { it.value == ChangeState.CHANGED }
    val reappearedCount: Int get() = states.count { it.value == ChangeState.REAPPEARED }
    val unchangedCount: Int
        get() = states.count { it.value == ChangeState.UNCHANGED || it.value == ChangeState.BASELINE }
    val removedCount: Int get() = removed.size
}

/**
 * The comparison rule of the app, kept free of Android and I/O so it can be unit tested.
 *
 * Definitions (section 7 of the specification):
 *  - NEW        = in the current snapshot, never seen before at all
 *  - REAPPEARED = known from an earlier scan, absent from the previous snapshot, present again now
 *  - CHANGED    = in both snapshots, different content hash
 *  - UNCHANGED  = in both snapshots, identical content hash
 *  - REMOVED    = in the previous snapshot, absent now
 */
object SnapshotDiff {

    fun compute(
        /** identityKey -> contentHash of the crawl that just finished. */
        current: Map<String, String>,
        /** identityKey -> contentHash of the last fully successful scan. */
        previous: Map<String, String>,
        /** Every identityKey the database has ever stored, used to tell NEW from REAPPEARED. */
        knownKeys: Set<String>,
        isBaseline: Boolean,
        markAllNewOnBaseline: Boolean
    ): DiffResult {
        val states = LinkedHashMap<String, ChangeState>(current.size)
        for ((key, hash) in current) {
            val previousHash = previous[key]
            states[key] = when {
                isBaseline -> if (markAllNewOnBaseline) ChangeState.NEW else ChangeState.BASELINE
                previousHash == null && !knownKeys.contains(key) -> ChangeState.NEW
                previousHash == null -> ChangeState.REAPPEARED
                previousHash != hash -> ChangeState.CHANGED
                else -> ChangeState.UNCHANGED
            }
        }
        val removed = previous.keys.filterNot { current.containsKey(it) }
        return DiffResult(states, removed)
    }

    /** Tolerance used by the completeness check: 2 % of the reported total, at least 2 offers. */
    fun toleranceFor(totalReported: Int): Int = max(MIN_TOLERANCE, totalReported * TOLERANCE_PERCENT / 100)

    /**
     * True when the gap between what the site reported and what was actually parsed is large enough
     * that the scan must be treated as possibly incomplete.
     */
    fun isSuspiciouslyIncomplete(totalReported: Int?, parsed: Int): Boolean {
        if (totalReported == null) return false
        return abs(totalReported - parsed) > toleranceFor(totalReported)
    }

    /**
     * FGFC publishes no total count. A scan that suddenly returns far fewer offers than the last
     * successful one is therefore treated as possibly incomplete: more than half of the offers
     * vanishing at once (with at least [DROP_MIN_PREVIOUS] known before) is not plausible.
     */
    fun isSuspiciousDrop(previousCount: Int, currentCount: Int): Boolean {
        if (previousCount < DROP_MIN_PREVIOUS) return false
        return currentCount * 100 < previousCount * (100 - DROP_PERCENT)
    }

    const val DROP_MIN_PREVIOUS = 10
    const val DROP_PERCENT = 50

    const val MIN_TOLERANCE = 2
    const val TOLERANCE_PERCENT = 2
}
