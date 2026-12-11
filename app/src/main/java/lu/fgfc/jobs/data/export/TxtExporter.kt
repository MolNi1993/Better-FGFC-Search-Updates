package lu.fgfc.jobs.data.export

import lu.fgfc.jobs.BuildConfig
import lu.fgfc.jobs.R
import lu.fgfc.jobs.i18n.L10n

/** UTF-8 plain-text export of the currently displayed list. */
object TxtExporter {

    fun render(document: ExportDocument): String = buildString {
        appendLine("${BuildConfig.APP_NAME} – ${document.title}")
        document.headerLines.forEach { appendLine(it) }
        appendLine()
        appendLine("=".repeat(60))
        appendLine()
        if (document.jobs.isEmpty()) {
            appendLine(L10n.get(R.string.export_empty))
            return@buildString
        }
        document.jobs.forEachIndexed { i, job ->
            appendLine("${job.index}. ${job.title}")
            job.compactFields.forEach { field ->
                appendLine("   ${field.label}: ${singleLine(field.value)}")
            }
            appendLine("   URL: ${job.url}")
            if (job.detailSections.isNotEmpty()) {
                appendLine()
                job.detailSections.forEach { section ->
                    appendLine("   ${section.label}:")
                    section.value.lineSequence().forEach { line ->
                        if (line.isNotBlank()) appendLine("      ${line.trim()}")
                    }
                }
            }
            if (i < document.jobs.size - 1) {
                appendLine()
                appendLine("---")
                appendLine()
            }
        }
    }

    private fun singleLine(value: String): String =
        value.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" / ")
}
