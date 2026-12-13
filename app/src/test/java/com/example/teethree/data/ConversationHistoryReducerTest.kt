package com.example.teethree.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationHistoryReducerTest {
    @Test
    fun queueUsesDeliveryOrderAndDoesNotExposeAutomaticDeliveriesForEditing() {
        val history =
            ConversationHistoryReducer(
                "thread",
                json(
                    """{
            "runs":[
                {"id":"active","ordinal":1,"status":"running","userMessageId":"original"},
                {"id":"one","ordinal":2,"status":"queued","userMessageId":"first","queuePosition":1,"queueHeld":true},
                {"id":"two","ordinal":3,"status":"queued","userMessageId":"second","queuePosition":2},
                {"id":"automatic","ordinal":4,"status":"queued","userMessageId":"notification","queuePosition":9}
            ],
            "messages":[
                {"id":"first","role":"user","text":"First","attachments":[{"id":"attachment"}]},
                {"id":"second","role":"user","text":"Second","attachments":[]},
                {"id":"notification","role":"user","text":"Completed work","delegatedCompletion":{"parentRunId":"parent"}}
            ]
        }"""
                ),
                10,
            )
        assertEquals(
            listOf("automatic", "one", "two"),
            history.value().queue.map(QueuedMessage::runId),
        )
        assertFalse(history.value().queue.first().editable)
        assertTrue(history.value().queue[1].editable)
        assertTrue(history.value().queue[1].held)
        assertEquals(1, history.value().queue[1].attachmentCount)
        assertEquals("active", history.value().activeRunId)
        assertTrue(
            history.applyEvent(
                event(
                    11,
                    "message.updated",
                    """{"id":"first","role":"user","text":"Edited","attachments":[{"id":"attachment"}]}""",
                )
            )
        )
        assertEquals("Edited", history.value().queue[1].text)
        history.applyEvent(
            event(
                12,
                "run.updated",
                """{"id":"one","ordinal":2,"status":"cancelled","userMessageId":"first"}""",
            )
        )
        assertEquals(listOf("automatic", "two"), history.value().queue.map(QueuedMessage::runId))
        assertFalse(
            history.applyEvent(
                event(
                    11,
                    "run.updated",
                    """{"id":"one","ordinal":2,"status":"queued","userMessageId":"first"}""",
                )
            )
        )
        assertFalse(
            history.applyEvent(
                event(
                    13,
                    "message.updated",
                    """{"id":"answer","role":"assistant","text":"Streaming output"}""",
                )
            )
        )
    }

    @Test
    fun pagedCheckpointsKeepSourceOwnershipAndAuthoritativeAvailability() {
        val history =
            ConversationHistoryReducer(
                "thread",
                json(
                    """{
            "runs":[{"id":"run","ordinal":2,"status":"completed","userMessageId":"message"}],
            "checkpoints":[
                {"id":"baseline","scopeId":"scope","runId":"run","appRunOrdinal":null,"status":"ready","files":[]},
                {"id":"current","scopeId":"scope","runId":"run","appRunOrdinal":2,"status":"missing","files":[],"filesTotal":{"count":8}}
            ]
        }"""
                ),
                1,
            )
        history.mergeHistory(
            json(
                """{"items":[
            {"sourceThreadId":"parent","item":{"type":"checkpoint","status":"completed","updatedAt":"2026-11-04T00:00:00Z","checkpointId":"inherited","scopeId":"parent-scope"}},
            {"sourceThreadId":"thread","item":{"type":"checkpoint","status":"completed","updatedAt":"2026-11-04T00:00:00Z","checkpointId":"old","scopeId":"scope","runId":"older","files":[{"path":"old.kt","additions":2,"deletions":1}]}},
            {"sourceThreadId":"thread","item":{"type":"checkpoint","status":"completed","updatedAt":"2026-11-04T00:00:00Z","checkpointId":"current","scopeId":"scope","runId":"run","files":[]}}
        ]}"""
            )
        )
        val checkpoints = history.value().checkpoints.associateBy(ConversationCheckpoint::id)
        assertFalse(checkpoints.containsKey("inherited"))
        assertNull(checkpoints.getValue("baseline").turnCount)
        assertEquals("missing", checkpoints.getValue("current").status)
        assertFalse(checkpoints.getValue("current").canRequestRestore)
        assertEquals(8L, checkpoints.getValue("current").fileCount)
        // A row's own status says the row is complete, not that the checkpoint can be restored.
        assertNull(checkpoints.getValue("old").status)
        assertEquals("2026-11-04T00:00:00Z", checkpoints.getValue("old").capturedAt)
        assertTrue(checkpoints.getValue("old").canRequestRestore)
        assertEquals("old.kt", checkpoints.getValue("old").files.single().path)
        history.applyEvent(
            event(
                2,
                "checkpoint.captured",
                """{"id":"old","scopeId":"scope","status":"stale","appRunOrdinal":1,"files":[]}""",
            )
        )
        assertFalse(history.value().checkpoints.first { it.id == "old" }.canRequestRestore)
    }

    @Test
    fun asynchronousRestoreFailureIsShownAndClearsWhenANewRequestStarts() {
        val history = ConversationHistoryReducer("thread", json("""{"thread":{}}"""), 1)
        assertTrue(
            history.applyEvent(
                event(
                    2,
                    "thread.metadata-updated",
                    """{"rollbackFailure":{"requestId":"request","message":"Workspace is shared"}}""",
                )
            )
        )
        assertEquals("Workspace is shared", history.value().restoreFailure)
        assertTrue(
            history.applyEvent(
                event(
                    3,
                    "thread.metadata-updated",
                    """{"rollbackRequestId":"retry","rollbackFailure":null}""",
                )
            )
        )
        assertNull(history.value().restoreFailure)
    }

    @Test
    fun changesCanBeShownForAnyRunThatEndedNotOnlyOnesThatCompleted() {
        val history =
            ConversationHistoryReducer(
                "thread",
                json(
                    """{
            "runs":[
                {"id":"done","ordinal":1,"status":"completed"},
                {"id":"stopped","ordinal":2,"status":"interrupted"},
                {"id":"dropped","ordinal":3,"status":"cancelled"},
                {"id":"undone","ordinal":4,"status":"rolled_back"},
                {"id":"going","ordinal":5,"status":"running"},
                {"id":"lost","ordinal":6,"status":"completed"}
            ],
            "checkpoints":[
                {"id":"c1","scopeId":"s","runId":"done","appRunOrdinal":1,"status":"ready","files":[]},
                {"id":"c2","scopeId":"s","runId":"stopped","appRunOrdinal":2,"status":"ready","files":[]},
                {"id":"c3","scopeId":"s","runId":"dropped","appRunOrdinal":3,"status":"ready","files":[]},
                {"id":"c4","scopeId":"s","runId":"undone","appRunOrdinal":4,"status":"ready","files":[]},
                {"id":"c5","scopeId":"s","runId":"going","appRunOrdinal":5,"status":"ready","files":[]},
                {"id":"c6","scopeId":"s","runId":"lost","appRunOrdinal":6,"status":"missing","files":[]},
                {"id":"base","scopeId":"s","runId":"done","appRunOrdinal":null,"status":"ready","files":[]}
            ]
        }"""
                ),
                1,
            )
        // The desktop diffs a run you stopped as readily as one that completed; not one that
        // was rolled back or is still going, a checkpoint it lost, or the baseline before turn 1.
        assertEquals(setOf("c1", "c2", "c3"), history.value().reviewable.map { it.id }.toSet())
    }

    @Test
    fun earlierTurnsLearnWhetherTheirChangesCanBeShownFromTheConversationsRecords() {
        val history =
            ConversationHistoryReducer(
                "thread",
                json(
                    """{
            "runs":[{"id":"new","ordinal":9,"status":"completed"}],
            "checkpoints":[{"id":"latest","scopeId":"s","runId":"new","appRunOrdinal":9,"status":"ready","files":[]}]
        }"""
                ),
                1,
            )
        assertFalse(history.wantsRecords())
        history.mergeHistory(
            json(
                """{"items":[
            {"sourceThreadId":"thread","item":{"type":"checkpoint","status":"completed","updatedAt":"2026-11-04T00:00:00Z","checkpointId":"early","scopeId":"s","runId":"old","files":[{"path":"a.kt","additions":3,"deletions":1}]}}
        ]}"""
            )
        )
        // A row names the checkpoint, not its turn or how its run ended: nothing says it can be shown.
        assertTrue(history.wantsRecords())
        assertNull(history.value().checkpoints.first { it.id == "early" }.status)
        assertEquals(listOf("latest"), history.value().reviewable.map { it.id })
        assertTrue(
            history.mergeRecords(
                json(
                    """{
            "runs":[
                {"id":"old","ordinal":2,"status":"interrupted"},
                {"id":"older","ordinal":1,"status":"completed"},
                {"id":"new","ordinal":9,"status":"running"}
            ],
            "checkpoints":[
                {"id":"early","scopeId":"s","runId":"old","appRunOrdinal":2,"status":"ready","capturedAt":"2026-11-03T00:00:00Z","files":[],"filesTotal":{"count":1,"additions":3,"deletions":1}},
                {"id":"earliest","scopeId":"s","runId":"older","appRunOrdinal":1,"status":"ready","capturedAt":"2026-11-02T00:00:00Z","files":[]},
                {"id":"latest","scopeId":"s","runId":"new","appRunOrdinal":9,"status":"stale","capturedAt":"2026-11-05T00:00:00Z","files":[]}
            ]
        }"""
                )
            )
        )
        assertFalse(history.wantsRecords())
        val value = history.value()
        val early = value.checkpoints.first { it.id == "early" }
        assertEquals(2L, early.turnCount)
        assertEquals("ready", early.status)
        // The record comes with its files emptied: the row's stay, under the record's count.
        assertEquals("a.kt", early.files.single().path)
        assertEquals(1L, early.fileCount)
        // What the snapshot delivered is at least as new as the fetched record, and stays.
        assertEquals("ready", value.checkpoints.first { it.id == "latest" }.status)
        assertEquals(setOf("latest", "early"), value.reviewable.map { it.id }.toSet())
        // Nothing that is not on screen is added to the lists.
        assertFalse(value.checkpoints.any { it.id == "earliest" })
        assertEquals(listOf("new"), value.runs.map { it.id })
        // A still earlier page finds its record waiting.
        history.mergeHistory(
            json(
                """{"items":[
            {"sourceThreadId":"thread","item":{"type":"checkpoint","status":"completed","updatedAt":"2026-11-04T00:00:00Z","checkpointId":"earliest","scopeId":"s","runId":"older","files":[]}}
        ]}"""
            )
        )
        assertTrue(history.value().reviewable.any { it.id == "earliest" && it.turnCount == 1L })
    }

    @Test
    fun aCheckpointSavedByARunBeforeTheWindowAsksForItsRecords() {
        val history =
            ConversationHistoryReducer(
                "thread",
                json(
                    """{
            "runs":[{"id":"now","ordinal":7,"status":"running"}],
            "checkpoints":[
                {"id":"baseline","scopeId":"s","runId":null,"appRunOrdinal":null,"status":"ready","capturedAt":"2026-11-01T00:00:00Z","files":[]},
                {"id":"last","scopeId":"s","runId":"before","appRunOrdinal":6,"status":"ready","capturedAt":"2026-11-04T00:00:00Z","files":[],"filesTotal":{"count":2}}
            ]
        }"""
                ),
                1,
            )
        // Saved and ready, but during a long turn the run that saved it is out of the window:
        // nothing says how it ended, so its changes are not offered yet. Worth one question.
        assertTrue(history.value().reviewable.isEmpty())
        assertTrue(history.wantsRecords())
        history.recordsRequested = true
        assertFalse(history.wantsRecords())
        assertTrue(
            history.mergeRecords(
                json(
                    """{
            "runs":[{"id":"before","ordinal":6,"status":"completed"},{"id":"now","ordinal":7,"status":"running"}],
            "checkpoints":[{"id":"last","scopeId":"s","runId":"before","appRunOrdinal":6,"status":"ready","capturedAt":"2026-11-04T00:00:00Z","files":[],"filesTotal":{"count":2}}]
        }"""
                )
            )
        )
        assertFalse(history.wantsRecords())
        val last = history.value().reviewable.single()
        assertEquals("last", last.id)
        assertEquals(6L, last.turnCount)
        // Nothing is added to the list of turns on screen.
        assertEquals(listOf("now"), history.value().runs.map { it.id })
        // The baseline was saved by no run at all: it alone is no reason to ask.
        val fresh =
            ConversationHistoryReducer(
                "thread",
                json(
                    """{"runs":[],"checkpoints":[{"id":"baseline","scopeId":"s","runId":null,"appRunOrdinal":null,"status":"ready","files":[]}]}"""
                ),
                1,
            )
        assertFalse(fresh.wantsRecords())
    }

    private fun json(source: String): JsonObject = Json.parseToJsonElement(source).jsonObject

    private fun event(sequence: Long, type: String, payload: String): JsonObject =
        json("""{"sequence":$sequence,"event":{"type":"$type","payload":$payload}}""")
}
