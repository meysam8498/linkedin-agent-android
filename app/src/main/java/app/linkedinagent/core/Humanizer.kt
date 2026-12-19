package app.linkedinagent.core

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A Kotlin port of the repo's skills/li-human/humanizer.py.
 *
 * It removes hidden characters, em dashes, curly quotes, stock AI words and filler,
 * then scores the text on the same five checks as the Python script:
 * BURSTINESS, SPECIFICITY, SLOP DENSITY, FINGERPRINT and VOICE.
 *
 * The checks are heuristics run on the device. They are not an AI detector.
 */
object Humanizer {

    private const val EM = '\u2014'
    private const val EN = '\u2013'
    private const val ELLIPSIS = '\u2026'
    private const val MASK_OPEN = '\uE000'
    private const val MASK_CLOSE = '\uE001'
    private const val CAP = '\uE002'

    private const val ODD_SPACES = "\u00A0\u2002\u2003\u2004\u2005\u2006\u2007\u2008\u2009\u200A\u202F\u205F\u3000"
    private const val LINE_BREAKS = "\u2028\u2029"
    private const val CURLY_SINGLE = "\u2018\u2019\u201A\u201B\u2032"
    private const val CURLY_DOUBLE = "\u201C\u201D\u201E\u201F\u2033"
    private const val BULLETS = "\u2014\u2013\u2022\u25CF\u25AA\u25E6\u2023"

    private val URL = Regex("""(?:https?://|www\.)\S+|\b[\w-]+(?:\.[\w-]+)+/\S*""")
    private val WORD = Regex("""[A-Za-z0-9][\w'-]*""")
    private val SENTENCE_SPLIT = Regex("""(?<=[.!?])\s+""")
    private val TOKEN = Regex("""(?<![#\w])[A-Za-z][\w'-]*""")
    private val HASHTAG = Regex("""(?<![\w#])#\w+""")

