package com.example.teethree.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandsTest {
    private val offered = listOf("accept", "acceptForSession", "decline")

    @Test
    fun shortAnswersPickTheOfferedDecision() {
        assertEquals("accept", approvalDecision("Allow", offered))
        assertEquals("accept", approvalDecision("yes please", offered))
        assertNull(approvalDecision("Always allow.", offered))
        for (phrase in listOf("don't always allow", "not always", "no, always decline", "yes but wait", "allow no")) {
            assertNull(phrase, approvalDecision(phrase, offered))
            assertTrue(phrase, ambiguousApproval(phrase))
        }
        assertEquals("accept", approvalDecision("Allow once!", offered))
        assertEquals("decline", approvalDecision("No.", offered))
        assertEquals("decline", approvalDecision("decline it", offered))
    }

    @Test
    fun onlyFinishedSentencesSendOnAShortPause() {
        assertTrue(soundsFinished("Fix the failing test."))
        assertTrue(soundsFinished("Can you check the logs?"))
        assertTrue(soundsFinished("Do it now!"))
        // Unpunctuated words are still being recognized, or the recognizer can't tell.
        assertFalse(soundsFinished("fix the failing test"))
        // A sentence that leads into more, even when the recognizer closed it with a period.
        assertFalse(soundsFinished("Rename the helper and."))
        assertFalse(soundsFinished("Open the."))
        assertFalse(soundsFinished("I want to, um."))
        assertFalse(soundsFinished("Let me think,"))
        assertFalse(soundsFinished("So what I mean is..."))
        assertFalse(soundsFinished(""))
    }

    @Test
    fun longerSpeechSteersInsteadOfApproving() {
        assertNull(approvalDecision("yes, but rename the helper to clampValue first", offered))
        assertNull(approvalDecision("what does the second file change", offered))
        assertNull(approvalDecision("always", listOf("accept", "decline")))
        assertNull(approvalDecision("stop", offered))
    }

    @Test
    fun navigationCommandsRequireTheWholePhrase() {
        assertEquals(SupervisionCommand.Inbox, supervisionCommand("What needs my attention?"))
        assertEquals(SupervisionCommand.Next, supervisionCommand("Next request"))
        assertEquals(SupervisionCommand.CatchUp, supervisionCommand("Catch me up"))
        assertNull(supervisionCommand("Open inbox and add a button"))
        assertEquals("backend", spokenProject("Switch to the backend project."))
        assertNull(spokenProject("Switch to the backend project and run tests"))
        assertEquals(AppRoute.Settings, AppRoute.Notifications.parent)
        assertEquals(AppRoute.Project, AppRoute.ProjectOnboarding.parent)
        assertEquals(AppRoute.Environment, AppRoute.AdvancedSettings.parent)
    }

    @Test
    fun trailingCancelDiscardsTheCapture() {
        assertTrue(isDiscardPhrase("Also make sure the backoff caps at thirty seconds cancel"))
        assertTrue(isDiscardPhrase("cancel that"))
        assertTrue(isDiscardPhrase("Cancel."))
        assertFalse(isDiscardPhrase("cancel the retry timer when the socket closes"))
    }

    @Test
    fun spokenChoicesReadNaturally() {
        assertEquals("Say “allow”, “always” or “no”", spokenChoices(listOf("no", "always", "allow")))
        assertEquals("Say “allow”", spokenChoices(listOf("allow")))
    }

    @Test
    fun markdownIsReadAsPlainSpeech() {
        assertEquals(
            "Done clamp() sits next to sum(). See the docs.",
            speechText(
                "## Done\n**clamp()** sits next to `sum()`.\n```ts\nconst x = 1\n```\nSee [the docs](https://example.com)."
            ),
        )
        assertEquals("Reads the manifest Asks first", speechText("- Reads the manifest\n- Asks first"))
    }
}
