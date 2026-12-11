package lu.fgfc.jobs.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import lu.fgfc.jobs.R
import lu.fgfc.jobs.debug.DebugLog
import lu.fgfc.jobs.domain.ScanProgress
import lu.fgfc.jobs.i18n.LocaleHelper
import lu.fgfc.jobs.ui.common.ProgressTexts
import lu.fgfc.jobs.domain.ScanSummary
import lu.fgfc.jobs.ui.MainActivity

/** Local notifications only. Nothing is sent anywhere. */
object Notifications {

    const val CHANNEL_RESULTS = "scan_results"
    const val CHANNEL_PROGRESS = "scan_progress"
    const val EXTRA_OPEN_TAB = "open_tab"
    const val TAB_NEW = "NEW"
    const val TAB_CHANGED = "CHANGED"

    const val ID_NEW_JOBS = 4711
    const val ID_SCAN_SERVICE = 4712
    const val ID_BACKGROUND_WORK = 4713

    fun ensureChannels(appContext: Context) {
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        val context = LocaleHelper.localized(appContext)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_RESULTS,
                context.getString(R.string.notification_channel_scan),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_scan_desc)
                setShowBadge(true)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_PROGRESS,
                context.getString(R.string.notification_channel_progress),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_progress_desc)
                setShowBadge(false)
            }
        )
    }

    private fun openAppIntent(context: Context, tab: String?, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (tab != null) putExtra(EXTRA_OPEN_TAB, tab)
        }
        return PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Ongoing notification of a running scan: percentage in the title, step and remaining time in
     * the text, and the elapsed time as a running clock ([background] = periodic scan, no cancel).
     */
    fun scanNotification(context: Context, progress: ScanProgress?, background: Boolean): Notification {
        val c = LocaleHelper.localized(context)
        val now = System.currentTimeMillis()
        val base = c.getString(if (background) R.string.notif_background_running else R.string.notif_scan_running)
        val title = progress?.let { "$base · ${ProgressTexts.percent(c, it)}" } ?: base
        val text = progress?.let {
            ProgressTexts.headline(c, it) + " · " + ProgressTexts.remaining(c, it, now)
        } ?: c.getString(if (background) R.string.notif_background_text else R.string.progress_starting)
        return progressNotification(context, title, text, progress?.fraction, !background, progress?.startedAt)
    }

    /** Ongoing notification of a running scan (foreground service / long running worker). */
    fun progressNotification(
        context: Context,
        title: String,
        text: String? = null,
        fraction: Float? = null,
        withCancel: Boolean = true,
        startedAt: Long? = null
    ): Notification {
        ensureChannels(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_fgfc)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent(context, null, 1))
        if (startedAt != null) builder.setWhen(startedAt).setShowWhen(true).setUsesChronometer(true)
        if (fraction == null) builder.setProgress(0, 0, true)
        else builder.setProgress(100, (fraction * 100).toInt().coerceIn(0, 100), false)
        if (withCancel) {
            val cancel = PendingIntent.getService(
                context, 2,
                Intent(context, ScanService::class.java).setAction(ScanService.ACTION_CANCEL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, LocaleHelper.localized(context).getString(R.string.common_cancel), cancel)
        }
        return builder.build()
    }

    fun updateProgress(context: Context, id: Int, notification: Notification) {
        if (!canPost(context)) return
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    /**
     * Posts "FGFC: N neue Stellen" (and optionally changed offers). Never posts when nothing
     * relevant happened. [newTitles] are listed in the expanded notification.
     */
    fun notifyResult(
        context: Context,
        summary: ScanSummary,
        newTitles: List<String>,
        includeChanged: Boolean
    ) {
        val newCount = summary.newCount + summary.reappearedCount
        val changed = if (includeChanged) summary.changedCount else 0
        if (newCount <= 0 && changed <= 0) return
        if (!canPost(context)) {
            DebugLog.w("Benachrichtigung", "Keine Berechtigung für Benachrichtigungen – Ergebnis nicht gemeldet.")
            return
        }
        ensureChannels(context)

        val c = LocaleHelper.localized(context)
        val title = when {
            newCount > 0 -> c.getString(if (newCount == 1) R.string.notif_new_one else R.string.notif_new_many, newCount)
            else -> c.getString(if (changed == 1) R.string.notif_changed_one else R.string.notif_changed_many, changed)
        }
        val text = buildString {
            if (newTitles.isNotEmpty()) append(newTitles.take(3).joinToString(" · "))
            else append(c.getString(R.string.notif_tap_to_open))
            if (changed > 0 && newCount > 0) append("  ").append(c.getString(R.string.notif_plus_changed, changed))
        }
        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        newTitles.take(7).forEach { style.addLine(it) }
        if (newTitles.size > 7) style.setSummaryText(c.getString(R.string.notif_more, newTitles.size - 7))
        if (newTitles.isEmpty()) style.addLine(text)

        val notification = NotificationCompat.Builder(context, CHANNEL_RESULTS)
            .setSmallIcon(R.drawable.ic_stat_fgfc)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(style)
            .setNumber(newCount)
            .setContentIntent(openAppIntent(context, if (newCount > 0) TAB_NEW else TAB_CHANGED, 3))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(ID_NEW_JOBS, notification) }
            .onSuccess { DebugLog.i("Benachrichtigung", "Gemeldet: $title") }
            .onFailure { DebugLog.w("Benachrichtigung", "Benachrichtigung fehlgeschlagen", it) }
    }

    fun cancelAll(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(ID_SCAN_SERVICE) }
        runCatching { NotificationManagerCompat.from(context).cancel(ID_BACKGROUND_WORK) }
    }

    fun canPost(context: Context): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }
}