    private val SPELLED = Regex(
        """\b(?:two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|fifteen|twenty|thirty|forty|fifty|""" +
            """sixty|seventy|eighty|ninety|hundred|thousand|million|billion|half|dozen|twice)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val WHEN = Regex(
        """\b(?:january|february|march|april|june|july|august|september|october|november|december|""" +
            """monday|tuesday|wednesday|thursday|friday|saturday|sunday|yesterday|today|tonight)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val CONTRACTION = Regex(
        """\b(?:i'm|i've|i'll|i'd|you're|you've|you'll|we're|we've|we'll|they're|it's|that's|there's|""" +
            """here's|what's|who's|let's|don't|doesn't|didn't|isn't|aren't|wasn't|weren't|can't|couldn't|""" +
            """won't|wouldn't|shouldn't|haven't|hasn't|hadn't)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val SPELLED_OUT = Regex(
        """\b(?:i am|i have|i will|you are|we are|they are|it is|that is|there is|do not|does not|""" +
            """did not|is not|are not|was not|were not|cannot|could not|will not|would not|should not|""" +
            """have not|has not|had not|let us)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val PERSON = Regex("""\b(?:i|me|my|we|our|us|you|your)\b""", RegexOption.IGNORE_CASE)

    private val LOUD_EMOJI = intArrayOf(
        0x1F680, 0x1F525, 0x1F4A1, 0x2728, 0x1F3AF, 0x1F447, 0x2705, 0x1F4C8, 0x1F64C, 0x1F4AF,
    )

    private val data: HumanizerData by lazy { HumanizerData.bundled() }

    // ------------------------------------------------------------------ helpers

    private fun phraseRegex(phrase: String): String {
        val body = phrase.split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
        return "(?<![\\w'])" + body + "(?![\\w'])"
    }

    private fun lineOf(text: String, pos: Int): Int = text.take(pos).count { it == '\n' } + 1

    private fun maskUrls(text: String): Pair<String, List<String>> {
        val found = mutableListOf<String>()
        val masked = URL.replace(text) { match ->
            found.add(match.value)
            "$MASK_OPEN${found.size - 1}$MASK_CLOSE"
        }
        return masked to found
    }

    private fun unmask(text: String, found: List<String>): String =
        Regex("$MASK_OPEN(\\d+)$MASK_CLOSE").replace(text) { match ->
            found[match.groupValues[1].toInt()]
        }

    private fun isEmojiSide(ch: Char): Boolean = ch.code >= 0x2190 && !ch.isLetterOrDigit()

    /** Positions of format characters a keyboard does not type. A joiner inside an emoji stays. */
    fun hiddenCharacterPositions(text: String): List<Int> {
        val out = mutableListOf<Int>()
        text.forEachIndexed { index, ch ->
            if (Character.getType(ch) != Character.FORMAT.toInt()) return@forEachIndexed
            val isEmojiJoiner = ch == '\u200D' && index > 0 && index < text.length - 1 &&
                isEmojiSide(text[index - 1]) && isEmojiSide(text[index + 1])
            if (!isEmojiJoiner) out.add(index)
        }
        return out
    }

    private fun matchCase(source: String, replacement: String): String = when {
        source.length > 1 && source == source.uppercase() -> replacement.uppercase()
        source.firstOrNull()?.isUpperCase() == true -> replacement.replaceFirstChar { it.uppercase() }
        else -> replacement
    }

    private fun clamp(value: Double): Int = value.coerceIn(0.0, 100.0).roundToInt()

    // ------------------------------------------------------------------ flags

    /** Shapes that read as written by a model. Reported, never rewritten. */
    fun flags(text: String): List<HumanFlag> {
        val found = mutableListOf<HumanFlag>()
        val lines = text.split('\n')
        val rules = listOf(
            Triple("contrast", Regex("""\b(?:not|isn't|aren't|wasn't|weren't)\s+(?:just|only|merely|simply)\b""", RegexOption.IGNORE_CASE), FlagReason.NOT_JUST),
            Triple(
                "contrast",
                Regex("""\b(?:it's|this is|that's|this isn't|it isn't)\s+not\b[^.!?\n]{1,60}[.!?]\s+(?:it's|this is|that's)\b""", RegexOption.IGNORE_CASE),
                FlagReason.IT_IS_PAIR,
            ),
            Triple(
                "question",
                Regex("""^\s*(?:thoughts|agree|agreed|who else|anyone else|am i wrong|what do you think|right)\?\s*$""", RegexOption.IGNORE_CASE),
                FlagReason.REFLEX_CLOSER,
            ),
            Triple(
                "question",
                Regex("""^\s*(?:the\s+)?[\w'-]+(?:\s+[\w'-]+)?\?\s*$""", RegexOption.IGNORE_CASE),
                FlagReason.REVEAL_QUESTION,
            ),
            Triple(
                "announce",
                Regex("""\bhere'?s\s+(?:the\s+(?:thing|kicker|truth|catch|secret|deal|twist)|why\b|what\s+(?:happened|i\s+learned))""", RegexOption.IGNORE_CASE),
                FlagReason.ANNOUNCE,
            ),
            Triple(
                "announce",
                Regex("""\b(?:i'm|i am)\s+(?:thrilled|excited|humbled|honored|honoured|delighted)\s+to\s+(?:share|announce)""", RegexOption.IGNORE_CASE),
                FlagReason.STOCK_ANNOUNCE,
            ),
            Triple(
                "three",
                Regex("""\b\w+,\s+\w+,?\s+(?:and|or)\s+\w+\b[.!]?\s*$""", RegexOption.IGNORE_CASE),
                FlagReason.LIST_OF_THREE,
            ),
        )
        lines.forEachIndexed { index, line ->
            val done = mutableSetOf<String>()
            for ((group, pattern, reason) in rules) {
                if (group !in done && pattern.containsMatchIn(line)) {
                    found.add(HumanFlag(index + 1, reason))
                    done.add(group)
                }
            }
        }
        val tags = HASHTAG.findAll(text).count()
        if (tags > 3) found.add(HumanFlag(0, FlagReason.TOO_MANY_HASHTAGS, tags))
        val loud = text.codePoints().filter { it in LOUD_EMOJI }.count().toInt()
        if (loud > 0) found.add(HumanFlag(0, FlagReason.STOCK_EMOJI, loud))
        val lengths = lines.map { it.trim().length }.filter { it > 20 }
        if (lengths.size >= 5) {
            val mean = lengths.average()
            val sd = sqrt(lengths.sumOf { (it - mean).pow(2) } / lengths.size)
            if (mean > 0 && sd / mean < 0.22) found.add(HumanFlag(0, FlagReason.EVEN_LINES))
        }
        return found
    }

    // ------------------------------------------------------------------ clean

    fun cleanAndScore(text: String): Pair<String, CleanReport> = clean(text)

    fun clean(input: String): Pair<String, CleanReport> {
        var hidden = 0
        var spaces = 0
        var dashes = 0
        var quotes = 0
        var other = 0
        val swaps = mutableListOf<WordSwap>()
        val cuts = mutableListOf<FillerCut>()

        // 1. characters nobody types
        val drop = hiddenCharacterPositions(input).toHashSet()
        val builder = StringBuilder(input.length)
        input.forEachIndexed { index, ch ->
            when {
                index in drop -> hidden++
                ch in ODD_SPACES -> {
                    builder.append(' ')
                    spaces++
                }
                ch in LINE_BREAKS -> {
                    builder.append('\n')
                    spaces++
                }
                else -> builder.append(ch)
            }
        }
        var text = builder.toString()

        // 2. punctuation a keyboard does not make
        val bulletPattern = Regex("^([ \\t]*)[$BULLETS][ \\t]*", RegexOption.MULTILINE)
        other += bulletPattern.findAll(text).count()
        text = bulletPattern.replace(text, "$1- ")

        val dashPattern = Regex("[ \\t]*$EM[ \\t]*|[ \\t]+$EN[ \\t]+")
        dashes += dashPattern.findAll(text).count()
        text = dashPattern.replace(text, ", ")

        val enPattern = Regex("$EN")
        other += enPattern.findAll(text).count()
        text = enPattern.replace(text, "-")

        val singleQuotePattern = Regex("[$CURLY_SINGLE]")
        quotes += singleQuotePattern.findAll(text).count()
        text = singleQuotePattern.replace(text, "'")

        val doubleQuotePattern = Regex("[$CURLY_DOUBLE]")
        quotes += doubleQuotePattern.findAll(text).count()
        text = doubleQuotePattern.replace(text, "\"")

        val ellipsisPattern = Regex("$ELLIPSIS")
        other += ellipsisPattern.findAll(text).count()
        text = ellipsisPattern.replace(text, "...")

        // 3. words and filler, with links left alone
        val (masked, urls) = maskUrls(text)
        text = masked

        for (key in data.swaps.keys.sortedByDescending { it.length }) {
            val replacement = data.swaps.getValue(key)
            val pattern = Regex(phraseRegex(key), RegexOption.IGNORE_CASE)
            val source = text
            text = pattern.replace(source) { match ->
                val new = matchCase(match.value, replacement)
                swaps.add(WordSwap(lineOf(source, match.range.first), match.value, new))
                new
            }
        }

        for (phrase in data.cuts.sortedByDescending { it.length }) {
            val pattern = Regex(
                "(,[ \\t]*)?" + phraseRegex(phrase) + "[ \\t]*([,:;.!]?)[ \\t]*",
                RegexOption.IGNORE_CASE,
            )
            val source = text
            text = pattern.replace(source) { match ->
                val before = match.groupValues[1]
                val after = match.groupValues[2]
                cuts.add(FillerCut(lineOf(source, match.range.first), match.value.trim(' ', ',', ':', ';', '.', '!')))
                val stripped = match.value.dropWhile { it == ',' || it == ' ' || it == '\t' }
                val capital = if (stripped.firstOrNull()?.isUpperCase() == true) CAP.toString() else ""
                val previous = source.substring(0, match.range.first).trimEnd(' ', '\t')
                val sentenceStart = previous.isEmpty() || previous.last() in ".!?\n" || previous.endsWith(MASK_CLOSE)
                when {
                    before.isNotEmpty() -> when {
                        after == "," -> " "
                        after in ".:;!" -> "$after "
                        else -> ", "
                    }
                    after == "." || after == "!" -> if (sentenceStart) capital else "$after "
                    else -> if (sentenceStart) capital else ""
                }
            }
        }
        text = unmask(text, urls)

        // 4. tidy what the cuts and swaps left behind
        text = Regex("[ \\t]+([,.;:!?])").replace(text, "$1")
        text = Regex(",[ \\t]*([,.;:!?])").replace(text, "$1")
        text = Regex("([.!?])[ \\t]*,").replace(text, "$1")
        text = Regex("(?<=\\S)[ \\t]{2,}").replace(text, " ")

        val capPattern = Regex("((?:^|[.!?]\\s+|\\n)[ \\t]*)$CAP[ \\t]*([a-z])")
        text = capPattern.replace(text) { match ->
            match.groupValues[1] + match.groupValues[2].uppercase()
        }
        text = text.replace(CAP.toString(), "")
        text = text.split('\n').joinToString("\n") { it.trimEnd() }
        text = Regex("\n{3,}").replace(text, "\n\n").trim('\n')

        return text to CleanReport(
            hiddenChars = hidden,
            oddSpaces = spaces,
            emDashes = dashes,
            curlyQuotes = quotes,
            otherMarks = other,
            swaps = swaps,
            cuts = cuts,
        )
    }

    // ------------------------------------------------------------------ score

    private fun sentenceLengths(text: String): List<Int> = text.split('\n').flatMap { line ->
        line.trim().split(SENTENCE_SPLIT).mapNotNull { sentence ->
            WORD.findAll(sentence).count().takeIf { it > 0 }
        }
    }

    fun score(rawText: String): HumanScore {
        val raw = rawText
        val (plain, _) = maskUrls(raw.replace('\u2019', '\'').replace('\u2018', '\''))
        val wordCount = WORD.findAll(plain).count()
        val nw = wordCount.coerceAtLeast(1)
        val checks = linkedMapOf<HumanCheck, CheckScore>()

        // BURSTINESS: people mix long and short sentences, models keep them even
        val lengths = sentenceLengths(plain)
        checks[HumanCheck.BURSTINESS] = if (lengths.size < 4) {
            CheckScore(50, listOf(ScoreNote.TooFewSentences))
        } else {
            val mean = lengths.average()
            val cv = sqrt(lengths.sumOf { (it - mean).pow(2) } / lengths.size) / mean
            val notes = if (cv < 0.45) listOf(ScoreNote.EvenSentences) else emptyList()
            CheckScore(clamp((cv - 0.2) / 0.5 * 100), notes)
        }

        // SPECIFICITY: numbers, names, days, things a reader could check
        var specifics = Regex("""\b\d""").findAll(plain).count()
        specifics += SPELLED.findAll(plain).count()
        specifics += WHEN.findAll(plain).count()
        for (line in plain.split('\n')) {
            for (sentence in line.trim().split(SENTENCE_SPLIT)) {
                val tokens = TOKEN.findAll(sentence).map { it.value }.toList()
                tokens.forEachIndexed { index, token ->
                    if (token == "I" || token.lowercase() in setOf("i", "i'm", "i've", "i'll", "i'd")) return@forEachIndexed
                    val innerCaps = token.drop(1).any { it.isUpperCase() }
                    if (innerCaps || (index > 0 && token.first().isUpperCase())) specifics++
                }
            }
        }
        val rate = specifics.toDouble() / nw * 100
        checks[HumanCheck.SPECIFICITY] = if (nw < 25) {
            CheckScore(50, listOf(ScoreNote.TooFewWords))
        } else {
            CheckScore(clamp(rate / 6 * 100), if (rate < 3) listOf(ScoreNote.FewSpecifics) else emptyList())
        }

        // SLOP DENSITY: the stock words and filler from words.json
        val terms = (data.swaps.keys + data.cuts + data.watch).sortedByDescending { it.length }
        val hits = if (terms.isEmpty()) {
            emptyList()
        } else {
            Regex(terms.joinToString("|") { phraseRegex(it) }, RegexOption.IGNORE_CASE)
                .findAll(plain).map { it.value.lowercase() }.toList()
        }
        val per100 = hits.size.toDouble() / nw * 100
        val slopNotes = if (hits.isEmpty()) emptyList() else {
            val shown = hits.distinct().joinToString(", ")
            val sample = if (shown.length > 60) shown.take(60) + "..." else shown
            listOf(ScoreNote.AiWords(hits.size, sample))
        }
        checks[HumanCheck.SLOP_DENSITY] = CheckScore(clamp(100 - per100 * 30), slopNotes)

        // FINGERPRINT: marks a keyboard does not make
        val hidden = hiddenCharacterPositions(raw).size + raw.count { it in ODD_SPACES || it in LINE_BREAKS }
        val dashes = raw.count { it == EM } + Regex("\\s$EN\\s").findAll(raw).count()
        val curly = raw.count { it in CURLY_SINGLE || it in CURLY_DOUBLE }
        val dots = raw.count { it == ELLIPSIS }
        val marks = hidden * 3 + dashes + curly + dots
        var fingerprint = (100 - marks.toDouble() / raw.length.coerceAtLeast(1) * 1000 * 12).coerceIn(0.0, 100.0)
        if (hidden > 0) fingerprint = minOf(fingerprint, 25.0)
        val fingerprintNotes = buildList {
            if (hidden > 0) add(ScoreNote.HiddenCharacters(hidden))
            if (dashes > 0) add(ScoreNote.EmDashes(dashes))
            if (curly > 0) add(ScoreNote.CurlyQuotes(curly))
            if (dots > 0) add(ScoreNote.EllipsisCharacters(dots))
        }
        checks[HumanCheck.FINGERPRINT] = CheckScore(fingerprint.roundToInt(), fingerprintNotes)

        // VOICE: contractions, a person in the text, no staged shapes
        val contractions = CONTRACTION.findAll(plain).count()
        val spelledOut = SPELLED_OUT.findAll(plain).count()
        val ratio = if (contractions + spelledOut == 0) 0.6 else contractions.toDouble() / (contractions + spelledOut)
        val person = if (PERSON.containsMatchIn(plain)) 1.0 else 0.0
        val shapes = flags(raw).size
        val voice = clamp(30 + 45 * ratio + 25 * person - 10 * shapes)
        val voiceNotes = buildList {
            if (spelledOut > contractions) add(ScoreNote.MoreSpelledOut)
            if (person == 0.0) add(ScoreNote.NoPerson)
            if (shapes > 0) add(ScoreNote.Shapes(shapes))
        }
        checks[HumanCheck.VOICE] = CheckScore(voice, voiceNotes)

        val values = checks.values.map { it.value }
        val overall = values.average().roundToInt()
        val weakest = checks.minByOrNull { it.value.value }!!.key
        val low = checks.getValue(weakest).value
        val verdict = when {
            nw < 25 -> HumanVerdict.TOO_SHORT
            overall >= 75 && low >= 60 -> HumanVerdict.PASS
            overall < 55 || low < 30 -> HumanVerdict.FLAGGED
            else -> HumanVerdict.REVIEW
        }
        return HumanScore(
            checks = checks,
            overall = overall,
            weakest = weakest,
            verdict = verdict,
            wordCount = wordCount,
        )
    }

    fun wordCount(text: String): Int = WORD.findAll(text).count()
}
