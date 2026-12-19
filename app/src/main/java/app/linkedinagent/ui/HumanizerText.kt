package app.linkedinagent.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.linkedinagent.R
import app.linkedinagent.core.FlagReason
import app.linkedinagent.core.HumanCheck
import app.linkedinagent.core.HumanFlag
import app.linkedinagent.core.HumanVerdict
import app.linkedinagent.core.ScoreNote

@Composable
fun checkLabel(check: HumanCheck): String = stringResource(
    when (check) {
        HumanCheck.BURSTINESS -> R.string.human_check_burstiness
        HumanCheck.SPECIFICITY -> R.string.human_check_specificity
        HumanCheck.SLOP_DENSITY -> R.string.human_check_slop
        HumanCheck.FINGERPRINT -> R.string.human_check_fingerprint
        HumanCheck.VOICE -> R.string.human_check_voice
    },
)

@Composable
fun verdictText(verdict: HumanVerdict): String = stringResource(
    when (verdict) {
        HumanVerdict.PASS -> R.string.verdict_pass
        HumanVerdict.REVIEW -> R.string.verdict_review
        HumanVerdict.FLAGGED -> R.string.verdict_flagged
        HumanVerdict.TOO_SHORT -> R.string.verdict_too_short
    },
)

@Composable
fun noteText(note: ScoreNote): String = when (note) {
    ScoreNote.TooFewSentences -> stringResource(R.string.note_too_few_sentences)
    ScoreNote.TooFewWords -> stringResource(R.string.note_too_few_words)
    ScoreNote.EvenSentences -> stringResource(R.string.note_even_sentences)
    ScoreNote.FewSpecifics -> stringResource(R.string.note_few_specifics)
    is ScoreNote.AiWords -> stringResource(R.string.note_ai_words, note.count, note.sample)
    is ScoreNote.HiddenCharacters -> stringResource(R.string.note_hidden, note.count)
    is ScoreNote.EmDashes -> stringResource(R.string.note_em_dashes, note.count)
    is ScoreNote.CurlyQuotes -> stringResource(R.string.note_curly_quotes, note.count)
    is ScoreNote.EllipsisCharacters -> stringResource(R.string.note_ellipsis, note.count)
    ScoreNote.MoreSpelledOut -> stringResource(R.string.note_more_spelled_out)
    ScoreNote.NoPerson -> stringResource(R.string.note_no_person)
    is ScoreNote.Shapes -> stringResource(R.string.note_shapes, note.count)
}

@Composable
fun flagText(flag: HumanFlag): String = when (flag.reason) {
    FlagReason.NOT_JUST -> stringResource(R.string.flag_not_just)
    FlagReason.IT_IS_PAIR -> stringResource(R.string.flag_it_is_pair)
    FlagReason.REFLEX_CLOSER -> stringResource(R.string.flag_reflex_closer)
    FlagReason.REVEAL_QUESTION -> stringResource(R.string.flag_reveal_question)
    FlagReason.ANNOUNCE -> stringResource(R.string.flag_announce)
    FlagReason.STOCK_ANNOUNCE -> stringResource(R.string.flag_stock_announce)
    FlagReason.LIST_OF_THREE -> stringResource(R.string.flag_list_three)
    FlagReason.TOO_MANY_HASHTAGS -> stringResource(R.string.flag_hashtags, flag.count)
    FlagReason.STOCK_EMOJI -> stringResource(R.string.flag_stock_emoji, flag.count)
    FlagReason.EVEN_LINES -> stringResource(R.string.flag_even_lines)
}
