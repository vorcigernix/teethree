package com.example.teethree.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentCardsTest {
    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun aSingleSecretAsksForOneMaskedValueAndSavesItAsTheSecret() {
        val card =
            agentCard(
                "thread",
                json(
                    """{"id":"ask","type":"secret_request","label":"OpenAI API key","reason":"To call the API.","url":"https://platform.openai.com/api-keys","secretStatus":"pending"}"""
                ),
            ) as SecretCard
        assertEquals("ask", card.itemId)
        assertEquals("https://platform.openai.com/api-keys", card.url)
        assertFalse(card.agentReadable)
        val field = card.fields.single()
        assertEquals("", field.key)
        assertEquals("Paste the secret", field.placeholder)
        assertTrue(field.secret)
        assertEquals(
            json("""{"type":"save","secret":"sk-123"}"""),
            secretAnswer(card, mapOf("" to "  sk-123 ")),
        )
        assertEquals(json("""{"type":"decline"}"""), secretAnswer(card, null))
    }

    @Test
    fun aCardWithFieldsSendsEachValueAndLeavesOutAnEmptyOptionalOne() {
        val card =
            agentCard(
                "thread",
                json(
                    """{"id":"login","type":"secret_request","label":"Sign-in","reason":"","delivery":"file","secretStatus":"pending","fields":[{"name":"email","label":"Email","secret":false},{"name":"password","label":"Password"},{"name":"otp","label":"One-time code","optional":true}]}"""
                ),
            ) as SecretCard
        assertTrue(card.agentReadable)
        assertEquals(listOf("email", "password", "otp"), card.fields.map { it.key })
        assertFalse(card.fields[0].secret)
        assertTrue(card.fields[1].secret)
        assertEquals("One-time code (optional)", card.fields[2].label)
        assertEquals(
            json("""{"type":"save","values":{"email":"me@example.com","password":"hunter2"}}"""),
            secretAnswer(card, mapOf("email" to "me@example.com", "password" to "hunter2", "otp" to " ")),
        )
        val missing = runCatching { secretAnswer(card, mapOf("email" to "me@example.com")) }
        assertTrue(missing.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun aSecretCardFindsThePageInItsReasonOnlyWhenItIsTheOnlyOne() {
        fun cardFor(reason: String, url: String? = null) =
            agentCard(
                "thread",
                json(
                    """{"id":"s","type":"secret_request","label":"Key","reason":${JsonPrimitive(reason)},${url?.let { "\"url\":\"$it\"," } ?: ""}"secretStatus":"pending"}"""
                ),
            ) as SecretCard
        assertEquals("https://example.com/keys", cardFor("Make one at https://example.com/keys.").url)
        assertNull(cardFor("See https://a.example and https://b.example").url)
        assertNull(cardFor("No page here").url)
        // Only http(s) pages open from the card.
        assertNull(cardFor("", url = "javascript:alert(1)").url)
    }

    @Test
    fun answeredCardsAreNotPending() {
        listOf(
            """{"id":"a","type":"secret_request","label":"Key","reason":"","secretStatus":"saved"}""",
            """{"id":"b","type":"feedback_request","preview":{"kind":"bug","subject":"","expected":"","actual":"","workaround":"","trace":null},"feedbackStatus":"sent"}""",
            """{"id":"c","type":"handoff_request","handoffStatus":"accepted"}""",
            """{"id":"d","type":"link_request","reason":"","linkStatus":"linked"}""",
            """{"id":"e","type":"assistant_message","text":"Hello"}""",
        ).forEach { assertNull(it, agentCard("thread", json(it))) }
    }

    @Test
    fun feedbackHandoffAndLinkCardsCarryWhatTheAgentAsked() {
        val feedback =
            agentCard(
                "thread",
                json(
                    """{"id":"f","type":"feedback_request","preview":{"kind":"missing_capability","subject":"No resume","expected":"Resume","actual":"Restarted","workaround":"None","trace":null},"conversationTrace":{"turns":2,"textTurns":2,"truncated":false,"entries":[]},"feedbackStatus":"pending"}"""
                ),
            ) as FeedbackCard
        assertEquals("missing_capability", feedback.kind)
        assertEquals("No resume", feedback.subject)
        assertTrue(feedback.canIncludeConversation)

        val handoff =
            agentCard(
                "thread",
                json(
                    """{"id":"h","type":"handoff_request","environmentId":"vps","label":"VPS","projectId":"p1","continuationPrompt":"Run the GPU tests","handoffStatus":"pending"}"""
                ),
            ) as HandoffCard
        assertEquals("vps", handoff.environmentId)
        assertEquals("p1", handoff.projectId)

        // Beside an address, the name came from an unauthenticated answer there: ignored.
        val link =
            agentCard(
                "thread",
                json(
                    """{"id":"l","type":"link_request","url":"https://vps.example","environmentId":"spoofed","label":"Spoofed","reason":"For the GPU","requestedAccess":"auto","linkStatus":"pending"}"""
                ),
            ) as LinkCard
        assertEquals("https://vps.example", link.url)
        assertNull(link.environmentId)
        assertNull(link.label)
        assertEquals("auto", link.requestedAccess)
        val unknownAccess =
            agentCard(
                "thread",
                json("""{"id":"l2","type":"link_request","reason":"","requestedAccess":"root","linkStatus":"pending"}"""),
            ) as LinkCard
        assertNull(unknownAccess.requestedAccess)
    }

    @Test
    fun handoffOptionsWithAReasonAreUnavailableUnlessOnlyAProjectIsMissing() {
        val options =
            parseHandoffOptions(
                json(
                    """{"options":[{"environmentId":"a","label":"A","projectId":"p","reason":null},{"environmentId":"b","label":"B","projectId":null,"reason":"Offline"},{"environmentId":"c","label":"C","projectId":null,"reason":"Pick a project","projectSelectionRequired":true,"projectChoices":[{"id":"x","title":"X","workspaceRoot":"/x"}]}]}"""
                )
            )
        assertEquals(listOf(true, false, true), options.map { it.available })
        assertEquals("x", options[2].projects.single().id)
    }

    @Test
    fun expiredLinksAreNotOffered() {
        val machines =
            parseLinkedMachines(
                json(
                    """{"links":[{"environmentId":"a","label":"A","status":"reachable"},{"environmentId":"b","label":"B","status":"expired"},{"environmentId":"c","label":"C","status":"unreachable"}]}"""
                )
            )
        assertEquals(listOf("a", "c"), machines.map { it.environmentId })
        assertEquals(listOf(true, false), machines.map { it.reachable })
    }

    @Test
    fun aMovedThreadOnlyReadsHereAndSaysWhereItWent() {
        fun thread(handoff: String?) =
            parseThread(
                json(
                    """{"id":"t","projectId":"p","title":"Fix","status":"idle","modelSelection":{"instanceId":"codex","model":"gpt"}${handoff?.let { ",\"handoff\":$it" } ?: ""}}"""
                ),
                archived = false,
            )
        assertNull(thread(null).handoff)
        val departed =
            thread("""{"state":"departed","handoffId":"h","environmentId":"vps","label":"VPS","threadId":"t2"}""")
                .handoff!!
        assertTrue(departed.readsOnly)
        assertEquals("t2", departed.threadId)
        assertEquals("VPS", departed.label)
        val pending =
            thread("""{"state":"pending","handoffId":"h","environmentId":"vps","label":"VPS"}""").handoff!!
        assertFalse(pending.readsOnly)
        val failed =
            thread("""{"state":"failed","handoffId":"h","environmentId":"vps","label":"","lastError":"Offline"}""")
                .handoff!!
        assertEquals("another machine", failed.label)
        assertEquals("Offline", failed.lastError)
        // A state this client doesn't know is left alone rather than guessed at.
        assertNull(thread("""{"state":"teleporting","handoffId":"h","environmentId":"vps","label":"VPS"}""").handoff)
    }

    @Test
    fun onlyCardsAskedInThisThreadAreAnsweredHere() {
        val projection =
            ThreadProjection(
                json(
                    """{"visibleTurnItems":[{"sourceThreadId":"thread","sourceItemId":"mine","visibility":"local","item":{"id":"mine","type":"secret_request","label":"Key","reason":"Needed","secretStatus":"pending"}},{"sourceThreadId":"parent","sourceItemId":"theirs","visibility":"inherited","item":{"id":"theirs","type":"secret_request","label":"Key","reason":"","secretStatus":"pending"}}]}"""
                ),
                0,
            )
        val requests = projection.pendingRequests()
        assertEquals(listOf("card:mine"), requests.map { it.id })
        assertEquals("secret", requests.single().kind)
        assertEquals("Needed", requests.single().prompt)
        assertEquals("thread", requests.single().card?.threadId)
    }
}
