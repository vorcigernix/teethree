package com.example.teethree.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadGroupsTest {
    private fun json(value: String): JsonObject = Json.parseToJsonElement(value).jsonObject

    private val icon = json("""{"kind":"monogram","text":"RL","color":"teal"}""")
    private val release = ThreadGroup("release", "Release")

    private fun thread(id: String, group: ThreadGroup? = null) =
        T3Thread(
            id,
            "project",
            "Chat $id",
            "idle",
            ModelSelection("provider", "model"),
            null,
            false,
            "",
            "2026-11-05T08:00:00Z",
            group = group,
        )

    @Test
    fun aThreadReadsItsGroupAsTheDesktopWroteIt() {
        val parsed =
            parseThread(
                json(
                    """{"id":"t","projectId":"p","title":"Fix","status":"idle","modelSelection":{"instanceId":"codex","model":"gpt"},"group":{"id":"g-1","name":"Release","icon":{"kind":"monogram","text":"RL","color":"teal"}}}"""
                ),
                archived = false,
            )
        assertEquals(ThreadGroup("g-1", "Release", icon), parsed.group)

        assertNull(parseThreadGroup(json("""{"id":"has space","name":"Release"}""")))
        assertNull(parseThreadGroup(json("""{"id":"${"a".repeat(65)}","name":"Release"}""")))
        assertNull(parseThreadGroup(json("""{"id":"g","name":" "}""")))
        assertNull(parseThreadGroup(null))
    }

    @Test
    fun aMoveNamesTheGroupExactlyAndNullLeavesIt() {
        assertEquals(JsonNull, (null as ThreadGroup?).wire())
        assertEquals(json("""{"id":"release","name":"Release"}"""), release.wire())
        // The desktop compares icons too: one dropped would make the move look stale.
        assertEquals(
            json("""{"id":"g","name":"Release","icon":{"kind":"monogram","text":"RL","color":"teal"}}"""),
            ThreadGroup("g", "Release", icon).wire(),
        )
    }

    @Test
    fun groupsListOnlyWhileTheMachineHasThemOn() {
        assertTrue(threadGroupsOn(json("""{"settings":{"threadGroupsEnabled":true}}""")))
        assertFalse(threadGroupsOn(json("""{"settings":{"threadGroupsEnabled":false}}""")))
        assertFalse(threadGroupsOn(json("""{"settings":{}}""")))
        assertFalse(threadGroupsOn(null))
    }

    @Test
    fun aTypedNameIsTidiedToWhatTheDesktopTakes() {
        assertEquals("Release work", threadGroupName("  Release\twork \n"))
        assertNull(threadGroupName(" \u0007 "))
        assertEquals(80, threadGroupName("x".repeat(100))!!.length)
        // Cutting at 80 mustn't leave half of an emoji behind.
        assertEquals("x".repeat(79), threadGroupName("x".repeat(79) + "😀"))
    }

    @Test
    fun theGroupsOnOfferSkipArchivedAndFullySettledOnes() {
        val iconic = ThreadGroup("design", "design", icon)
        val threads =
            listOf(
                thread("a", ThreadGroup("design", "design")),
                thread("b", iconic),
                thread("c", release),
                thread("d", ThreadGroup("old", "Old")).copy(archived = true),
                thread("e", ThreadGroup("done", "Done")).copy(settled = true),
                thread("f"),
            )

        // Sorted by name whatever the case; the member that carries the icon speaks for the group.
        assertEquals(listOf(iconic, release), listedThreadGroups(threads))
    }

    @Test
    fun aTypedNameJoinsTheListedGroupOfThatName() {
        assertEquals(release, threadGroupNamed("release", listOf(release)) { "new" })
        assertEquals(ThreadGroup("new", "Launch"), threadGroupNamed("Launch", listOf(release)) { "new" })
    }

    @Test
    fun aGroupsChatsGatherWhereItsFirstChatLists() {
        val rows = listOf(thread("1", release), thread("2"), thread("3", release), thread("4"))

        val layout = groupedRows(rows, { it.group }, collapsed = { false })

        assertEquals(
            listOf(
                GroupedRow.Heading(release, 2, false),
                GroupedRow.Item(rows[0], release, last = false),
                GroupedRow.Item(rows[2], release, last = true),
                GroupedRow.Item(rows[1], null),
                GroupedRow.Item(rows[3], null),
            ),
            layout,
        )
    }

    @Test
    fun aFoldedGroupKeepsOnlyTheChatThatIsOpen() {
        val rows = listOf(thread("1", release), thread("2", release), thread("3"))

        val folded = groupedRows(rows, { it.group }, collapsed = { true }, keep = { it.id == "2" })

        assertEquals(
            listOf(
                GroupedRow.Heading(release, 2, true),
                GroupedRow.Item(rows[1], release, last = true),
                GroupedRow.Item(rows[2], null),
            ),
            folded,
        )
    }

    @Test
    fun withoutGroupsTheListStaysAsItIs() {
        val rows = listOf(thread("1"), thread("2"))
        assertEquals(rows.map { GroupedRow.Item(it, null) }, groupedRows(rows, { it.group }, collapsed = { true }))
        // A machine with groups off lists its chats as if in none.
        val grouped = listOf(thread("1", release))
        assertEquals(listOf(GroupedRow.Item(grouped[0], null)), groupedRows(grouped, { null }, collapsed = { false }))
    }

    @Test
    fun aFailureSaysHowManyChatsKeptTheirGroup() {
        assertEquals("Couldn't change the chat's group.", groupFailure(1, 1))
        assertEquals("Couldn't change the group of 2 of 4 chats.", groupFailure(2, 4))
    }
}
