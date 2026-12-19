package app.linkedinagent.core

/**
 * Local prompt compaction that needs no model and no network. The rules follow the
 * deterministic "tier 1" steps of the token-saving repos listed in NOTICE.md
 * (contextpress, less-tokens, context-compressor, headroom): normalize the structure,
 * drop invisible characters and remove exact repeats. It never drops or rewords content,
 * so the skill instructions and the user's own text stay intact.
 */
object TokenSaver {

    data class Result(val text: String, val charsBefore: Int, val charsAfter: Int) {
        val savedChars: Int get() = (charsBefore - charsAfter).coerceAtLeast(0)
        val savedPercent: Int get() = if (charsBefore <= 0) 0 else savedChars * 100 / charsBefore
        val tokensBefore: Int get() = estimateTokens(charsBefore)
        val tokensAfter: Int get() = estimateTokens(charsAfter)
    }

    /** Rough estimate: about four characters per token. For display, not billing. */
    fun estimateTokens(text: String): Int = estimateTokens(text.length)

    private fun estimateTokens(chars: Int): Int = if (chars <= 0) 0 else (chars + 3) / 4

    fun compress(text: String): Result {
        val before = text.length
        if (text.isBlank()) {
            val empty = text.trim()
            return Result(empty, before, empty.length)
        }
        val lines = ArrayList<String>()
        val seenLines = HashSet<String>()
        for (raw in normalize(text).lines()) {
            val line = raw.trim().replace(MULTI_SPACE, " ")
            if (line.isEmpty()) {
                lines.add("")
                continue
            }
            // Keep the first copy of an exact repeated line. Short lines stay: they can be structure.
            if (line.length >= MIN_REPEAT_LINE && !seenLines.add(line)) continue
            lines.add(line)
        }
        // Collapse blank runs, then drop exact repeated paragraphs in the same way.
        val paragraphs = lines.joinToString("\n")
            .split(BLANK_RUN)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val seenParagraphs = HashSet<String>()
        val kept = paragraphs.filter { paragraph ->
            paragraph.length < MIN_REPEAT_PARAGRAPH || seenParagraphs.add(paragraph)
        }
        val after = kept.joinToString("\n\n")
        return Result(after, before, after.length)
    }

    private fun normalize(text: String): String = text
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace('\t', ' ')
        .replace('\u000C', '\n')
        .replace('\u00A0', ' ')
        .replace(INVISIBLE, "")
        .replace(MULTI_SPACE, " ")

    private val MULTI_SPACE = Regex(" {2,}")
    /** Zero-width space, word joiner, BOM and soft hyphen. ZWNJ is kept: Persian needs it. */
    private val INVISIBLE = Regex("[\u200B\u2060\uFEFF\u00AD]")
    private val BLANK_RUN = Regex("\n[ \t]*\n+")
    private const val MIN_REPEAT_LINE = 8
    private const val MIN_REPEAT_PARAGRAPH = 20
}
