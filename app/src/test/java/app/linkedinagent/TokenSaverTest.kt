package app.linkedinagent

import app.linkedinagent.core.TokenSaver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenSaverTest {

    @Test
    fun `removes hidden characters, extra spaces and repeated lines`() {
        val input = "Line one   with   spaces.\n\n\n\nLine two.\r\nLine one   with   spaces.\n\u200BLine three.\n"
        val result = TokenSaver.compress(input)
        assertEquals("Line one with spaces.\n\nLine two.\nLine three.", result.text)
        assertTrue(result.savedChars > 0)
        assertTrue(result.savedPercent > 0)
    }

    @Test
    fun `drops repeated paragraphs but keeps different ones in order`() {
        val block = "Rules: never invent a number, a client, a result or a quote."
        val input = "$block\n\nSecond paragraph stays.\n\n$block\n\nThird paragraph stays."
        val result = TokenSaver.compress(input)
        assertEquals("$block\n\nSecond paragraph stays.\n\nThird paragraph stays.", result.text)
    }

    @Test
    fun `keeps persian text and zero width non joiner`() {
        val input = "می\u200Cخواهم   امروز   یک پست بنویسم."
        val result = TokenSaver.compress(input)
        assertEquals("می\u200Cخواهم امروز یک پست بنویسم.", result.text)
        assertTrue(result.text.contains("\u200C"))
    }

    @Test
    fun `is deterministic and estimates tokens`() {
        val input = "A   line.\n\n\n\nA   line.\n\n" + "Extra words here. ".repeat(20)
        val first = TokenSaver.compress(input)
        val second = TokenSaver.compress(input)
        assertEquals(first, second)
        assertEquals((input.length + 3) / 4, TokenSaver.estimateTokens(input))
        assertEquals(first.tokensAfter, TokenSaver.estimateTokens(first.text))
    }

    @Test
    fun `handles empty and blank text`() {
        val empty = TokenSaver.compress("")
        assertEquals("", empty.text)
        assertEquals(0, empty.savedChars)
        assertEquals(0, empty.savedPercent)
        val blank = TokenSaver.compress("   \n\n  ")
        assertEquals("", blank.text)
        assertFalse(blank.text.isNotEmpty())
    }
}
