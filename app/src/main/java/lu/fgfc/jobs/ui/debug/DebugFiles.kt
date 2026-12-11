package lu.fgfc.jobs.ui.debug

import lu.fgfc.jobs.BuildConfig
import lu.fgfc.jobs.R
import lu.fgfc.jobs.i18n.L10n

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lu.fgfc.jobs.debug.DebugLog
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Share / save helpers for the debug protocol files. */
object DebugFiles {

    private fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun share(context: Context, file: File?) {
        if (file == null || !file.exists()) {
            Toast.makeText(context, L10n.get(R.string.debug_none_current), Toast.LENGTH_SHORT).show()
            return
        }
        DebugLog.flush()
        runCatching {
            val uri = uriFor(context, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "${BuildConfig.APP_NAME} – ${file.name}")
                clipData = ClipData.newRawUri(file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, L10n.get(R.string.menu_debug_share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            DebugLog.i("Debug", "Protokoll ${file.name} über Teilen-Dialog ausgegeben.")
        }.onFailure {
            DebugLog.w("Debug", "Teilen fehlgeschlagen", it)
            Toast.makeText(context, L10n.get(R.string.debug_share_failed, it.message.orEmpty()), Toast.LENGTH_LONG).show()
        }
    }

    fun open(context: Context, file: File) {
        DebugLog.flush()
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uriFor(context, file), "text/plain")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, L10n.get(R.string.debug_no_viewer), Toast.LENGTH_LONG).show()
        }
    }

    /** Copies [file] to a document the user picked with "Speichern unter …". */
    suspend fun copyTo(context: Context, file: File?, target: Uri): String = withContext(Dispatchers.IO) {
        if (file == null || !file.exists()) return@withContext L10n.get(R.string.debug_none_current)
        DebugLog.flush()
        runCatching {
            context.contentResolver.openOutputStream(target, "wt")?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: error("Zieldatei konnte nicht geöffnet werden")
            DebugLog.i("Debug", "Protokoll ${file.name} gespeichert nach $target")
            L10n.get(R.string.debug_saved)
        }.getOrElse {
            DebugLog.w("Debug", "Speichern fehlgeschlagen", it)
            L10n.get(R.string.debug_save_failed, it.message.orEmpty())
        }
    }

    /** Packs all protocol files into one ZIP in the cache and returns it. */
    suspend fun zipAll(context: Context): File? = withContext(Dispatchers.IO) {
        DebugLog.flush()
        val files = DebugLog.listFiles(context)
        if (files.isEmpty()) return@withContext null
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val zip = File(dir, "FGFC_Debug_Protokolle.zip")
        runCatching {
            ZipOutputStream(zip.outputStream()).use { zos ->
                files.forEach { f ->
                    zos.putNextEntry(ZipEntry(f.name))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            zip
        }.getOrNull()
    }

    fun shareZip(context: Context, zip: File) {
        runCatching {
            val uri = uriFor(context, zip)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, L10n.get(R.string.debug_zip_subject, BuildConfig.APP_NAME))
                clipData = ClipData.newRawUri(zip.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, L10n.get(R.string.debug_share_zip)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
