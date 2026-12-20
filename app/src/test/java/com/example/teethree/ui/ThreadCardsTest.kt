package com.example.teethree.ui

import com.example.teethree.data.ChangedFile
import com.example.teethree.data.ChangedTotals
import com.example.teethree.data.TimelineItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadCardsTest {
    private fun item(id: String, type: String, text: String = "", title: String? = null, status: String = "completed") =
        TimelineItem(id, type, text, title, status, 0, streaming = false)

    private val todo =
        item("todo", "todo_list", "completed: Add clamp next to sum\ncompleted: Cover it with tests\nrunning: Document the edge cases")

    /** A file change as the desktop sends it: the path, no diff, the provider's tool name as title. */
    private fun change(id: String, path: String, status: String = "completed") =
        item(id, "file_change", path, title = "edit", status = status)

    private fun checkpoint(id: String, vararg files: ChangedFile, total: ChangedTotals? = null) =
        item(id, "checkpoint").copy(files = files.toList(), filesTotal = total, checkpointId = "saved-$id")

    private fun TimelineItem.inRun(run: String) = copy(runId = run)

    @Test
    fun aTodoListReadsAsPlanSteps() {
        assertEquals(
            listOf(
                PlanStep("Add clamp next to sum", PlanState.Done),
                PlanStep("Cover it with tests", PlanState.Done),
                PlanStep("Document the edge cases", PlanState.Current),
            ),
            planSteps(todo),
        )
        // "running" is what the desktop sends. A provider's own word for it, should one slip
        // through, reads the same.
        assertEquals(PlanState.Current, planSteps(item("t", "todo_list", "in_progress: Ship")).single().state)
        // Unknown statuses are still to do; a step may itself contain a colon.
        assertEquals(
            listOf(PlanStep("Ship it: carefully", PlanState.Pending)),
            planSteps(item("t", "todo_list", "pending: Ship it: carefully\n\n")),
        )
    }

    @Test
    fun aFinishedTurnsCheckpointSaysWhatChanged() {
        val changes =
            turnChanges(
                listOf(
                    change("a", "src/math.ts"),
                    change("b", "test/math.test.ts"),
                    checkpoint("cp", ChangedFile("src/math.ts", 14, 2), ChangedFile("test/math.test.ts", 42, 0)),
                )
            )
        assertEquals(
            TurnChanges(
                listOf(FileDelta("src/math.ts", 14, 2), FileDelta("test/math.test.ts", 42, 0)),
                count = 2, added = 56, removed = 2,
                // The checkpoint whose diff is exactly these changes.
                checkpointId = "saved-cp",
            ),
            changes,
        )
        // A long list arrives cut short, with what all of it adds up to.
        val capped = turnChanges(listOf(checkpoint("cp", ChangedFile("a.ts", 1, 0), total = ChangedTotals(240, 900, 30))))!!
        assertEquals(240, capped.count)
        assertEquals(900, capped.added)
        assertEquals(1, capped.files.size)
    }

    @Test
    fun withoutACheckpointTheAppliedEditsAreListedAndNothingIsCounted() {
        val changes =
            turnChanges(
                listOf(
                    change("a", "src/math.ts"),
                    item("r", "tool", title = "Read package.json"),
                    change("b", "test/math.test.ts"),
                    change("c", "src/math.ts"),
                    // None of these changed anything.
                    change("p", "src/pending.ts", status = "running"),
                    change("d", "src/declined.ts", status = "cancelled"),
                    change("f", "src/failed.ts", status = "failed"),
                )
            )!!
        // In the order first touched, named by the file and not by the provider's tool name.
        assertEquals(listOf("src/math.ts", "test/math.test.ts"), changes.files.map(FileDelta::path))
        assertEquals(2, changes.count)
        // The desktop sends no diff, so the lines are unknown: not zero.
        assertNull(changes.added)
        assertNull(changes.removed)
        assertNull(changes.files.first().added)
        // No checkpoint says so: there is no diff that is this card's to open.
        assertNull(changes.checkpointId)
        assertNull(turnChanges(listOf(change("p", "src/pending.ts", status = "running"))))
        // One patch can touch several files.
        val patch = change("x", "a.kt").copy(files = listOf(ChangedFile("a.kt"), ChangedFile("b.kt"), ChangedFile("c.kt")))
        assertEquals(listOf("a.kt", "b.kt", "c.kt"), turnChanges(listOf(patch))!!.files.map(FileDelta::path))
    }

    @Test
    fun aProviderThatCountsItsEditsHasItsCountsAddedUp() {
        fun counted(id: String, path: String, added: Int, removed: Int) =
            change(id, path).copy(files = listOf(ChangedFile(path, added, removed)))
        val changes = turnChanges(listOf(counted("a", "src/a.ts", 3, 1), counted("b", "src/a.ts", 2, 0)))!!
        assertEquals(listOf(FileDelta("src/a.ts", 5, 1)), changes.files)
        assertEquals(5, changes.added)
    }

    @Test
    fun aTurnHangsItsPlanUnderTheRequestAndItsChangesUnderTheReply() {
        val timeline =
            listOf(
                item("u1", "user", "Add a clamp helper"),
                item("old", "todo_list", "running: Add clamp next to sum"),
                item("r", "tool", title = "Read src/math.ts"),
                change("e", "src/math.ts"),
                todo,
                item("a1", "assistant", "The helper is ready."),
                checkpoint("cp", ChangedFile("src/math.ts", 2, 0)),
                item("u2", "user", "Document the edge cases"),
                item("a2", "assistant", "On it."),
            )
        val extras = turnExtras(timeline)
        // One card per turn, showing the latest state of its to-do list.
        assertEquals(mapOf("u1" to todo), extras.plans)
        assertEquals(listOf("a1"), extras.changes.keys.toList())
        assertEquals(listOf(FileDelta("src/math.ts", 2, 0)), extras.changes.getValue("a1").files)
        // The newest plan stays the live one across a later reply that made no plan of its own.
        assertEquals("u1", extras.lastPlanAnchor)
    }

    @Test
    fun steeringDoesNotSplitATurn() {
        val later = item("t2", "todo_list", "completed: Add clamp\nrunning: Cover it")
        val timeline =
            listOf(
                item("u1", "user", "Add a clamp helper"),
                item("t1", "todo_list", "running: Add clamp"),
                change("e1", "src/math.ts"),
                item("u2", "user", "Also cover it with tests").copy(steer = true),
                later,
                change("e2", "test/math.test.ts"),
                item("a", "assistant", "Done."),
            )
        val extras = turnExtras(timeline)
        // One plan, under the message that opened the turn, and one card with both files.
        assertEquals(mapOf("u1" to later), extras.plans)
        assertEquals("u1", extras.lastPlanAnchor)
        assertEquals(listOf("src/math.ts", "test/math.test.ts"), extras.changes.getValue("a").files.map(FileDelta::path))
    }

    @Test
    fun aTurnStillGoingHasNoChangesCardYet() {
        val timeline =
            listOf(
                item("u1", "user", "First"),
                change("e1", "a.ts"),
                item("a1", "assistant", "Done."),
                item("u2", "user", "Second"),
                change("e2", "b.ts"),
                item("a2", "assistant", "Let me also check the tests."),
            )
        // The earlier turn is settled either way; the newest only once it is over.
        assertEquals(listOf("a1"), turnExtras(timeline, running = true).changes.keys.toList())
        assertEquals(listOf("a1", "a2"), turnExtras(timeline, running = false).changes.keys.toList())
    }

    @Test
    fun aRunWokenByFinishedBackgroundWorkKeepsItsOwnChanges() {
        // You ask once. The agent edits a.kt, hands work off and replies; when its subagents
        // finish the desktop wakes it with a notice, and that second run edits b.kt.
        val timeline =
            listOf(
                item("u1", "user", "Add a clamp helper").inRun("r1"),
                change("e1", "a.kt").inRun("r1"),
                item("a1", "assistant", "Handed the tests off.").inRun("r1"),
                checkpoint("cp1", ChangedFile("a.kt", 3, 0)).inRun("r1"),
                item("n", "notification", "Subagents finished").inRun("r2"),
                change("e2", "b.kt").inRun("r2"),
                item("a2", "assistant", "All done.").inRun("r2"),
                checkpoint("cp2", ChangedFile("b.kt", 5, 1)).inRun("r2"),
            )
        val extras = turnExtras(timeline)
        // A checkpoint covers what changed since the run before it: each reply gets its own.
        assertEquals(listOf("a1", "a2"), extras.changes.keys.toList())
        assertEquals(listOf(FileDelta("a.kt", 3, 0)), extras.changes.getValue("a1").files)
        assertEquals("saved-cp2", extras.changes.getValue("a2").checkpointId)
        // While the subagents work the first run is over and saved: its card is already there.
        val parked = turnExtras(timeline.take(4), running = true)
        assertEquals(listOf("a1"), parked.changes.keys.toList())
        // The second run, still going, has none yet.
        assertEquals(listOf("a1"), turnExtras(timeline.take(7), running = true).changes.keys.toList())
    }

    @Test
    fun aRunThatEndedWithoutAReplyKeepsItsChangesWhereItEnded() {
        val stopped =
            listOf(
                item("u1", "user", "Refactor the parser"),
                change("e1", "a.kt"),
                change("e2", "b.kt"),
                item("stop", "run_interrupt_result", title = "Stopped"),
                checkpoint("cp", ChangedFile("a.kt", 4, 4), ChangedFile("b.kt", 1, 0)),
            )
        // Stopped before the agent wrote anything: the card stands where the run was saved.
        assertEquals(listOf("cp"), turnExtras(stopped).changes.keys.toList())
        // Failed without being saved: under its last step.
        assertEquals(listOf("stop"), turnExtras(stopped.dropLast(1)).changes.keys.toList())
        assertEquals(2, turnExtras(stopped.dropLast(1)).changes.getValue("stop").count)
        // Still going: nothing yet.
        assertTrue(turnExtras(stopped.dropLast(1), running = true).changes.isEmpty())
        // A to-do list or the request itself is never where the changes stand.
        assertTrue(turnExtras(listOf(item("u1", "user", "Hi"), todo)).changes.isEmpty())
    }

    @Test
    fun aPlanWhoseRequestIsNotLoadedStandsInPlace() {
        val extras = turnExtras(listOf(item("r", "tool", title = "Read a.ts"), todo, item("a", "assistant", "Done.")))
        assertEquals(mapOf("todo" to todo), extras.plans)
        assertEquals("todo", extras.lastPlanAnchor)
        assertTrue(extras.changes.isEmpty())
        assertNull(turnExtras(listOf(item("u", "user", "Hi"))).lastPlanAnchor)
    }

    @Test
    fun aRowsOutcomeIsTheFirstPlainLineOfTheLastMessage() {
        assertEquals("Done. All six tests pass.", plainFirstLine("\n## **Done.** All six `tests` pass.\nMore below"))
        assertEquals("Added clamp() next to sum()", plainFirstLine("- Added clamp() next to sum()"))
        assertEquals("2 risks flagged", plainFirstLine("1. 2 risks flagged"))
        assertEquals("Renamed test_math.py for clarity", plainFirstLine("_Renamed_ test_math.py for clarity"))
        assertNull(plainFirstLine("  \n\n"))
    }

    @Test
    fun plansAndCheckpointsAreNotStepsAndAProposedPlanNeverFolds() {
        val timeline =
            listOf(
                item("u", "user", "Go"),
                todo,
                item("r1", "tool", title = "Read a.ts"),
                item("r2", "tool", title = "Read b.ts", status = "running"),
                checkpoint("cp", ChangedFile("a.ts", 1, 0)),
                item("p", "plan", "## Proposed plan"),
                item("r3", "tool", title = "Read c.ts"),
            )
        val steps = activitySteps(timeline)
        assertNull(steps[1])
        assertNull(steps[4])
        // The two real steps form one segment, led by the first of them.
        assertEquals(ActivityStep("r1", first = true, count = 2, working = 1, failed = 0), steps[2])
        assertEquals(ActivityStep("r1", first = false, count = 2, working = 1, failed = 0), steps[3])
        // The proposed plan stands alone, and the steps after it start a new segment.
        assertNull(steps[5])
        assertEquals(ActivityStep("r3", first = true, count = 1, working = 0, failed = 0), steps[6])
    }

    @Test
    fun onlyAFinishedRunsLastReplyCanBeCopiedOrShared() {
        val timeline =
            listOf(
                item("u1", "user", "Add a clamp helper").inRun("r1"),
                item("a0", "assistant", "Let me read the file first.").inRun("r1"),
                change("e1", "a.kt").inRun("r1"),
                item("a1", "assistant", "Handed the tests off.").inRun("r1"),
                checkpoint("cp1", ChangedFile("a.kt", 3, 0)).inRun("r1"),
                item("n", "notification", "Subagents finished").inRun("r2"),
                item("a2", "assistant", "All done.").inRun("r2"),
                item("u2", "user", "Thanks").inRun("r3"),
                item("a3", "assistant", "Checking the docs too.").inRun("r3"),
            )
        // An interim comment is not the answer; each run's last reply is.
        assertEquals(setOf("a1", "a2", "a3"), turnExtras(timeline).replies)
        // While the newest run goes on, its latest reply may still be an interim comment.
        assertEquals(setOf("a1", "a2"), turnExtras(timeline, running = true).replies)
        val streaming = timeline.dropLast(1) + item("a3", "assistant", "Check").copy(streaming = true)
        assertEquals(setOf("a1", "a2"), turnExtras(streaming).replies)
        val long = "x".repeat(100_001)
        assertEquals(100_000, shareableReply(long).length)
        assertTrue(shareableReply(long).endsWith("…"))
        assertEquals("short", shareableReply("short"))
    }
}
