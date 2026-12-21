package com.example.teethree.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadSearchToolsTest {
    @Test
    fun progressiveResultKeepsActualOccurrenceBeforeTheCompleteCountArrives() {
        val partial =
            parseThreadFindResult(
                json(
                    """{"complete":false,"snapshotSequence":4,"totalMatches":1,"activeIndex":0,"match":{"entryId":"message-old","runId":"run","occurrence":7}}"""
                )
            )
        assertFalse(partial.complete)
        assertEquals(7, partial.match!!.occurrence)
        val complete =
            parseThreadFindResult(
                json(
                    """{"snapshotSequence":4,"totalMatches":15,"activeIndex":9,"match":{"entryId":"message-old","runId":"run","occurrence":7},"navigation":[{"entryId":"previous","runId":null,"startIndex":0,"count":2},{"entryId":"message-old","runId":"run","startIndex":2,"count":10},{"entryId":"next","runId":null,"startIndex":12,"count":3}]}"""
                )
            )
        assertTrue(complete.complete)
        assertEquals(partial.match, complete.match)
        assertEquals(15, complete.totalMatches)
        assertEquals(9, complete.activeIndex)
        val empty =
            parseThreadFindResult(
                json("""{"snapshotSequence":4,"totalMatches":0,"activeIndex":0,"match":null}""")
            )
        assertNull(empty.match)
        assertTrue(empty.complete)
    }

    @Test
    fun malformedSelectionsAndOverlappingOrOverflowingNavigationAreRejected() {
        for (body in
            listOf(
                """{"snapshotSequence":0,"totalMatches":0,"activeIndex":0,"match":{"entryId":"x","occurrence":0}}""",
                """{"snapshotSequence":0,"totalMatches":1,"activeIndex":1,"match":{"entryId":"x","occurrence":0}}""",
                """{"snapshotSequence":0,"totalMatches":1,"activeIndex":0,"match":{"entryId":"x","occurrence":-1}}""",
                """{"snapshotSequence":0,"totalMatches":3,"activeIndex":0,"match":{"entryId":"x","occurrence":0},"navigation":[{"entryId":"x","startIndex":0,"count":2},{"entryId":"y","startIndex":1,"count":2}]}""",
                """{"snapshotSequence":0,"totalMatches":3,"activeIndex":0,"match":{"entryId":"x","occurrence":0},"navigation":[{"entryId":"x","startIndex":2,"count":2147483647}]}""",
                """{"snapshotSequence":-1,"totalMatches":0,"activeIndex":0,"match":null}""",
                """{"snapshotSequence":0,"totalMatches":1,"activeIndex":0,"match":{"entryId":" ","occurrence":0}}""",
                """{"snapshotSequence":0,"totalMatches":1,"activeIndex":0,"match":{"entryId":"x","occurrence":0},"navigation":[{"entryId":"","startIndex":0,"count":1}]}""",
                """{"snapshotSequence":0,"totalMatches":1,"activeIndex":0,"match":{"entryId":"x","occurrence":0},"navigation":[7]}""",
            )) {
            val failure =
                assertThrows(IllegalArgumentException::class.java) {
                    parseThreadFindResult(json(body))
                }
            // A check without a message reads "Failed requirement.", which once reached the screen.
            assertNotEquals("Failed requirement.", failure.message)
            assertFalse(failure.message.isNullOrBlank())
        }
    }

    @Test
    fun longChatsWrapTheNearbyWindowAndThatIsAccepted() {
        // The environment's own windowing: past 17 matching messages it sends the 8 before the
        // selected one and the 8 after it, wrapping around the chat's ends.
        val counts = List(30) { if (it % 3 == 0) 2 else 1 }
        val starts = counts.runningFold(0, Int::plus)
        val total = counts.sum()
        for (selected in listOf(0, 3, 15, 29)) {
            val window = List(17) { (selected + it - 8 + counts.size) % counts.size }
            val navigation =
                window.joinToString(",") {
                    """{"entryId":"m$it","runId":null,"startIndex":${starts[it]},"count":${counts[it]}}"""
                }
            val result =
                parseThreadFindResult(
                    json(
                        """{"snapshotSequence":9,"totalMatches":$total,"activeIndex":${starts[selected]},"match":{"entryId":"m$selected","runId":null,"occurrence":0},"navigation":[$navigation]}"""
                    )
                )
            assertTrue(result.complete)
            assertEquals(total, result.totalMatches)
            // Kept in the order sent, the selected message in the middle of its neighbours.
            assertEquals(window.map { "m$it" }, result.navigation.map { it.entryId })
            assertEquals("m$selected", result.navigation[8].entryId)
        }
    }

    @Test
    fun anEmptyNearbyMessageIsAllowedAndLeftOut() {
        val result =
            parseThreadFindResult(
                json(
                    """{"snapshotSequence":2,"totalMatches":2,"activeIndex":1,"match":{"entryId":"b","runId":null,"occurrence":0},"navigation":[{"entryId":"a","runId":null,"startIndex":0,"count":1},{"entryId":"gone","runId":null,"startIndex":1,"count":0},{"entryId":"b","runId":"run","startIndex":1,"count":1}]}"""
                )
            )
        assertEquals(listOf("a", "b"), result.navigation.map { it.entryId })
        assertEquals("run", result.navigation.last().runId)
    }

    @Test
    fun failuresBecomeFixedWordsForTheScreen() {
        assertEquals(
            ThreadFindProblem.Unreadable,
            threadFindProblem(IllegalArgumentException("Failed requirement.")),
        )
        assertEquals(
            ThreadFindProblem.Unfinished,
            threadFindProblem(java.io.IOException("Environment subscription ended")),
        )
        assertEquals(
            ThreadFindProblem.Unfinished,
            threadFindProblem(IllegalStateException("Wait for the environment to reconnect.")),
        )
        assertEquals(
            ThreadFindProblem.NotAllowed,
            threadFindProblem(EnvironmentHttpException(403, "Forbidden")),
        )
        assertEquals(
            ThreadFindProblem.NotAllowed,
            threadFindProblem(ConnectionAccessDeniedException("Access was revoked.")),
        )
        assertEquals(
            ThreadFindProblem.NotAllowed,
            threadFindProblem(
                IllegalStateException("This connection requires orchestration:read permission."),
                canRead = false,
            ),
        )
        assertEquals(
            ThreadFindProblem.Unfinished,
            threadFindProblem(EnvironmentHttpException(500, "Internal error")),
        )
    }

    @Test
    fun requestUsesStableEntryAndOccurrenceWithoutConfusingRunOrSourceItemIds() {
        val request =
            threadFindPayload(
                "thread",
                "  needle  ",
                start = ThreadFindMatch("message", "run", 3),
                offset = -1,
            )
        assertEquals("needle", request.string("query"))
        assertEquals("message", request.obj("start").string("entryId"))
        assertEquals(3L, request.obj("start").long("occurrence"))
        assertEquals(-1L, request.long("offset"))
        assertFalse(request.containsKey("runId"))
        assertThrows(IllegalArgumentException::class.java) { threadFindPayload("thread", " ") }
        assertThrows(IllegalArgumentException::class.java) {
            threadFindPayload("thread", "x".repeat(201))
        }
    }

    @Test
    fun occurrenceOffsetsMatchServerCaseFoldingWithoutChangingUtf16Positions() {
        assertEquals(listOf(0, 6), threadSearchOffsets("can’t CAN'T", "CAN'T".take(3)))
        assertEquals(listOf(0, 6), threadSearchOffsets("can’t CAN'T", "can't"))
        assertEquals(listOf(0, 2), threadSearchOffsets("ς Σ", "σ"))
        assertEquals(listOf(2, 5), threadSearchOffsets("😀Aa aa", "aa"))
        assertEquals(emptyList<Int>(), threadSearchOffsets("İ", "i"))
        assertEquals(listOf(0, 2), threadSearchOffsets("aaaaa", "aa"))
    }

    @Test
    fun snippetsOpenJustBeforeTheMatchOnAWord() {
        assertEquals("Fix the shader glow", threadSearchSnippet("Fix the\n\nshader   glow", "shader"))
        val long =
            "This change rewrites the layout code and the colour tokens, then it updates " +
                "the ambient shader so the halo matches. A second shader follows."
        val first = threadSearchSnippet(long, "SHADER")
        assertTrue(first.startsWith("…"))
        assertTrue(first.contains("shader so the halo"))
        // It opens on a whole word, not part of one.
        assertTrue(long.contains(" " + first.removePrefix("…").substringBefore(' ') + " "))
        val second = threadSearchSnippet(long, "shader", occurrence = 1)
        assertTrue(second.startsWith("…"))
        assertTrue(second.indexOf("shader follows") < 60)
        // A match the text doesn't hold, such as one on an earlier page, leaves its start.
        assertEquals(long, threadSearchSnippet(long, "absent"))
        assertEquals(first, threadSearchSnippet(long, "shader", occurrence = 9))
    }

    private fun json(source: String) = Json.parseToJsonElement(source).jsonObject
}
