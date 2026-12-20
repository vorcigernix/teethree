package com.example.teethree.data

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptSuggestionsTest {
    private val suggestion = PromptSuggestion("thread", "r1", "Run the tests")

    private fun thread(latestRunId: String?, status: String, startedAt: String? = "2026-12-20T10:00:00Z") =
        T3Thread(
            "thread",
            "project",
            "Chat",
            status,
            ModelSelection("provider", "model"),
            null,
            false,
            "",
            "2026-12-20T10:05:00Z",
            latestRunId = latestRunId,
            latestRunStartedAt = startedAt,
        )

    private fun run(id: String, ordinal: Long, status: String, started: String? = "2026-12-20T10:00:00Z", completed: String? = null) =
        ConversationRun(id, ordinal, status, "", "2026-12-20T09:59:00Z", started, completed)

    private fun config(json: String) = Json.parseToJsonElement(json).jsonObject

    @Test
    fun onlyAMachineThatSaysSoMakesSuggestions() {
        assertFalse(promptSuggestionsOn(null))
        assertFalse(promptSuggestionsOn(config("""{"settings":{}}""")))
        assertFalse(promptSuggestionsOn(config("""{"settings":{"promptSuggestionsEnabled":false}}""")))
        assertTrue(promptSuggestionsOn(config("""{"settings":{"promptSuggestionsEnabled":true}}""")))
    }

    @Test
    fun theStreamSendsASuggestionOrNothing() {
        assertNull(parsePromptSuggestion("thread", JsonNull))
        assertEquals(
            suggestion,
            parsePromptSuggestion("thread", config("""{"runId":"r1","text":"  Run the tests\n"}""")),
        )
        assertNull(parsePromptSuggestion("thread", config("""{"runId":"r1","text":"  "}""")))
        assertNull(parsePromptSuggestion("thread", config("""{"text":"Run the tests"}""")))
        assertNull(parsePromptSuggestion("thread", JsonObject(emptyMap())))
    }

    @Test
    fun aSuggestionShowsWhileItsRunIsTheLatestToComplete() {
        assertEquals(suggestion, offeredPromptSuggestion(suggestion, thread("r1", "idle"), emptyList()))
        assertEquals(suggestion, offeredPromptSuggestion(suggestion, thread("r1", "completed"), emptyList()))
        // A run that failed or was stopped leaves nothing to suggest.
        assertNull(offeredPromptSuggestion(suggestion, thread("r1", "failed"), emptyList()))
        assertNull(offeredPromptSuggestion(suggestion, thread("r1", "cancelled"), emptyList()))
        // The next run has started.
        assertNull(offeredPromptSuggestion(suggestion, thread("r2", "running"), emptyList()))
        assertNull(offeredPromptSuggestion(suggestion.copy(threadId = "other"), thread("r1", "idle"), emptyList()))
        assertNull(offeredPromptSuggestion(null, thread("r1", "idle"), emptyList()))
    }

    @Test
    fun aSteerThatNeverStartedFallsBackToTheRunBeforeIt() {
        val steered = thread("r2", "cancelled", startedAt = null)
        val runs =
            listOf(
                run("r1", 1, "completed", completed = "2026-12-20T10:04:00Z"),
                run("r2", 2, "cancelled", started = null),
            )
        assertEquals(suggestion, offeredPromptSuggestion(suggestion, steered, runs))
        // Until the conversation shows the cancelled run, nothing says the latest run was passed over.
        assertNull(offeredPromptSuggestion(suggestion, steered, runs.take(1)))
    }

    @Test
    fun editFromHereFallsBackToTheLastKeptRun() {
        val rolledBack = thread("r3", "rolled_back")
        val runs =
            listOf(
                run("r1", 1, "completed", completed = "2026-12-20T10:01:00Z"),
                run("r2", 2, "rolled_back", completed = "2026-12-20T10:02:00Z"),
                run("r3", 3, "rolled_back", completed = "2026-12-20T10:03:00Z"),
            )
        assertEquals(suggestion, offeredPromptSuggestion(suggestion, rolledBack, runs))
        // A kept run that is still going counts as the last one, and it hasn't completed.
        val going = runs + run("r4", 4, "running")
        assertNull(offeredPromptSuggestion(suggestion, rolledBack, going))
    }
}
