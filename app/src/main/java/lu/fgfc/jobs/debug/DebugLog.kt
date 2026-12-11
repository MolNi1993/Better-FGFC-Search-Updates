package lu.fgfc.jobs.debug

import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import lu.fgfc.jobs.BuildConfig
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Session based debug protocol written as plain UTF-8 text files.
 *
 * Every use of the app gets its own file in `files/debug/`:
 *  - a new process (app start, background scan in a fresh process) starts a new file;
 *  - opening the app again after it was left with "App beenden" or after the screen was closed
 *    starts a new file as well (see [onActivityCreated]).
 *
 * Everything worth knowing ends up here: app/device environment, lifecycle, every button press,
 * every HTTP request with status and duration, every scan step, warnings, errors and crashes.
 * Writes are synchronous and flushed per line, so the file is complete even after a crash.
 *
 * Lines are only written while [DebugPolicy] allows it (first 24 h after installation, then the
 * chosen period after each start, or when switched on manually). Outside that window nothing is
 * written and no file is created.
 */
object DebugLog {

    private const val TAG = "FGFCJobs"
    private const val DIR = "debug"
    private const val MAX_FILES = 60
    private const val MAX_TOTAL_BYTES = 25L * 1024 * 1024
    private const val MAX_FILE_BYTES = 8L * 1024 * 1024

