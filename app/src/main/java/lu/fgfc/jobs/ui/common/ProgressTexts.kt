package lu.fgfc.jobs.ui.common

import android.content.Context
import lu.fgfc.jobs.R
import lu.fgfc.jobs.domain.ScanPhase
import lu.fgfc.jobs.domain.ScanProgress

/** Texts of the progress display, shared by the screen and the ongoing notification. */
object ProgressTexts {

    fun headline(context: Context, p: ScanProgress): String = when (p.phase) {
        ScanPhase.STARTING -> context.getString(R.string.progress_starting)
        ScanPhase.LOADING_BOARD ->
            if (p.pagesLoaded == 0) context.getString(R.string.progress_loading_board)
            else context.getString(R.string.progress_loading_page, p.pagesLoaded + 1)
        ScanPhase.COMPARING -> context.getString(R.string.progress_comparing)
        ScanPhase.DETAILS -> context.getString(R.string.progress_details, p.detailsDone + 1, p.detailsTotal)
        ScanPhase.SAVING -> context.getString(R.string.progress_saving)
    }

    fun percent(context: Context, p: ScanProgress): String = context.getString(R.string.progress_percent, p.percent)

    fun elapsed(context: Context, p: ScanProgress, now: Long): String =
        context.getString(R.string.progress_elapsed, ScanProgress.formatDuration(p.elapsedMillis(now)))

    fun remaining(context: Context, p: ScanProgress, now: Long): String =
        p.remainingMillis(now)?.let { context.getString(R.string.progress_remaining, ScanProgress.formatDuration(it)) }
            ?: context.getString(R.string.progress_remaining_unknown)
}
