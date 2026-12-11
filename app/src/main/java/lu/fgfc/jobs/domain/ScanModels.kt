package lu.fgfc.jobs.domain

/** How an offer changed relative to the previous *successful* snapshot. */
enum class ChangeState {
    /** Never seen by this app before. */
    NEW,

    /** Present in the previous snapshot, but its content hash differs. */
    CHANGED,

    /** Known from an earlier scan, absent from the previous snapshot, present again now. */
    REAPPEARED,

    /** Was in the previous snapshot, is gone now. */
    REMOVED,

    /** Present in both snapshots with an identical content hash. */
    UNCHANGED,

    /** Recorded by the very first scan, which only establishes the baseline. */
    BASELINE;

    companion object {
        fun fromName(name: String?): ChangeState =
            entries.firstOrNull { it.name == name } ?: UNCHANGED
    }
}

enum class ScanStatus { RUNNING, SUCCESS, INCOMPLETE, FAILED }

enum class ScanTrigger { MANUAL, AUTO_ON_OPEN, BACKGROUND }

/** Steps of a scan, in order. Each one owns a share of the overall progress bar. */
enum class ScanPhase { STARTING, LOADING_BOARD, COMPARING, DETAILS, SAVING }

/**
 * Live progress of a running scan, rendered by the progress view and the notification.
 * [fraction] is the overall progress (0..1) across all phases; elapsed and remaining time are
 * derived from [startedAt] and, while employer pages are loaded, from [phaseStartedAt].
 */
data class ScanProgress(
    val phase: ScanPhase,
    val startedAt: Long,
    val fraction: Float,
    val pagesLoaded: Int = 0,
    val jobsFound: Int = 0,
    val detailsDone: Int = 0,
    val detailsTotal: Int = 0,
    /** Title of the offer whose employer page is being loaded. */
    val currentTitle: String? = null,
    val phaseStartedAt: Long = startedAt
) {
    val percent: Int get() = (fraction * 100).toInt().coerceIn(0, 100)

    fun elapsedMillis(now: Long): Long = (now - startedAt).coerceAtLeast(0)

    /**
     * Estimated remaining time, or null while there is not enough information yet.
     * While employer pages are loaded the average time per page is used; otherwise the overall
     * rate of progress.
     */
    fun remainingMillis(now: Long): Long? {
        if (phase == ScanPhase.DETAILS && detailsDone > 0 && detailsTotal > detailsDone) {
            val perPage = (now - phaseStartedAt).coerceAtLeast(1).toDouble() / detailsDone
            return (perPage * (detailsTotal - detailsDone)).toLong() + SAVE_ESTIMATE_MS
        }
        val elapsed = elapsedMillis(now)
        if (fraction < 0.05f || elapsed < 1_500) return null
        return (elapsed * (1 - fraction) / fraction).toLong()
    }

    companion object {
        private const val SAVE_ESTIMATE_MS = 1_000L

        /** Share of the bar for each phase. */
        fun loadingFraction(pagesLoaded: Int): Float = (0.04f + 0.02f * pagesLoaded).coerceAtMost(0.15f)
        const val COMPARING_FRACTION = 0.18f
        fun detailsFraction(done: Int, total: Int): Float =
            if (total <= 0) 0.20f else 0.20f + 0.75f * done.toFloat() / total
        const val SAVING_FRACTION = 0.97f

        /** "0:35", "12:04", "1:02:03". Digits stay Western so the value reads the same everywhere. */
        fun formatDuration(millis: Long): String {
            val total = (millis.coerceAtLeast(0) + 500) / 1000
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, s)
            else String.format(java.util.Locale.ROOT, "%d:%02d", m, s)
        }
    }
}

/** Outcome of a finished scan. */
data class ScanSummary(
    val scanId: Long,
    val status: ScanStatus,
    val trigger: ScanTrigger,
    val startedAt: Long,
    val finishedAt: Long,
    val pagesLoaded: Int,
    val jobsParsed: Int,
    val totalReported: Int?,
    val newCount: Int,
    val changedCount: Int,
    val reappearedCount: Int,
    val removedCount: Int,
    val unchangedCount: Int,
    val detailsFetched: Int,
    val isBaseline: Boolean,
    val errorMessage: String?,
    val warnings: List<String>
) {
    val isSuccess: Boolean get() = status == ScanStatus.SUCCESS
}

/** What the UI shows about scanning, shared by every screen. */
sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Running(val progress: ScanProgress) : ScanUiState
    data class Finished(val summary: ScanSummary) : ScanUiState
}