    private val FILE_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT)
    private val LINE_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)

    private val lock = Any()
    private var appContext: Context? = null
    private var dir: File? = null
    private var writer: BufferedWriter? = null
    private var appInfo: String = ""

    @Volatile
    var currentFile: File? = null
        private set

    /** Whether the UI has already been shown in the current session file. */
    @Volatile
    private var uiShownInSession = false

    @Volatile
    private var sessionStartedAt = 0L

    /** True while a protocol file is open and lines are being written. */
    val isRecording: Boolean get() = writer != null

    /** Called once from Application.onCreate. */
    fun init(context: Context, appInfo: String) {
        this.appInfo = appInfo
        appContext = context.applicationContext ?: context
        DebugPolicy.init(context)
        dir = File(context.filesDir, DIR).apply { mkdirs() }
        if (DebugPolicy.isActive()) startSession(context, "Prozessstart")
        installCrashHandler()
    }

    /** Opens a new session file and writes its header (only while the protocol is active). */
    fun startSession(context: Context, reason: String) {
        if (!DebugPolicy.isActive()) return
        synchronized(lock) {
            if (dir == null) dir = File(context.filesDir, DIR).apply { mkdirs() }
            startSessionLocked(reason)
        }
    }

    /** Manual instant activation from the settings or the menu. */
    fun setManual(context: Context, on: Boolean) {
        if (on) {
            DebugPolicy.setManual(context, true)
            i("Debug", "Protokoll manuell sofort aktiviert.")
        } else {
            i("Debug", "Manuelle Aktivierung ausgeschaltet.")
            DebugPolicy.setManual(context, false)
            enforcePolicy()
        }
    }

    /** Period after each start in minutes ([DebugPolicy.FOREVER] = permanently). */
    fun setStartMinutes(context: Context, minutes: Int) {
        i("Debug", "Zeitraum nach jedem Start: ${if (minutes == DebugPolicy.FOREVER) "dauerhaft" else "$minutes min"}.")
        DebugPolicy.setStartMinutes(context, minutes)
        enforcePolicy()
    }

    /** Closes the open file at once when the protocol window has ended. */
    fun enforcePolicy() {
        if (DebugPolicy.isActive()) return
        synchronized(lock) {
            closeWriterLocked("Protokollierungszeitraum beendet (${DebugPolicy.describe()}).")
        }
    }

    private fun startSessionLocked(reason: String) {
        closeWriterLocked("Neue Sitzung beginnt ($reason).")
        val d = dir ?: return
        d.mkdirs()
        val now = System.currentTimeMillis()
        sessionStartedAt = now
        uiShownInSession = false
        val stamp = FILE_STAMP.format(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()))
        var file = File(d, "FGFC_Debug_$stamp.txt")
        var n = 2
        while (file.exists()) file = File(d, "FGFC_Debug_${stamp}_$n.txt").also { n++ }
        currentFile = file
        writer = runCatching {
            BufferedWriter(OutputStreamWriter(FileOutputStream(file, true), Charsets.UTF_8))
        }.getOrNull()
        writeRawLocked(header(reason, now))
        pruneLocked()
    }

    /**
     * Called by MainActivity.onCreate. When the UI was already shown in this file (the user closed
     * the app and opened it again while the process survived), a fresh file is started so that
     * each use has its own protocol.
     */
    fun onActivityCreated(context: Context, coldStart: Boolean) {
        if (uiShownInSession && coldStart) startSession(context, "App erneut geöffnet")
        uiShownInSession = true
    }

    fun d(tag: String, message: String) = write("DEBUG", tag, message, null)
    fun i(tag: String, message: String) = write("INFO", tag, message, null)
    fun w(tag: String, message: String, t: Throwable? = null) = write("WARN", tag, message, t)
    fun e(tag: String, message: String, t: Throwable? = null) = write("ERROR", tag, message, t)

    /** Records a user action (button, menu entry, navigation). */
    fun ui(action: String) = write("INFO", "UI", action, null)

    fun write(level: String, tag: String, message: String, t: Throwable?) {
        if (writer == null && !DebugPolicy.isActive()) return
        val text = if (t == null) message else "$message\n${t.stackTraceToString()}"
        runCatching {
            when (level) {
                "ERROR" -> Log.e(TAG, "[$tag] $text")
                "WARN" -> Log.w(TAG, "[$tag] $text")
                "DEBUG" -> Log.d(TAG, "[$tag] $text")
                else -> Log.i(TAG, "[$tag] $text")
            }
        }
        val stamp = LINE_STAMP.format(Instant.now().atZone(ZoneId.systemDefault()))
        val thread = Thread.currentThread().name.take(28)
        val line = buildString {
            append(stamp).append("  ").append(level.padEnd(5)).append("  [").append(tag).append("] ")
            append('(').append(thread).append(") ")
            append(text.replace("\n", "\n" + " ".repeat(34)))
        }
        synchronized(lock) {
            if (!DebugPolicy.isActive()) {
                closeWriterLocked("Protokollierungszeitraum beendet (${DebugPolicy.describe()}).")
                return
            }
            if (writer == null) {
                if (dir == null) appContext?.let { dir = File(it.filesDir, DIR).apply { mkdirs() } }
                startSessionLocked("Protokollierung aktiv (${DebugPolicy.reason()})")
            }
            writeRawLocked(line)
            val f = currentFile
            if (f != null && f.length() > MAX_FILE_BYTES) {
                writeRawLocked("--- Dateigröße überschritten, Protokoll wird in neuer Datei fortgesetzt ---")
                val ui = uiShownInSession
                startSessionLocked("Fortsetzung (Größenlimit von ${MAX_FILE_BYTES / 1024 / 1024} MB erreicht)")
                uiShownInSession = ui
            }
        }
    }

    /** Closes the current session (used by "App beenden"). */
    fun endSession(reason: String) {
        synchronized(lock) { closeWriterLocked(reason) }
    }

    fun flush() {
        synchronized(lock) { runCatching { writer?.flush() } }
    }

    /** All protocol files, newest first. */
    fun listFiles(context: Context): List<File> {
        val d = dir ?: File(context.filesDir, DIR)
        return d.listFiles { f -> f.isFile && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }

    /** Whether [file] is the protocol that is being written right now. */
    fun isOpen(file: File?): Boolean = file != null && file == currentFile && writer != null

    fun delete(file: File): Boolean {
        if (isOpen(file)) return false
        return file.delete()
    }

    fun deleteAllExceptCurrent(context: Context): Int =
        listFiles(context).count { !isOpen(it) && it.delete() }

    // ------------------------------------------------------------------ internals

    private fun header(reason: String, now: Long): String = buildString {
        val zone = ZoneId.systemDefault()
        appendLine("=".repeat(78))
        appendLine("${BuildConfig.APP_NAME} – Debug-Protokoll")
        appendLine("=".repeat(78))
        appendLine("Sitzungsbeginn : ${LINE_STAMP.format(Instant.ofEpochMilli(now).atZone(zone))} ($zone)")
        appendLine("Anlass         : $reason")
        appendLine("App            : $appInfo")
        appendLine("Gerät          : ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}, ${Build.PRODUCT})")
        appendLine("Android        : ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), Build ${Build.DISPLAY}")
        appendLine("Sprache        : ${Locale.getDefault()}")
        appendLine("Prozess-ID     : ${Process.myPid()}")
        appendLine("Protokollierung: ${DebugPolicy.describe(now)}")
        append("=".repeat(78))
    }

    private fun writeRawLocked(text: String) {
        val w = writer ?: return
        runCatching {
            w.write(text)
            w.newLine()
            w.flush()
        }
    }

    private fun closeWriterLocked(reason: String) {
        val w = writer ?: return
        val stamp = LINE_STAMP.format(Instant.now().atZone(ZoneId.systemDefault()))
        val duration = (System.currentTimeMillis() - sessionStartedAt) / 1000
        runCatching {
            w.write("$stamp  INFO   [Sitzung] Sitzung beendet nach ${duration}s: $reason")
            w.newLine()
            w.flush()
            w.close()
        }
        writer = null
    }

    private fun pruneLocked() {
        val d = dir ?: return
        val files = d.listFiles { f -> f.isFile }?.sortedByDescending { it.lastModified() } ?: return
        var total = 0L
        files.forEachIndexed { index, f ->
            total += f.length()
            if (f != currentFile && (index >= MAX_FILES || total > MAX_TOTAL_BYTES)) f.delete()
        }
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                write("ERROR", "ABSTURZ", "Nicht abgefangene Ausnahme im Thread \"${thread.name}\"", throwable)
                endSession("Absturz")
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
