package com.example.teethree.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkedPromptsTest {
    @Test
    fun hiddenCharactersAreRemovedAndCounted() {
        // A zero-width space, a right-to-left override and a tag character.
        assertEquals(
            LinkedPrompt("Fix the bug", 3),
            sanitizeLinkedPrompt("Fix\u200B the\u202E bug\uDB40\uDC41"),
        )
        assertEquals(LinkedPrompt("one\ntwo\nthree\nfour", 0), sanitizeLinkedPrompt("one\r\ntwo\rthree\u2028four"))
    }

    @Test
    fun aJoinerStaysOnlyInsideAnEmoji() {
        assertEquals(LinkedPrompt("\uD83D\uDC68\u200D\uD83D\uDCBB ship it", 0), sanitizeLinkedPrompt("\uD83D\uDC68\u200D\uD83D\uDCBB ship it"))
        assertEquals(LinkedPrompt("ab", 1), sanitizeLinkedPrompt("a\u200Db"))
    }

    @Test
    fun messagesAreTrimmedAsTheDesktopTrimsThem() {
        assertEquals("hello", trimMessageText("\n\n  hello  \n"))
        assertEquals("  line one\n  line two", trimMessageText("\n  line one\n  line two  "))
        // A command is trimmed whole, even across lines.
        assertEquals("/review\nthe diff", trimMessageText("\n  /review\nthe diff"))
        // Unicode spaces count as spaces.
        assertEquals("hello", trimMessageText("\u00A0\nhello\u3000"))
    }

    @Test
    fun aLinksPromptIsReadyLeftOutOrAbsent() {
        assertNull(readLinkedPrompt(null))
        assertNull(readLinkedPrompt(""))
        assertNull(readLinkedPrompt("  \n "))
        assertEquals(LinkedPromptResult.Ready(LinkedPrompt("Try again", 1)), readLinkedPrompt("Try\u2060 again"))
        assertTrue(readLinkedPrompt("\u200B\u200B") is LinkedPromptResult.Refused)
        assertTrue(readLinkedPrompt("a".repeat(LinkedPromptMaxLength)) is LinkedPromptResult.Ready)
        assertTrue(readLinkedPrompt("a".repeat(LinkedPromptMaxLength + 1)) is LinkedPromptResult.Refused)
    }

    @Test
    fun theNoticeWarnsWhenCharactersWereRemoved() {
        assertTrue("malicious" in linkedPromptNotice(LinkedPrompt("x", 2)))
        assertTrue("came from a link" in linkedPromptNotice(LinkedPrompt("x", 0)))
    }

    @Test
    fun aDraftIsFilledKeptOrAskedAbout() {
        assertEquals(LinkedDraftAction.Fill, linkedDraftAction(null, "prompt"))
        assertEquals(LinkedDraftAction.Fill, linkedDraftAction(ComposerDraft(text = "  "), "prompt"))
        assertEquals(LinkedDraftAction.Keep, linkedDraftAction(ComposerDraft(text = "prompt"), "prompt"))
        assertEquals(LinkedDraftAction.Ask, linkedDraftAction(ComposerDraft(text = "mine"), "prompt"))
        val attached = ComposerDraft(attachments = listOf(ChatAttachment(id = "a", type = "image", name = "a.png", mimeType = "image/png", sizeBytes = 1)))
        assertEquals(LinkedDraftAction.Ask, linkedDraftAction(attached, "prompt"))
        // Context added to an empty draft says nothing yet: the prompt goes in beside it.
        val context = appendComposerContext(ComposerDraft(), listOf(mentionComposerContext("real.kt")))
        assertEquals(LinkedDraftAction.Fill, linkedDraftAction(context, "prompt"))
        val filled = context.copy(text = replaceComposerDraftText(context, "prompt"))
        assertEquals("prompt", composerEditableText(filled.text, filled.context))
        assertEquals(LinkedDraftAction.Keep, linkedDraftAction(filled, "prompt"))
    }
}
