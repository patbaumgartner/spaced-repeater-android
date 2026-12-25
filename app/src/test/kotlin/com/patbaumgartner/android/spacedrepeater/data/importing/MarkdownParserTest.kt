package com.patbaumgartner.android.spacedrepeater.data.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    private val parser = MarkdownParser()

    @Test
    fun `valid card with front and back parses correctly`() {
        val raw = "# Question\nWhat is 2+2?\n---\n# Answer\n4"
        val result = parser.parse(raw)
        assertEquals("What is 2+2?", result.front)
        assertEquals("4", result.back)
    }

    @Test
    fun `card with only front and separator parses with empty back`() {
        val raw = "# Question\nWhat is 2+2?\n---"
        val result = parser.parse(raw)
        assertEquals("What is 2+2?", result.front)
        assertEquals("", result.back)
    }

    @Test
    fun `card without headings uses full content as front`() {
        val raw = "What is 2+2?\n---\n4"
        val result = parser.parse(raw)
        assertEquals("What is 2+2?", result.front)
        assertEquals("4", result.back)
    }

    @Test
    fun `card with only separator parses with empty front and back`() {
        val raw = "---"
        val result = try {
            parser.parse(raw)
            false // should have thrown
        } catch (e: IllegalArgumentException) {
            true // expected
        }
        assertTrue("Should reject blank front", result)
    }

    @Test
    fun `multi-separator content parses back correctly`() {
        val raw = "# Question\nQ?\n---\n# Answer\nA\n---\nMore details"
        val result = parser.parse(raw)
        assertEquals("Q?", result.front)
        assertEquals("A\n---\nMore details", result.back)
    }

    @Test
    fun `blank front after heading is rejected`() {
        val raw = "# Question\n\n---\n# Answer\n4"
        val result = try {
            parser.parse(raw)
            false // should have thrown
        } catch (e: IllegalArgumentException) {
            true // expected
        }
        assertTrue("Should reject blank front after heading", result)
    }

    @Test
    fun `blank front with only separator is rejected`() {
        val raw = "---"
        val result = try {
            parser.parse(raw)
            false // should have thrown
        } catch (e: IllegalArgumentException) {
            e.message?.contains("front") == true
        }
        assertTrue("Should reject blank front", result)
    }

    @Test
    fun `empty input is rejected`() {
        val result = try {
            parser.parse("")
            false // should have thrown
        } catch (e: IllegalArgumentException) {
            e.message?.contains("empty") == true
        }
        assertTrue("Should reject empty input", result)
    }

    @Test
    fun `whitespace only input is rejected`() {
        val result = try {
            parser.parse("   \n\n  ")
            false // should have thrown
        } catch (e: IllegalArgumentException) {
            e.message?.contains("empty") == true
        }
        assertTrue("Should reject whitespace-only input", result)
    }

    @Test
    fun `back without heading strips heading if present`() {
        val raw = "Q?\n---\n# Answer\nA"
        val result = parser.parse(raw)
        assertEquals("Q?", result.front)
        assertEquals("A", result.back)
    }

    @Test
    fun `card with tags in back ignores tags`() {
        // Tags are handled at the deck.json level, not in markdown
        val raw = "# Question\nQ?\n---\n# Answer\nA\n\n![image](media/test.png)"
        val result = parser.parse(raw)
        assertEquals("Q?", result.front)
        assertEquals("A\n\n![image](media/test.png)", result.back)
    }

    @Test
    fun `card with blank back is allowed`() {
        // Blank backs are valid (useful for reverse cards or prompts)
        val raw = "# Question\nQ?"
        val result = parser.parse(raw)
        assertEquals("Q?", result.front)
        assertEquals("", result.back)
    }
}