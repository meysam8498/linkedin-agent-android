package app.linkedinagent

import app.linkedinagent.core.FlagReason
import app.linkedinagent.core.HumanCheck
import app.linkedinagent.core.HumanVerdict
import app.linkedinagent.core.Humanizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HumanizerTest {

    @Test
    fun `hidden characters are removed`() {
        val (cleaned, report) = Humanizer.clean("Hello\u200B world\u00A0of work")
        assertEquals("Hello world of work", cleaned)
        assertEquals(1, report.hiddenChars)
        assertEquals(1, report.oddSpaces)
    }

    @Test
    fun `em dash becomes a comma`() {
        val (cleaned, report) = Humanizer.clean("We ship fast \u2014 every week.")
        assertEquals("We ship fast, every week.", cleaned)
        assertEquals(1, report.emDashes)
    }

    @Test
    fun `curly quotes and ellipsis are straightened`() {
        val (cleaned, report) = Humanizer.clean("\u201CGreat\u201D news\u2026 really")
        assertEquals("\"Great\" news... really", cleaned)
        assertEquals(2, report.curlyQuotes)
    }

    @Test
    fun `stock words are swapped and keep the capital letter`() {
        val (cleaned, report) = Humanizer.clean("We leverage AI. Leverage it well. Delve into data.")
        assertTrue(cleaned.contains("use AI"))
        assertTrue(cleaned.contains("Use it well"))
        assertTrue(cleaned.contains("Look at data"))
        assertEquals(3, report.swaps.size)
    }

    @Test
    fun `filler at the start of a sentence is cut and the next word is capitalized`() {
        val (cleaned, report) = Humanizer.clean("In today's fast-paced world, teams need focus.")
        assertEquals("Teams need focus.", cleaned)
        assertEquals(1, report.cuts.size)
    }

    @Test
    fun `links are left alone`() {
        val (cleaned, _) = Humanizer.clean("Read https://example.com/leverage later today")
        assertTrue(cleaned.contains("https://example.com/leverage"))
        assertFalse(cleaned.contains("https://example.com/use"))
    }

    @Test
    fun `flags find reflex closers and hashtag walls`() {
        val flags = Humanizer.flags("Some line.\nThoughts?\n#one #two #three #four")
        assertTrue(flags.any { it.reason == FlagReason.REFLEX_CLOSER })
        assertTrue(flags.any { it.reason == FlagReason.TOO_MANY_HASHTAGS && it.count == 4 })
    }

    @Test
    fun `hidden characters cap the fingerprint check`() {
        val score = Humanizer.score("A normal sentence with \u200B one hidden mark and a few more words in it.")
        assertTrue(score.checks.getValue(HumanCheck.FINGERPRINT).value <= 25)
    }

    @Test
    fun `a short text is too short to score`() {
        val score = Humanizer.score("Short post here, nothing more.")
        assertEquals(HumanVerdict.TOO_SHORT, score.verdict)
        assertTrue(score.checks.containsKey(HumanCheck.BURSTINESS))
    }

    @Test
    fun `a specific human draft scores higher than a slop draft`() {
        val slop = "In today's fast-paced world, we leverage cutting-edge solutions. " +
            "It's important to note that seamless synergy drives transformative results. " +
            "Furthermore, we delve into robust paradigms. Let that sink in."
        val human = "Last Tuesday we lost a client in 20 minutes. I called him, asked one question, " +
            "and found the invoice had the wrong VAT number. We fixed it that night. " +
            "He is still with us two months later."
        val slopScore = Humanizer.score(slop)
        val humanScore = Humanizer.score(human)
        assertTrue(humanScore.overall > slopScore.overall)
        assertTrue(humanScore.checks.containsKey(HumanCheck.SPECIFICITY))
    }

    @Test
    fun `clean removes the tells it fixes`() {
        val (cleaned, _) = Humanizer.clean("We leverage \u201Cseamless\u201D tools\u200B \u2014 daily.")
        assertFalse(cleaned.contains("leverage"))
        assertFalse(cleaned.contains("\u201C"))
        assertFalse(cleaned.contains("\u2014"))
        assertFalse(cleaned.contains("\u200B"))
    }

    @Test
    fun `the same input is scored twice without changing it`() {
        val text = "We shipped the new checkout on Monday. It broke twice."
        val first = Humanizer.score(text)
        val second = Humanizer.score(text)
        assertEquals(first.overall, second.overall)
        assertEquals(first.checks.getValue(HumanCheck.VOICE).value, second.checks.getValue(HumanCheck.VOICE).value)
    }
}
