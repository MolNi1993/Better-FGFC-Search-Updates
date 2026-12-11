package lu.fgfc.jobs.data.export

import lu.fgfc.jobs.R
import lu.fgfc.jobs.i18n.L10n

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream

/**
 * A4 PDF export rendered locally with android.graphics.pdf – no third-party library, no network.
 *
 * Text is laid out with StaticLayout, which gives correct wrapping for French and German special
 * characters, and paragraphs are split across pages line by line so nothing is ever cut off.
 */
object PdfExporter {

    // A4 at 72 dpi.
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_LEFT = 44f
    private const val MARGIN_RIGHT = 44f
    private const val MARGIN_TOP = 48f
    private const val MARGIN_BOTTOM = 56f

    fun render(document: ExportDocument): ByteArray {
        val pdf = PdfDocument()
        val writer = Writer(pdf)
        try {
            writer.startPage()
            writer.paragraph(document.title, Styles.title)
            document.headerLines.forEach { writer.paragraph(it, Styles.subtitle) }
            writer.space(6f)
            writer.rule()
            writer.space(10f)

            if (document.jobs.isEmpty()) {
                writer.paragraph(L10n.get(R.string.export_empty), Styles.body)
            }

            document.jobs.forEach { job ->
                writer.keepTogetherHint(70f)
                writer.paragraph("${job.index}. ${job.title}", Styles.heading)
                writer.space(2f)
                job.compactFields.forEach { field ->
                    writer.labelled(field.label, field.value)
                }
                writer.labelled("URL", job.url, Styles.link)
                if (job.detailSections.isNotEmpty()) {
                    writer.space(4f)
                    job.detailSections.forEach { section ->
                        writer.paragraph(section.label, Styles.sectionHeading, indent = 10f)
                        section.value.lineSequence()
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .forEach { writer.paragraph(it, Styles.body, indent = 18f) }
                        writer.space(3f)
                    }
                }
                writer.space(8f)
                writer.rule(light = true)
                writer.space(8f)
            }
            writer.finish()
            val out = ByteArrayOutputStream()
            pdf.writeTo(out)
            return out.toByteArray()
        } finally {
            pdf.close()
        }
    }

    private object Styles {
        val title = paint(19f, Typeface.DEFAULT_BOLD, Color.rgb(0x14, 0x2C, 0x46))
        val subtitle = paint(10.5f, Typeface.DEFAULT, Color.rgb(0x4A, 0x55, 0x60))
        val heading = paint(13f, Typeface.DEFAULT_BOLD, Color.rgb(0x14, 0x2C, 0x46))
        val sectionHeading = paint(10.5f, Typeface.DEFAULT_BOLD, Color.rgb(0x25, 0x35, 0x45))
        val label = paint(10f, Typeface.DEFAULT_BOLD, Color.rgb(0x4A, 0x55, 0x60))
        val body = paint(10f, Typeface.DEFAULT, Color.rgb(0x1A, 0x1C, 0x1E))
        val link = paint(9.5f, Typeface.DEFAULT, Color.rgb(0x12, 0x4E, 0x8C))
        val footer = paint(8.5f, Typeface.DEFAULT, Color.rgb(0x77, 0x80, 0x88))

        private fun paint(size: Float, typeface: Typeface, color: Int) = TextPaint().apply {
            this.textSize = size
            this.typeface = typeface
            this.color = color
            isAntiAlias = true
        }
    }

    private class Writer(private val pdf: PdfDocument) {
        private var page: PdfDocument.Page? = null
        private var pageNumber = 0
        private var y = MARGIN_TOP
        private val contentWidth = PAGE_WIDTH - MARGIN_LEFT - MARGIN_RIGHT
        private val bottomLimit = PAGE_HEIGHT - MARGIN_BOTTOM

        fun startPage() {
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            page = pdf.startPage(info)
            y = MARGIN_TOP
        }

        private fun endPage() {
            val current = page ?: return
            val text = L10n.get(R.string.export_page, pageNumber)
            val paint = Styles.footer
            val width = paint.measureText(text)
            current.canvas.drawText(
                text,
                PAGE_WIDTH - MARGIN_RIGHT - width,
                (PAGE_HEIGHT - MARGIN_BOTTOM + 30f),
                paint
            )
            pdf.finishPage(current)
            page = null
        }

        private fun newPage() {
            endPage()
            startPage()
        }

        /** Starts a new page when less than [needed] points are left, to avoid orphan headings. */
        fun keepTogetherHint(needed: Float) {
            if (y + needed > bottomLimit && y > MARGIN_TOP + 1f) newPage()
        }

        fun space(height: Float) {
            if (y + height > bottomLimit) newPage() else y += height
        }

        fun rule(light: Boolean = false) {
            val current = page ?: run { startPage(); page!! }
            val paint = Paint().apply {
                color = if (light) Color.rgb(0xDD, 0xE1, 0xE6) else Color.rgb(0xB6, 0xBF, 0xC8)
                strokeWidth = if (light) 0.6f else 1f
            }
            if (y + 4f > bottomLimit) newPage()
            val canvasPage = page ?: current
            canvasPage.canvas.drawLine(MARGIN_LEFT, y, PAGE_WIDTH - MARGIN_RIGHT, y, paint)
            y += 4f
        }

        fun labelled(label: String, value: String, valuePaint: TextPaint = Styles.body) {
            val lines = value.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            paragraph("$label:", Styles.label, indent = 10f)
            if (lines.isEmpty()) return
            lines.forEach { paragraph(it, valuePaint, indent = 20f) }
        }

        /**
         * Draws [text], wrapping it to the content width and continuing on the next page when it no
         * longer fits. Only whole lines are drawn per page, so no glyph is ever clipped.
         */
        fun paragraph(text: String, paint: TextPaint, indent: Float = 0f) {
            if (text.isBlank()) return
            if (page == null) startPage()
            val width = (contentWidth - indent).toInt().coerceAtLeast(40)
            var remaining = text
            var guard = 0
            while (remaining.isNotEmpty() && guard++ < 2000) {
                val layout = layoutFor(remaining, paint, width)
                var lines = 0
                var height = 0
                for (i in 0 until layout.lineCount) {
                    val lineBottom = layout.getLineBottom(i)
                    if (y + lineBottom > bottomLimit) break
                    lines = i + 1
                    height = lineBottom
                }
                if (lines == 0) {
                    // Not even one line fits on the current page.
                    if (y <= MARGIN_TOP + 1f) {
                        // Degenerate case (page too small): draw the first line anyway.
                        lines = 1
                        height = layout.getLineBottom(0)
                    } else {
                        newPage()
                        continue
                    }
                }
                val current = page ?: break
                val canvas = current.canvas
                canvas.save()
                canvas.translate(MARGIN_LEFT + indent, y)
                canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
                layout.draw(canvas)
                canvas.restore()
                y += height + 1.5f

                val consumed = layout.getLineEnd(lines - 1)
                if (consumed <= 0) break
                remaining = remaining.substring(consumed)
                if (remaining.isNotEmpty()) newPage()
            }
        }

        private fun layoutFor(text: String, paint: TextPaint, width: Int): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(1.5f, 1f)
                .setIncludePad(false)
                .build()

        fun finish() {
            endPage()
        }
    }
}
