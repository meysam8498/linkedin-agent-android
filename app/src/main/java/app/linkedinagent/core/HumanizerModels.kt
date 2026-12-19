package app.linkedinagent.core

/**
 * Result of [Humanizer.clean]. Counts match the report the repo's humanizer.py prints.
 */
data class CleanReport(
    val hiddenChars: Int = 0,
    val oddSpaces: Int = 0,
    val emDashes: Int = 0,
    val curlyQuotes: Int = 0,
    val otherMarks: Int = 0,
    val swaps: List<WordSwap> = emptyList(),
    val cuts: List<FillerCut> = emptyList(),
) {
    val totalChanges: Int
        get() = hiddenChars + oddSpaces + emDashes + curlyQuotes + otherMarks + swaps.size + cuts.size
}

data class WordSwap(val line: Int, val from: String, val to: String)

data class FillerCut(val line: Int, val text: String)

enum class HumanCheck { BURSTINESS, SPECIFICITY, SLOP_DENSITY, FINGERPRINT, VOICE }

enum class HumanVerdict { PASS, REVIEW, FLAGGED, TOO_SHORT }

/**
 * Notes are structured so the UI can show them in Persian or English.
 * They mirror the notes humanizer.py prints next to each check.
 */
sealed interface ScoreNote {
    data object TooFewSentences : ScoreNote
    data object TooFewWords : ScoreNote
    data object EvenSentences : ScoreNote
    data object FewSpecifics : ScoreNote
    data class AiWords(val count: Int, val sample: String) : ScoreNote
    data class HiddenCharacters(val count: Int) : ScoreNote
    data class EmDashes(val count: Int) : ScoreNote
    data class CurlyQuotes(val count: Int) : ScoreNote
    data class EllipsisCharacters(val count: Int) : ScoreNote
    data object MoreSpelledOut : ScoreNote
    data object NoPerson : ScoreNote
    data class Shapes(val count: Int) : ScoreNote
}

data class CheckScore(val value: Int, val notes: List<ScoreNote> = emptyList())

data class HumanScore(
    val checks: Map<HumanCheck, CheckScore>,
    val overall: Int,
    val weakest: HumanCheck,
    val verdict: HumanVerdict,
    val wordCount: Int,
)

enum class FlagReason {
    NOT_JUST,
    IT_IS_PAIR,
    REFLEX_CLOSER,
    REVEAL_QUESTION,
    ANNOUNCE,
    STOCK_ANNOUNCE,
    LIST_OF_THREE,
    TOO_MANY_HASHTAGS,
    STOCK_EMOJI,
    EVEN_LINES,
}

/** A line the humanizer refuses to rewrite: fixing it needs a person. Line 0 means "whole text". */
data class HumanFlag(val line: Int, val reason: FlagReason, val count: Int = 0)
