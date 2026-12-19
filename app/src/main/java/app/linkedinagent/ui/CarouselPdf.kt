package app.linkedinagent.ui

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import app.linkedinagent.workflow.WorkflowOutput
import java.io.File
import java.io.FileOutputStream

/**
 * Writes the carousel the repo's li-carousel skill describes: 1080 by 1350 (4:5), one slide
 * per page, an accent colour, no text under 28px and the author's name in a corner.
 * The app builds the PDF locally; the user shares or uploads it.
 */
object CarouselPdf {

    private const val PAGE_WIDTH = 1080
    private const val PAGE_HEIGHT = 1350
    private const val MARGIN = 90f
    private const val ACCENT = 0xFF0A66C2.toInt()

    fun write(context: Context, output: WorkflowOutput, author: String): File {
        val blocks = output.blocks.filter { it.displayBody.isNotBlank() }
        require(blocks.isNotEmpty()) { "No slide copy to render" }
        val directory = File(context.cacheDir, "carousel").apply { mkdirs() }
        val file = File(directory, "linkedin-carousel.pdf")

        val document = PdfDocument()
        val bodyPaint = TextPaint().apply {
            isAntiAlias = true
            color = Color.rgb(26, 32, 38)
            textSize = 42f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val labelPaint = TextPaint().apply {
            isAntiAlias = true
            color = ACCENT
            textSize = 32f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val titlePaint = TextPaint().apply {
            isAntiAlias = true
            color = Color.rgb(16, 24, 32)
            textSize = 64f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val footerPaint = TextPaint().apply {
            isAntiAlias = true
            color = Color.rgb(110, 122, 132)
            textSize = 28f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }

        blocks.forEachIndexed { index, block ->
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create()
            val page: PdfDocument.Page = document.startPage(pageInfo)
            val canvas: Canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 18f, Paint().apply { color = ACCENT })

            var y = MARGIN + 30f
            val label = block.label.ifBlank { if (index == 0) "1" else "${index + 1}" }
            y += draw(canvas, label.uppercase(), labelPaint, (PAGE_WIDTH - 2 * MARGIN).toInt(), MARGIN, y)
            y += 22f

            val title = block.title.ifBlank { if (index == 0) output.summary.ifBlank { label } else "" }
            if (title.isNotBlank()) {
                val paint = if (index == 0) TextPaint(titlePaint).apply { textSize = 82f } else titlePaint
                y += draw(canvas, title, paint, (PAGE_WIDTH - 2 * MARGIN).toInt(), MARGIN, y)
                y += 34f
            }
            draw(canvas, block.displayBody, bodyPaint, (PAGE_WIDTH - 2 * MARGIN).toInt(), MARGIN, y)

            val footer = buildString {
                if (author.isNotBlank()) append(author)
                if (author.isNotBlank()) append("   ·   ")
                append("${index + 1}/${blocks.size}")
            }
            canvas.drawText(footer, MARGIN, PAGE_HEIGHT - 52f, footerPaint)
            document.finishPage(page)
        }

        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        return file
    }

    private fun draw(canvas: Canvas, text: String, paint: TextPaint, width: Int, x: Float, y: Float): Int {
        if (text.isBlank()) return 0
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(10f, 1f)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return layout.height
    }

    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }
}
