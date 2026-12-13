package com.example.teethree.ui

import com.example.teethree.data.ModelSelection
import com.example.teethree.data.T3Thread
import com.example.teethree.data.activityLabel
import com.example.teethree.data.WorkspaceEnvironmentPhase
import com.example.teethree.data.WorkspaceEnvironmentShell
import com.example.teethree.data.attentionQueue
import com.example.teethree.data.backgroundWorkLabel
import com.example.teethree.data.backgroundWorkRuns
import com.example.teethree.data.completedSinceVisit
import com.example.teethree.data.holdsReview
import com.example.teethree.data.ownRunLive
import com.example.teethree.data.listedAncestorId
import com.example.teethree.data.subagentRequests
import com.example.teethree.data.threadCanSnooze
import com.example.teethree.data.threadSnoozed
import com.example.teethree.data.waitingOn
import com.example.teethree.data.withSubagentRequests
import com.example.teethree.data.isWorking
import com.example.teethree.data.parseThread
import com.example.teethree.data.subagentsRunning
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubagentsTest {
    private fun json(value: String) = Json.parseToJsonElement(value)

    private fun thread(status: String = "completed", tasks: String = "[]", running: Int = 0) =
        T3Thread(
            id = "t", projectId = "p", title = "Add clamp helper", status = status,
            modelSelection = ModelSelection("codex", "Codex"), activeRunId = null, archived = false,
            preview = "", updatedAt = "2026-11-06T10:00:00Z",
            pendingBackgroundTasks = json(tasks).jsonArray, runningSubagentCount = running,
        )

    @Test
    fun aTaskIsStillWorkingWhileWorkItHandedOffIsGoing() {
        // Its own run is over; nothing is in the background: finished.
        assertFalse(thread().isWorking())
        // The desktop's rule: subagents and background tasks hold a task open...
        assertTrue(thread(tasks = """[{"taskId":"a","kind":"subagent"}]""").isWorking())
        assertTrue(thread(tasks = """[{"taskId":"b","kind":"background_task"}]""").isWorking())
        // ...a command or a monitor left running does not, unless the agent waits for it.
        assertFalse(thread(tasks = """[{"taskId":"c","kind":"command"},{"taskId":"m","kind":"monitor"}]""").isWorking())
        val awaited = thread(tasks = """[{"taskId":"c","kind":"command","awaited":true}]""")
        assertTrue(awaited.isWorking())
        assertEquals("Working in the background", awaited.activityLabel())
        // The count alone is enough: the desktop sends no list while the agent's own run is going.
        assertTrue(thread(running = 2).isWorking())
    }

    private val watch =
        """[{"taskId":"pull-request-watch:github.com/o/r#12","description":"Watching pull request #12","kind":"monitor","awaited":true}]"""

    @Test
    fun aWatchedPullRequestWaitsItDoesNotWork() {
        val watching = thread(tasks = watch).copy(latestRunCompletedAt = "2026-11-06T10:00:00Z", lastVisitedAt = "2026-11-06T09:00:00Z")
        // The desktop holds the task open, for days if need be, but nobody is working.
        assertFalse(watching.backgroundWorkRuns())
        assertFalse(watching.isWorking())
        // Not done either: it says what it waits for, and is not announced as finished.
        assertEquals("Watching pull request #12", watching.waitingOn())
        assertEquals("Watching pull request #12", watching.activityLabel())
        assertFalse(watching.completedSinceVisit())
        assertTrue(watching.copy(pendingBackgroundTasks = json("[]").jsonArray).completedSinceVisit())
        // A watch next to real work does not hide the work.
        val both = thread(tasks = watch.dropLast(1) + """,{"taskId":"a","kind":"subagent"}]""")
        assertTrue(both.isWorking())
        assertNull(both.waitingOn())
        assertEquals("1 subagent running", both.activityLabel())
        assertNull(thread().waitingOn())
        // A watch the agent no longer waits on, once the checks are in, holds nothing: done.
        val left = thread(tasks = watch.replace(""","awaited":true""", ""))
        assertNull(left.waitingOn())
        assertEquals("Done", left.activityLabel())
    }

    @Test
    fun workStillGoingIsNotAnnouncedAsFinished() {
        val handedOff =
            thread(tasks = """[{"taskId":"a","kind":"subagent"}]""")
                .copy(latestRunCompletedAt = "2026-11-06T10:00:00Z", lastVisitedAt = "2026-11-06T09:00:00Z")
        // Its own run completed after you last looked, but its subagent has not.
        assertFalse(handedOff.completedSinceVisit())
        assertTrue(handedOff.copy(pendingBackgroundTasks = json("[]").jsonArray).completedSinceVisit())
        assertEquals("Stopping", thread(running = 1).copy(latestRunStopRequested = true).activityLabel())
    }

    @Test
    fun aFailedRunStaysFailedWhateverItLeftBehind() {
        val failed = thread(status = "failed", tasks = """[{"taskId":"a","kind":"subagent"}]""")
        assertFalse(failed.isWorking())
        assertEquals("Run failed", failed.activityLabel())
        assertFalse(thread(status = "failed", tasks = watch).isWorking())
        assertNull(thread(status = "failed", tasks = watch).waitingOn())
    }

    @Test
    fun onlyTheAgentsOwnRunCanBeSteered() {
        assertFalse(thread(tasks = """[{"taskId":"a","kind":"subagent"}]""").ownRunLive())
        assertTrue(thread(status = "running").ownRunLive())
        assertTrue(thread().copy(activeRunId = "run").ownRunLive())
        // Other work the agent waits on is named by what it is.
        assertEquals(
            "npm run build",
            thread(tasks = """[{"taskId":"c","kind":"command","awaited":true,"description":" npm run build "}]""").backgroundWorkLabel(),
        )
        assertNull(thread(tasks = """[{"taskId":"a","kind":"subagent","description":"Tests"}]""").backgroundWorkLabel())
        assertNull(thread(tasks = watch).backgroundWorkLabel())
    }

    private fun child(id: String, parent: String?, asks: Boolean = false, listed: Boolean = false) =
        thread().copy(
            id = id,
            lineage =
                json(
                    if (listed) """{"parentThreadId":null,"relationshipToParent":null}"""
                    else """{"parentThreadId":${parent?.let { "\"$it\"" }},"relationshipToParent":"subagent"}"""
                ).jsonObject,
            childAwaitsUser = asks,
        )

    @Test
    fun aSubagentThatAsksMakesItsParentsNeedYou() {
        val threads =
            listOf(
                child("root", null, listed = true),
                child("mid", "root"),
                child("leaf", "mid", asks = true),
                child("other", null, listed = true),
            )
        // Every thread above it, up to the one a list shows, points at the next one down: the
        // conversation a row of its own tray opens.
        assertEquals(mapOf("mid" to "leaf", "root" to "mid"), subagentRequests(threads))
        val shown = threads.withSubagentRequests()
        val root = shown.first { it.id == "root" }
        assertTrue(root.needsAttention)
        assertEquals("Subagent needs you", root.activityLabel())
        assertFalse(shown.first { it.id == "other" }.needsAttention)
        // Nobody asking: the list is handed back as it is.
        val quiet = threads.map { it.copy(childAwaitsUser = false) }
        assertTrue(quiet.withSubagentRequests() === quiet)
        assertTrue(subagentRequests(threads.map { if (it.id == "leaf") it.copy(archived = true) else it }).isEmpty())
        // From a subagent, or its subagent, the way back is the conversation the list shows.
        assertEquals("root", listedAncestorId(threads[2], threads))
        assertEquals("root", listedAncestorId(threads[0], threads))
        assertNull(listedAncestorId(child("lost", "gone"), threads))
    }

    @Test
    fun aRequestOfItsOwnComesBeforeItsSubagents() {
        val asking = child("leaf", "root", asks = true)
        fun shown(root: T3Thread) = listOf(root, asking).withSubagentRequests().first { it.id == "root" }
        // Its own approval is answered right there, so that is what it says.
        val own = child("root", null, listed = true).copy(needsAttention = true, hasPendingRuntimeRequest = true, pendingRequestKind = "command")
        assertEquals("Review command", shown(own).activityLabel())
        // A plan to review can wait; the subagent is blocked.
        val plan = child("root", null, listed = true).copy(needsAttention = true, interactionMode = "plan")
        assertEquals("Subagent needs you", shown(plan).activityLabel())
    }

    @Test
    fun aSideChatThatAsksFlagsOnlyTheConversationItWasOpenedFrom() {
        fun sideChat(id: String, parent: String) =
            thread().copy(
                id = id,
                lineage = json("""{"parentThreadId":"$parent","relationshipToParent":null,"sideChat":true}""").jsonObject,
                childAwaitsUser = true,
            )
        val threads = listOf(child("root", null, listed = true), child("mid", "root"), sideChat("side", "mid"), sideChat("aside", "root"))
        // A side chat speaks for its own parent, not for everything above it.
        assertEquals(mapOf("mid" to "side", "root" to "aside"), subagentRequests(threads))
        val root = threads.withSubagentRequests().first { it.id == "root" }
        assertEquals("Side chat needs you", root.activityLabel())
        assertFalse(threadCanSnooze(root))
    }

    @Test
    fun aReviewInOrderStaysWhileTheConversationStillNeedsYou() {
        fun family(root: T3Thread, asks: Boolean = false) =
            listOf(root, child("mid", "root"), child("leaf", "mid", asks = asks)).withSubagentRequests()
        val quiet = child("root", null, listed = true)
        // A plan to review, or a card to fill in, holds it on every page of the conversation:
        // stepping into a subagent and back is not an answer.
        val plan = quiet.copy(needsAttention = true, interactionMode = "plan")
        assertTrue(holdsReview("root", openRequests = false, family(plan)))
        val card = quiet.copy(needsAttention = true, hasPendingRuntimeRequest = true, pendingRequestKind = "user_input")
        assertTrue(holdsReview("root", openRequests = false, family(card)))
        // A subagent two levels down that asks holds it, until it is answered.
        assertTrue(holdsReview("root", openRequests = false, family(quiet, asks = true)))
        assertFalse(holdsReview("root", openRequests = false, family(quiet)))
        // Its own request answered while a subagent still asks: nothing lets go in between.
        val own = quiet.copy(needsAttention = true, hasPendingRuntimeRequest = true, pendingRequestKind = "command")
        assertTrue(holdsReview("root", openRequests = false, family(own, asks = true)))
        assertTrue(holdsReview("root", openRequests = false, family(quiet, asks = true)))
        // A request open on the page holds it before the list has heard of it.
        assertTrue(holdsReview("root", openRequests = true, family(quiet)))
        // Another conversation needing you is not this one's business, nor is one you settled.
        assertFalse(holdsReview("other", openRequests = false, family(plan)))
        assertFalse(holdsReview("root", openRequests = false, family(plan.copy(archived = true))))
        // Snoozed, it is off the list of what needs you, and the review moves on...
        val now = java.time.Instant.parse("2026-11-06T10:00:00Z")
        val asleep = plan.copy(snoozedUntil = "2026-11-07T10:00:00Z")
        assertFalse(holdsReview("root", openRequests = false, family(asleep), now))
        // ...unless a subagent of its asks, which wakes it, or a request is open on the page.
        assertTrue(holdsReview("root", openRequests = false, family(asleep, asks = true), now))
        assertTrue(holdsReview("root", openRequests = true, family(asleep), now))
        // Once the snooze is over it holds again.
        assertTrue(holdsReview("root", openRequests = false, family(asleep), java.time.Instant.parse("2026-11-08T10:00:00Z")))
        // A question you slept on stays open on its own page and still lets the review go, there
        // and in a subagent; asked again since the snooze, it holds.
        val sleptOn =
            card.copy(
                pendingRequestAt = "2026-11-06T08:00:00Z",
                snoozedAt = "2026-11-06T09:00:00Z",
                snoozedUntil = "2026-11-07T10:00:00Z",
            )
        assertFalse(holdsReview("root", openRequests = true, family(sleptOn), now))
        assertFalse(holdsReview("root", openRequests = false, family(sleptOn), now))
        assertTrue(holdsReview("root", openRequests = true, family(sleptOn.copy(pendingRequestAt = "2026-11-06T09:30:00Z")), now))
        // A subagent of its that asks wakes it, slept-on question or not.
        assertTrue(holdsReview("root", openRequests = false, family(sleptOn, asks = true), now))
    }

    @Test
    fun aQuestionCanBeSleptOnUntilAnotherIsAsked() {
        val now = java.time.Instant.parse("2026-11-06T10:00:00Z")
        val question =
            child("root", null, listed = true).copy(
                needsAttention = true, hasPendingRuntimeRequest = true, pendingRequestKind = "user_input",
                pendingRequestAt = "2026-11-06T08:00:00Z",
            )
        // The desktop takes a snooze over a question, though not over an approval.
        assertTrue(threadCanSnooze(question))
        assertFalse(threadCanSnooze(question.copy(pendingRequestKind = "command")))
        // Snoozed after it was asked: it sleeps, off the list of what needs you.
        val asleep = question.copy(snoozedAt = "2026-11-06T09:00:00Z", snoozedUntil = "2026-11-07T10:00:00Z")
        assertTrue(threadSnoozed(asleep, now))
        fun queue(vararg threads: T3Thread) =
            listOf(WorkspaceEnvironmentShell("c", "e", "desk", WorkspaceEnvironmentPhase.Live, threads = threads.toList()))
                .attentionQueue(now).map { it.threadId }
        assertTrue(queue(asleep).isEmpty())
        assertEquals(listOf("root"), queue(question))
        // Asked in the very moment of the snooze counts as asked before it.
        assertTrue(threadSnoozed(asleep.copy(pendingRequestAt = "2026-11-06T09:00:00Z"), now))
        // Asked since the snooze, or at a time nobody knows: it is awake.
        assertFalse(threadSnoozed(asleep.copy(pendingRequestAt = "2026-11-06T09:30:00Z"), now))
        assertFalse(threadSnoozed(asleep.copy(pendingRequestAt = null), now))
        assertFalse(threadSnoozed(asleep.copy(snoozedAt = null), now))
        // An approval is never slept on.
        assertFalse(threadSnoozed(asleep.copy(pendingRequestKind = "command"), now))
        // A subagent that asks wakes it whatever it sleeps on, and takes the snooze away. What it
        // asks itself is still what it says.
        val family = listOf(asleep, child("leaf", "root", asks = true)).withSubagentRequests()
        assertEquals("Answer a question", family[0].activityLabel())
        assertFalse(threadSnoozed(family[0], now))
        assertFalse(threadCanSnooze(family[0]))
        assertEquals(listOf("root"), queue(asleep, child("leaf", "root", asks = true)))
    }

    @Test
    fun aSubagentThatAsksWakesASnoozedTask() {
        val now = java.time.Instant.parse("2026-11-06T10:00:00Z")
        val threads =
            listOf(
                child("root", null, listed = true).copy(snoozedUntil = "2026-11-07T10:00:00Z"),
                child("leaf", "root", asks = true),
            )
        // Snoozed until tomorrow, and nothing of its own to raise a hand for...
        assertTrue(threadSnoozed(threads[0], now))
        // ...but its subagent is blocked on you: it is back among the chats that need you.
        assertFalse(threadSnoozed(threads.withSubagentRequests()[0], now))
        val source = WorkspaceEnvironmentShell("c", "e", "desk", WorkspaceEnvironmentPhase.Live, threads = threads)
        assertEquals(listOf("root"), listOf(source).attentionQueue(now).map { it.threadId })
        val quiet = source.copy(threads = threads.map { it.copy(childAwaitsUser = false) })
        assertTrue(listOf(quiet).attentionQueue(now).isEmpty())
        // Snoozing it again would change nothing while the subagent waits, so it is not offered;
        // nor is it for a request of its own or a message from a guest.
        assertFalse(threadCanSnooze(threads.withSubagentRequests()[0]))
        assertTrue(threadCanSnooze(quiet.threads.withSubagentRequests()[0]))
        assertFalse(threadCanSnooze(threads[0].copy(hasPendingRuntimeRequest = true)))
        assertFalse(threadCanSnooze(threads[0].copy(pendingGuestMessageCount = 1)))
    }

    @Test
    fun theDesktopsRuleForASubagentThatNeedsYouIsRead() {
        fun shell(request: String, extra: String = "", source: String = "mobile") =
            parseThread(
                json(
                    """{"id":"t","projectId":"p","title":"T","status":"running","modelSelection":{"instanceId":"codex","model":"m"},"updatedAt":"2026-11-06T10:00:00Z","creationSource":"$source","lineage":{"parentThreadId":"root","relationshipToParent":"subagent"},"pendingRuntimeRequest":$request$extra}"""
                ).jsonObject,
                archived = false,
            )
        assertTrue(shell("""{"id":"r","kind":"command"}""").childAwaitsUser)
        // When it was asked is kept: a question older than a snooze does not end the snooze.
        assertEquals("2026-11-06T08:00:00Z", shell("""{"id":"r","kind":"user_input","createdAt":"2026-11-06T08:00:00Z"}""").pendingRequestAt)
        assertNull(shell("""{"id":"r","kind":"user_input"}""").pendingRequestAt)
        // Its coordinator answers a subagent's questions, unless only you may.
        assertFalse(shell("""{"id":"r","kind":"user_input"}""").childAwaitsUser)
        assertTrue(shell("""{"id":"r","kind":"user_input","userOnly":true}""").childAwaitsUser)
        assertFalse(shell("""{"id":"r","kind":"auth_refresh"}""").childAwaitsUser)
        // A provider's built-in subagent asks on its parent instead.
        assertFalse(shell("""{"id":"r","kind":"command"}""", source = "provider").childAwaitsUser)
        // A request left over from a run that is no longer going does not count.
        assertFalse(shell("""{"id":"r","kind":"command"}""", ""","activityRunStatus":null""").childAwaitsUser)
        assertTrue(shell("""{"id":"r","kind":"command"}""", ""","activityRunStatus":"waiting"""").childAwaitsUser)
        // A side chat is yours alone: whatever it asks, it asks you.
        fun sideChat(request: String) =
            parseThread(
                json(
                    """{"id":"s","projectId":"p","title":"T","status":"idle","modelSelection":{"instanceId":"codex","model":"m"},"updatedAt":"2026-11-06T10:00:00Z","lineage":{"parentThreadId":"root","relationshipToParent":null,"sideChat":true},"pendingRuntimeRequest":$request}"""
                ).jsonObject,
                archived = false,
            )
        assertTrue(sideChat("""{"id":"r","kind":"user_input"}""").childAwaitsUser)
        assertTrue(sideChat("""{"id":"r","kind":"command"}""").childAwaitsUser)
        assertFalse(sideChat("""{"id":"r","kind":"auth_refresh"}""").childAwaitsUser)
    }

    @Test
    fun theListSaysWhoIsBusyInsteadOfDone() {
        assertEquals("Done", thread().activityLabel())
        assertEquals("1 subagent running", thread(tasks = """[{"taskId":"a","kind":"subagent"}]""").activityLabel())
        assertEquals("3 subagents running", thread(running = 3).activityLabel())
        assertEquals("Working in the background", thread(tasks = """[{"taskId":"b","kind":"background_task"}]""").activityLabel())
        // The larger of the two counts: the list can lag behind the counter and the other way round.
        assertEquals(2, thread(tasks = """[{"taskId":"a","kind":"subagent"},{"taskId":"b","kind":"subagent"}]""", running = 1).subagentsRunning())
    }

    @Test
    fun theDesktopsSubagentCountIsRead() {
        val parsed =
            parseThread(
                json("""{"id":"t","projectId":"p","title":"T","status":"completed","modelSelection":{"instanceId":"codex","model":"m"},"updatedAt":"2026-11-06T10:00:00Z","runningSubagentCount":2}""").jsonObject,
                archived = false,
            )
        assertEquals(2, parsed.runningSubagentCount)
        assertTrue(parsed.isWorking())
    }

    private fun agent(id: String, status: String, extra: String = "") =
        json("""{"id":"$id","status":"$status","prompt":"Write the edge-case tests\nfor clamp()","title":null,"result":null,"startedAt":"2026-11-06T10:00:00Z","updatedAt":"2026-11-06T10:01:00Z","childThreadId":null$extra}""").jsonObject

    @Test
    fun subagentRecordsBecomeTrayRowsWithTheActiveOnesFirst() {
        val rows =
            subagentInfos(
                listOf(
                    agent("done", "completed", ""","title":"API diff check","result":"**Public surface unchanged**\nDetails"""").let { JsonObject(it) },
                    agent("a", "running", ""","title":"Edge-case tests","progress":"Writing NaN & Infinity cases","childThreadId":"child-a""""),
                    agent("b", "waiting"),
                    agent("c", "failed"),
                    agent("w", "running", ""","workflow":{"name":"review-changes","phases":[],"agents":[]}"""),
                )
            )
        assertEquals(listOf("a", "b", "w", "done", "c"), rows.map(SubagentInfo::id))
        val a = rows.first()
        assertEquals("Edge-case tests", a.title)
        assertEquals("Writing NaN & Infinity cases", a.detail)
        assertEquals(SubagentState.Active, a.state)
        assertEquals("child-a", a.childThreadId)
        // No title: the first line of what it was asked. No progress yet: its state in a word.
        assertEquals("Write the edge-case tests", rows[1].title)
        assertEquals("Waiting", rows[1].detail)
        // A workflow goes by its name.
        assertEquals("review-changes", rows[2].title)
        // Finished: how it ended, without the Markdown.
        assertEquals(SubagentState.Done, rows[3].state)
        assertEquals("Public surface unchanged", rows[3].detail)
        assertEquals(SubagentState.Failed, rows[4].state)
        assertNull(subagentInfos(emptyList()).firstOrNull())
    }

    @Test
    fun whatEarlierRunsHandedOffIsNotInTheTray() {
        fun inRun(id: String, status: String, run: String, started: String) =
            agent(id, status, ""","runId":"$run"""").let {
                JsonObject(it + ("startedAt" to json("\"$started\"")))
            }
        val rows =
            subagentInfos(
                listOf(
                    inRun("old", "completed", "run-1", "2026-11-06T09:00:00Z"),
                    inRun("done", "completed", "run-2", "2026-11-06T10:00:00Z"),
                    inRun("now", "running", "run-2", "2026-11-06T10:01:00Z"),
                    // Still going from before: it is working, so it shows.
                    inRun("long", "running", "run-1", "2026-11-06T09:30:00Z"),
                )
            )
        assertEquals(listOf("now", "long", "done"), rows.map(SubagentInfo::id))
        // With nothing working, the newest run's subagents are the ones on show.
        val settled =
            subagentInfos(
                listOf(
                    inRun("old", "completed", "run-1", "2026-11-06T09:00:00Z"),
                    inRun("new", "idle", "run-2", "2026-11-06T10:00:00Z"),
                )
            )
        assertEquals(listOf("new"), settled.map(SubagentInfo::id))
        assertEquals(SubagentState.Idle, settled.single().state)
        // The run on screen decides, when it is known. A workflow that an earlier run started and
        // finished stays on the conversation's list for good, and is history here.
        val workflow =
            JsonObject(
                inRun("flow", "completed", "run-1", "2026-11-06T09:00:00Z") +
                    ("workflow" to json("""{"name":"review-changes","phases":[],"agents":[]}"""))
            )
        assertEquals(listOf("flow"), subagentInfos(listOf(workflow)).map(SubagentInfo::id))
        assertTrue(subagentInfos(listOf(workflow), currentRunId = "run-2").isEmpty())
        // The run on screen keeps its finished subagents while one from an earlier run still works.
        val mixed =
            subagentInfos(
                listOf(
                    inRun("b", "running", "run-1", "2026-11-06T09:00:00Z"),
                    inRun("c", "completed", "run-2", "2026-11-06T10:00:00Z"),
                ),
                currentRunId = "run-2",
            )
        assertEquals(listOf("b", "c"), mixed.map(SubagentInfo::id))
    }

    @Test
    fun theSubagentThatWaitsOnYouIsAlwaysAmongTheRowsShown() {
        fun row(id: String, child: String? = "child-$id") =
            SubagentInfo(id, id, "", SubagentState.Active, null, child)
        val agents = listOf(row("a"), row("b", child = null), row("c"), row("d"))
        // Nobody asks: the first rows in order, and one without a conversation keeps its place.
        assertEquals(listOf("a", "b"), shownSubagents(agents, 2, null).map(SubagentInfo::id))
        // The one that asks would fall under "and 2 more": it takes the last row instead.
        assertEquals(listOf("a", "d"), shownSubagents(agents, 2, "child-d").map(SubagentInfo::id))
        // Already in sight: nothing moves.
        assertEquals(listOf("a", "b"), shownSubagents(agents, 2, "child-a").map(SubagentInfo::id))
        assertTrue(shownSubagents(agents, 0, "child-d").isEmpty())
    }

    @Test
    fun titlesReadAsTheDesktopShowsThem() {
        assertEquals("API diff check", subagentTitle("Subagent: API diff check"))
        assertEquals("Edge Case Tests", subagentTitle("/root/agents/edge_case_tests/"))
        assertEquals("Review the diff", subagentTitle("Review the diff"))
    }

    @Test
    fun theTraySumsItselfUp() {
        val rows = subagentInfos(listOf(agent("a", "running"), agent("b", "pending"), agent("d", "completed"), agent("f", "interrupted")))
        assertEquals("Subagents · 2 active · 1 done · 1 stopped", subagentCounts(rows))
        assertEquals(
            "Subagents · 1 failed · 1 idle",
            subagentCounts(subagentInfos(listOf(agent("x", "failed"), agent("i", "idle")))),
        )
        assertEquals("Subagents · 1 done", subagentCounts(rows.filter { it.id == "d" }))
        assertEquals("1 subagent", subagentCount(1))
        assertEquals("4 subagents", subagentCount(4))
    }

    @Test
    fun theTrayLeavesTheConversationItsRoom() {
        assertEquals(4, subagentRows(915.dp, keyboardUp = false))
        assertEquals(3, subagentRows(800.dp, keyboardUp = false))
        assertEquals(2, subagentRows(700.dp, keyboardUp = false))
        assertEquals(1, subagentRows(600.dp, keyboardUp = false))
        // Landscape, a small split window, or the keyboard: the step line's count is enough.
        assertEquals(0, subagentRows(400.dp, keyboardUp = false))
        assertEquals(0, subagentRows(915.dp, keyboardUp = true))
    }

    @Test
    fun elapsedTimesStayCompact() {
        assertEquals("0s", elapsedCompact(-5))
        assertEquals("42s", elapsedCompact(42_900))
        assertEquals("1m", elapsedCompact(61_000))
        assertEquals("59m", elapsedCompact(59 * 60_000L + 59_000))
        assertEquals("1h", elapsedCompact(3_600_000))
        assertEquals("2h 5m", elapsedCompact(2 * 3_600_000L + 5 * 60_000))
    }
}
