package app.linkedinagent.desktop

import app.linkedinagent.workflow.WorkflowOutput
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.Locale
import javax.imageio.ImageIO

/**
 * Desktop carousel PDF. It follows the repo's li-carousel skill: 1080 by 1350 (4:5), one slide
 * per page, an accent colour, and the author's name in a corner. Slides are drawn as images and
 * packed into one PDF, so it works on any computer with no extra library.
 */
object CarouselPdf {

    private const val PAGE_WIDTH = 1080
    private const val PAGE_HEIGHT = 1350
    private const val MARGIN = 90
    private val ACCENT = Color(0x0A, 0x66, 0xC2)

    /** Writes one PDF page per slide and returns the file bytes. */
    fun write(output: WorkflowOutput, author: String): ByteArray {
        val blocks = output.blocks.filter { it.displayBody.isNotBlank() }
        require(blocks.isNotEmpty()) { "No slide copy to render" }
        val pages = blocks.mapIndexed { index, block ->
            val label = block.label.ifBlank { "${index + 1}" }
            val title = block.title.ifBlank { if (index == 0) output.summary.ifBlank { label } else "" }
            renderSlide(
                label = label.uppercase(Locale.ROOT),
                title = title,
                body = block.displayBody,
                footer = buildString {
                    if (author.isNotBlank()) append(author).append("   \u00b7   ")
                    append("${index + 1}/${blocks.size}")
                },
                bigTitle = index == 0,
            )
        }
        return buildPdf(pages)
    }

    private fun renderSlide(label: String, title: String, body: String, footer: String, bigTitle: Boolean): BufferedImage {
        val image = BufferedImage(PAGE_WIDTH, PAGE_HEIGHT, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color.WHITE
        g.fillRect(0, 0, PAGE_WIDTH, PAGE_HEIGHT)
        g.color = ACCENT
        g.fillRect(0, 0, PAGE_WIDTH, 18)

        val width = PAGE_WIDTH - 2 * MARGIN
        var y = MARGIN + 30
        y += drawWrapped(g, label, Font(Font.SANS_SERIF, Font.BOLD, 32), Color(0x0A, 0x66, 0xC2), MARGIN, y, width)
        y += 22
        if (title.isNotBlank()) {
            val size = if (bigTitle) 76 else 60
            y += drawWrapped(g, title, Font(Font.SANS_SERIF, Font.BOLD, size), Color(0x10, 0x18, 0x20), MARGIN, y, width)
            y += 34
        }
        drawWrapped(g, body, Font(Font.SANS_SERIF, Font.PLAIN, 42), Color(0x1A, 0x20, 0x26), MARGIN, y, width)

        g.font = Font(Font.SANS_SERIF, Font.PLAIN, 28)
        g.color = Color(0x6E, 0x7A, 0x84)
        g.drawString(footer, MARGIN, PAGE_HEIGHT - 52)
        g.dispose()
        return image
    }

    /** Draws text with a fixed line height and returns the height used. */
    private fun drawWrapped(g: Graphics2D, text: String, font: Font, color: Color, x: Int, y: Int, width: Int): Int {
        if (text.isBlank()) return 0
        g.font = font
        g.color = color
        val metrics = g.fontMetrics
        val lineHeight = metrics.height + 8
        var cursor = y
        for (paragraph in text.split('\n')) {
            if (paragraph.isBlank()) {
                cursor += lineHeight
                continue
            }
            val line = StringBuilder()
            for (word in paragraph.split(' ')) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (metrics.stringWidth(candidate) <= width) {
                    line.setLength(0)
                    line.append(candidate)
                } else {
                    if (line.isNotEmpty()) {
                        g.drawString(line.toString(), x, cursor + metrics.ascent)
                        cursor += lineHeight
                        line.setLength(0)
                    }
                    line.append(word)
                }
            }
            if (line.isNotEmpty()) {
                g.drawString(line.toString(), x, cursor + metrics.ascent)
                cursor += lineHeight
            }
        }
        return cursor - y
    }

    /** Minimal PDF writer: each page holds one full-size JPEG image (DCTDecode). */
    private fun buildPdf(images: List<BufferedImage>): ByteArray {
        val jpegs = images.map { image ->
            val out = ByteArrayOutputStream()
            ImageIO.write(image, "jpg", out)
            out.toByteArray()
        }
        val out = ByteArrayOutputStream()
        fun text(value: String) = out.write(value.toByteArray(Charsets.ISO_8859_1))

        val offsets = mutableMapOf<Int, Int>()
        fun begin(id: Int) {
            offsets[id] = out.size()
            text("$id 0 obj\n")
        }

        text("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n")
        begin(1)
        text("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        begin(2)
        val kids = jpegs.indices.joinToString(" ") { "${3 + it * 3} 0 R" }
        text("<< /Type /Pages /Kids [$kids] /Count ${jpegs.size} >>\nendobj\n")

        jpegs.forEachIndexed { index, jpeg ->
            val pageId = 3 + index * 3
            val imageId = pageId + 1
            val contentId = pageId + 2
            begin(pageId)
            text(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $PAGE_WIDTH $PAGE_HEIGHT] " +
                    "/Resources << /XObject << /Im0 $imageId 0 R >> >> /Contents $contentId 0 R >>\nendobj\n",
            )
            begin(imageId)
            text(
                "<< /Type /XObject /Subtype /Image /Width $PAGE_WIDTH /Height $PAGE_HEIGHT " +
                    "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpeg.size} >>\nstream\n",
            )
            out.write(jpeg)
            text("\nendstream\nendobj\n")
            val content = "q $PAGE_WIDTH 0 0 $PAGE_HEIGHT 0 0 cm /Im0 Do Q\n"
            begin(contentId)
            text("<< /Length ${content.length} >>\nstream\n$content endstream\nendobj\n")
        }

        val xrefOffset = out.size()
        val total = 3 + jpegs.size * 3
        text("xref\n0 $total\n")
        text("0000000000 65535 f \n")
        for (id in 1 until total) {
            text(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[id] ?: 0))
        }
        text("trailer\n<< /Size $total /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        return out.toByteArray()
    }
}
