package com.example.teethree.awareness

import com.example.teethree.data.ModelSelection
import com.example.teethree.data.T3Project
import com.example.teethree.data.T3Thread
import com.example.teethree.data.WorkspaceEnvironmentPhase
import com.example.teethree.data.WorkspaceEnvironmentShell
import java.time.Instant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentWatchTest {
    private fun thread(
        id: String = "t1",
        working: Boolean = false,
        attention: String? = null,
        failed: Boolean = false,
        stopping: Boolean = false,
        run: String? = "run-1",
        completedAt: String? = null,
        preview: String = "",
    ) =
        WatchedThread(
            id = id,
            title = "Fix flaky WebSocket reconnect",
            project = "showcase",
            path = "/threads/env/$id",
            working = working,
            attention = attention,
            attentionLabel = if (attention != null) "Review command" else "",
            failed = failed,
            stopping = stopping,
            run = run,
            completedAt = completedAt,
            preview = preview,
        )

    private fun env(
        vararg threads: WatchedThread,
        live: Boolean = true,
        stays: Boolean = true,
        key: String = "env",
    ) = listOf(WatchedEnvironment(key, live, stays, threads.toList()))

    @Test
    fun theFirstLookOnlySetsTheBaseline() {
        val tracker = AgentWatchTracker()
        assertEquals(
            emptyList<WatchEvent>(),
            tracker.update(env(thread(attention = "command:a")), 0, bridgeGaps = false),
        )
    }

    @Test
    fun aNewRequestAlertsOnceAndAnotherRequestAlertsAgain() {
        val tracker = AgentWatchTracker()
        tracker.update(env(thread(working = true)), 0, false)
        val asked = tracker.update(env(thread(working = true, attention = "command:a")), 1, false)
        assertEquals(listOf(WatchChange.NeedsYou), asked.map { it.change })
        assertEquals(emptyList<WatchEvent>(), tracker.update(env(thread(working = true, attention = "command:a")), 2, false))
        val next = tracker.update(env(thread(working = true, attention = "command:b")), 3, false)
        assertEquals(listOf(WatchChange.NeedsYou), next.map { it.change })
        assertTrue(asked.single().alertId != next.single().alertId)
    }

    @Test
    fun aRunThatEndsHasFinishedUnlessSomeoneStoppedIt() {
        val tracker = AgentWatchTracker()
        tracker.update(env(thread(working = true)), 0, false)
        val done = tracker.update(env(thread(completedAt = "2026-12-29T10:00:00Z")), 1, false)
        assertEquals(listOf(WatchChange.Finished), done.map { it.change })

        val stopped = AgentWatchTracker()
        stopped.update(env(thread(working = true, stopping = true)), 0, false)
        assertEquals(
            emptyList<WatchEvent>(),
            stopped.update(env(thread(stopping = true, completedAt = "x")), 1, false),
        )
    }

    @Test
    fun aFailureAlertsOncePerRun() {
        val tracker = AgentWatchTracker()
        tracker.update(env(thread(working = true)), 0, false)
        assertEquals(listOf(WatchChange.Failed), tracker.update(env(thread(failed = true)), 1, false).map { it.change })
        assertEquals(emptyList<WatchEvent>(), tracker.update(env(thread(failed = true)), 2, false))
        val again = tracker.update(env(thread(failed = true, run = "run-2")), 3, false)
        assertEquals(listOf(WatchChange.Failed), again.map { it.change })
    }

    @Test
    fun aLongGapResetsTheBaselineUnlessTheAppIsWatching() {
        fun after(bridge: Boolean): List<WatchEvent> {
            val tracker = AgentWatchTracker(gapMs = 120_000)
            tracker.update(env(thread(working = true)), 0, bridge)
            tracker.update(env(thread(working = true), live = false), 1_000, bridge)
            return tracker.update(env(thread(completedAt = "x")), 300_000, bridge)
        }
        assertEquals(emptyList<WatchEvent>(), after(bridge = false))
        assertEquals(listOf(WatchChange.Finished), after(bridge = true).map { it.change })
    }

    @Test
    fun aShortGapStillReportsWhatChanged() {
        val tracker = AgentWatchTracker(gapMs = 120_000)
        tracker.update(env(thread(working = true)), 0, false)
        tracker.update(env(thread(working = true), live = false), 1_000, false)
        val back = tracker.update(env(thread(completedAt = "x")), 60_000, false)
        assertEquals(listOf(WatchChange.Finished), back.map { it.change })
    }

    @Test
    fun aRunThatStartedAndEndedWhileTheLinkWasDownStillFinished() {
        val tracker = AgentWatchTracker()
        tracker.update(env(thread(run = "run-1", completedAt = "a")), 0, true)
        tracker.update(env(thread(run = "run-1", completedAt = "a"), live = false), 1, true)
        val back = tracker.update(env(thread(run = "run-2", completedAt = "b")), 2, true)
        assertEquals(listOf(WatchChange.Finished), back.map { it.change })
    }

    @Test
    fun aWatchFollowsOnlyTheMachineThatStaysConnected() {
        val tracker = AgentWatchTracker(offlineWorkMs = 600_000)
        tracker.update(env(thread(working = true), stays = false, key = "other"), 0, false)
        assertFalse(tracker.working(0))
        tracker.update(
            env(thread(working = true), stays = false, key = "other") +
                env(thread(id = "t2", working = true), key = "mine"),
            1,
            false,
        )
        assertTrue(tracker.working(1))
        assertEquals(listOf("t2"), tracker.followed(1).map { it.id })
        // The link drops mid-run: it still counts for a while, then no longer.
        tracker.update(
            env(thread(working = true), stays = false, key = "other") +
                env(thread(id = "t2", working = true), live = false, key = "mine"),
            2,
            false,
        )
        assertTrue(tracker.working(300_000))
        assertTrue(tracker.reconnecting(300_000))
        assertFalse(tracker.working(700_000))
        assertFalse(tracker.reconnecting(700_000))
    }

    @Test
    fun theCardPutsRequestsFirstThenWorkThenWhatEnded() {
        val asking = thread(id = "a", working = true, attention = "command:a")
        val working = thread(id = "w", working = true)
        val ended = WatchEvent(WatchChange.Finished, "env", thread(id = "d", completedAt = "x"))
        val failed = WatchEvent(WatchChange.Failed, "env", thread(id = "f", failed = true))
        val data = watchCardData(listOf(working, asking), listOf(ended, failed), reconnecting = false)
        assertEquals("waiting_for_approval", data["activity_phase"])
        assertEquals("Approval\tFix flaky WebSocket reconnect\tshowcase", data["activity_line_0"])
        assertEquals("Working\tFix flaky WebSocket reconnect\tshowcase", data["activity_line_1"])
        // The latest ending comes first.
        assertTrue(data["activity_line_2"]!!.startsWith("Failed\t"))
        assertTrue(data["activity_line_3"]!!.startsWith("Done\t"))
        assertEquals("2", data["activity_active_count"])
        assertEquals("1", data["activity_attention_count"])
        assertEquals("/threads/env/a", data["activity_path"])
        val card = ActivityPresentation(data, active = true)
        assertEquals("1 needs you", card.summary)
        assertEquals("Approve", card.chip)
    }

    @Test
    fun oneWorkingConversationNamesItselfAndOpensItself() {
        val data = watchCardData(listOf(thread(working = true)), emptyList(), reconnecting = false)
        assertEquals("running", data["activity_phase"])
        assertEquals("/threads/env/t1", data["activity_path"])
        val card = ActivityPresentation(data, active = true)
        assertEquals("Fix flaky WebSocket reconnect", card.summary)
        assertEquals("Working", card.chip)
    }

    @Test
    fun theCardSaysWhenItCannotReachTheMachineOrWaitsForTheRunToStart() {
        val stale = watchCardData(listOf(thread(working = true)), emptyList(), reconnecting = true)
        assertEquals("stale", stale["activity_phase"])
        val starting = watchCardData(emptyList(), emptyList(), reconnecting = false)
        assertEquals("starting", starting["activity_phase"])
        assertEquals("Starting", ActivityPresentation(starting, active = true).summary)
        assertNull(starting["activity_path"])
    }

    @Test
    fun alertsNameTheConversationAndWhatHappened() {
        val asks = WatchEvent(WatchChange.NeedsYou, "env", thread(attention = "command:a"))
        assertEquals("Fix flaky WebSocket reconnect", asks.title)
        assertEquals("Review command · showcase", asks.body)
        assertEquals("local:env:t1:asks:command:a", asks.alertId)
        val failed = WatchEvent(WatchChange.Failed, "env", thread(failed = true))
        assertEquals("Run failed · showcase", failed.body)
        val done =
            WatchEvent(
                WatchChange.Finished,
                "env",
                thread(completedAt = "x", preview = "**Fixed** the race in `reconnect()`.\n\n- Tests pass"),
            )
        assertEquals("Finished · Fixed the race in reconnect(). Tests pass", done.body)
        assertEquals("Finished · showcase", WatchEvent(WatchChange.Finished, "env", thread()).body)
    }

    @Test
    fun previewsBecomeOnePlainLine() {
        assertEquals(
            "Summary See the docs and run npm test",
            plainPreview("## Summary\n> See [the docs](https://example.com) and run `npm test`"),
        )
        assertEquals("snake_case stays", plainPreview("snake_case stays"))
        val long = plainPreview("word ".repeat(100), limit = 20)
        assertEquals(20, long.length)
        assertTrue(long.endsWith("…"))
    }

    @Test
    fun machinesMapToTheConversationsTheirListsShow() {
        val model = ModelSelection("codex", "gpt-5.5")
        fun t3(
            id: String,
            status: String = "idle",
            lineage: JsonObject = JsonObject(emptyMap()),
            snoozedUntil: String? = null,
            childAwaitsUser: Boolean = false,
            archived: Boolean = false,
        ) =
            T3Thread(
                id = id,
                projectId = "p",
                title = "Task $id",
                status = status,
                modelSelection = model,
                activeRunId = null,
                archived = archived,
                preview = "",
                updatedAt = "2026-12-29T10:00:00Z",
                lineage = lineage,
                snoozedUntil = snoozedUntil,
                childAwaitsUser = childAwaitsUser,
            )
        val shell =
            WorkspaceEnvironmentShell(
                connectionId = "c1",
                environmentId = "env one",
                label = "Studio",
                phase = WorkspaceEnvironmentPhase.Live,
                projects = listOf(T3Project("p", "showcase", "/work/showcase")),
                threads =
                    listOf(
                        t3("parent", status = "running"),
                        t3(
                            "child",
                            lineage =
                                JsonObject(
                                    mapOf(
                                        "parentThreadId" to JsonPrimitive("parent"),
                                        "relationshipToParent" to JsonPrimitive("subagent"),
                                    )
                                ),
                            childAwaitsUser = true,
                        ),
                        t3("sleeping", snoozedUntil = "2099-01-01T00:00:00Z"),
                        t3("old", archived = true),
                    ),
                aliasConnectionIds = setOf("c1", "c2"),
            )
        val mapped =
            watchedEnvironments(listOf(shell), "c2", Instant.parse("2026-12-29T10:00:00Z")).single()
        assertEquals("env one", mapped.key)
        assertTrue(mapped.live)
        assertTrue(mapped.stays)
        val parent = mapped.threads.single()
        assertEquals("parent", parent.id)
        assertEquals("showcase", parent.project)
        assertEquals("/threads/env%20one/parent", parent.path)
        assertTrue(parent.working)
        assertEquals("Subagent needs you", parent.attentionLabel)
        assertTrue(parent.attention != null)
        assertFalse(watchedEnvironments(listOf(shell), "c3", Instant.EPOCH).single().stays)
    }
}
