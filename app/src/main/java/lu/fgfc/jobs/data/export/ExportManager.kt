package lu.fgfc.jobs.data.export

import lu.fgfc.jobs.R
import lu.fgfc.jobs.i18n.L10n

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lu.fgfc.jobs.data.repo.SettingsRepository
import java.io.File

sealed interface ExportResult {
    data class Success(val uri: Uri, val displayName: String, val location: String) : ExportResult
    data class Failure(val message: String) : ExportResult
}

/**
 * Writes exports either into the folder the user picked through the Storage Access Framework
 * (permission persisted) or, as a fallback, into the app's own files directory.
 */
class ExportManager(
    private val context: Context,
    private val settings: SettingsRepository
) {

    suspend fun writeText(fileName: String, content: String): ExportResult =
        write(fileName, "text/plain", content.toByteArray(Charsets.UTF_8))

    suspend fun writePdf(fileName: String, bytes: ByteArray): ExportResult =
        write(fileName, "application/pdf", bytes)

    private suspend fun write(fileName: String, mime: String, bytes: ByteArray): ExportResult =
        withContext(Dispatchers.IO) {
            val treeUri = settings.current.outputTreeUri
            if (treeUri != null) {
                val result = runCatching { writeToTree(Uri.parse(treeUri), fileName, mime, bytes) }
                result.getOrNull()?.let { return@withContext it }
            }
            runCatching { writeToAppFolder(fileName, bytes) }
                .getOrElse { ExportResult.Failure(L10n.get(R.string.export_error_write, it.message.orEmpty())) }
        }

    private fun writeToTree(treeUri: Uri, fileName: String, mime: String, bytes: ByteArray): ExportResult {
        val tree = DocumentFile.fromTreeUri(context, treeUri)
            ?: return ExportResult.Failure(L10n.get(R.string.export_error_folder_gone))
        if (!tree.canWrite()) {
            return ExportResult.Failure(L10n.get(R.string.export_error_no_rights))
        }
        tree.findFile(fileName)?.delete()
        val file = tree.createFile(mime, fileName)
            ?: return ExportResult.Failure(L10n.get(R.string.export_error_create))
        context.contentResolver.openOutputStream(file.uri)?.use { it.write(bytes) }
            ?: return ExportResult.Failure(L10n.get(R.string.export_error_open))
        return ExportResult.Success(file.uri, fileName, tree.name ?: L10n.get(R.string.export_chosen_folder))
    }

    private fun writeToAppFolder(fileName: String, bytes: ByteArray): ExportResult {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return ExportResult.Success(uri, fileName, L10n.get(R.string.export_app_folder))
    }

    fun shareIntent(uri: Uri, mime: String, subject: String): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    fun openIntent(uri: Uri, mime: String): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    companion object {
        /** e.g. FGFC_Neu_2026-10-23_0730.txt */
        fun fileName(kind: String, timestamp: Long, extension: String): String =
            "FGFC_${kind}_${Dates.fileStamp(timestamp)}.$extension"
    }
}
