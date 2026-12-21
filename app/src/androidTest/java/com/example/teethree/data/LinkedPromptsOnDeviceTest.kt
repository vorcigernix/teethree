package com.example.teethree.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Linked prompts on Android's own regex engine. It is not the JVM's the unit tests run on: a pattern
 * the JVM takes can stop the app the first time a link is read.
 */
class LinkedPromptsOnDeviceTest {
    @Test
    fun messagesAreTrimmedAsTheDesktopTrimsThem() {
        assertEquals("hello", trimMessageText("\n\n  hello  \n"))
        assertEquals("  line one\n  line two", trimMessageText("\n  line one\n  line two  "))
        assertEquals("/review\nthe diff", trimMessageText("\n  /review\nthe diff"))
        assertEquals("hello", trimMessageText("\u00A0\nhello\u3000"))
    }

    @Test
    fun hiddenCharactersAreRemovedAndCounted() {
        assertEquals(
            LinkedPrompt("Fix the bug", 3),
            sanitizeLinkedPrompt("Fix\u200B the\u202E bug\uDB40\uDC41"),
        )
        assertEquals(LinkedPrompt("one\ntwo\nthree\nfour", 0), sanitizeLinkedPrompt("one\r\ntwo\rthree\u2028four"))
    }

    @Test
    fun aLinkReadsAsAPromptToCheck() {
        val result = readLinkedPrompt("\n  /review\nthe diff\u200B")
        assertTrue(result is LinkedPromptResult.Ready)
        assertEquals(LinkedPrompt("/review\nthe diff", 1), (result as LinkedPromptResult.Ready).prompt)
    }
}
