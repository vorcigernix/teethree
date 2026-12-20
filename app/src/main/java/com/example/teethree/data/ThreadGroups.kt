package com.example.teethree.data

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * A group a thread is listed in. Threads that share its id list together, across projects and
 * machines. [icon] is kept as the desktop wrote it: a move names the group the thread was in,
 * and the desktop refuses one whose group differs from that, even only by its icon.
 */
@Serializable
data class ThreadGroup(val id: String, val name: String, val icon: JsonObject? = null)

private val GroupId = Regex("^[a-zA-Z0-9_-]{1,64}$")

internal fun parseThreadGroup(value: JsonObject?): ThreadGroup? {
    value ?: return null
    val id = value.string("id").takeIf(GroupId::matches) ?: return null
    val name = value.string("name").takeIf(String::isNotBlank) ?: return null
    return ThreadGroup(id, name, value["icon"] as? JsonObject)
}

/** As the desktop takes it in a command: null leaves a group. */
internal fun ThreadGroup?.wire(): JsonElement =
    if (this == null) JsonNull
    else
        buildJsonObject {
            put("id", id)
            put("name", name)
            icon?.let { put("icon", it) }
        }

/** A machine lists its threads in groups only while its Thread groups setting is on. */
internal fun threadGroupsOn(config: JsonObject?): Boolean =
    config?.obj("settings")?.bool("threadGroupsEnabled") == true

/** A typed group name the desktop accepts, or null when nothing is left of it. */
internal fun threadGroupName(raw: String): String? {
    var name = raw.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(80)
    if (name.lastOrNull()?.isHighSurrogate() == true) name = name.dropLast(1)
    return name.trim().ifEmpty { null }
}

/**
 * The groups a chat can join: one for each id among chats not archived, by name. A group whose
 * chats have all settled is left out; bring one of them back to add chats to it again.
 */
internal fun listedThreadGroups(threads: List<T3Thread>): List<ThreadGroup> =
    threads
        .filter { !it.archived && it.group != null }
        .groupBy { it.group!!.id }
        .values
        .filter { members -> members.any { !it.settled } }
        // A chat that joined from an older app may lack the icon.
        .map { members -> (members.firstOrNull { it.group?.icon != null } ?: members.first()).group!! }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, ThreadGroup::name))

/** The group a typed name stands for: a listed group of that name, else a new one. */
internal fun threadGroupNamed(
    name: String,
    listed: List<ThreadGroup>,
    newId: () -> String = { UUID.randomUUID().toString() },
): ThreadGroup = listed.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: ThreadGroup(newId(), name)

internal fun groupFailure(failed: Int, total: Int): String =
    if (total == 1) "Couldn't change the chat's group."
    else "Couldn't change the group of $failed of $total chats."

/** A row of a list section that lists groups: a group's heading, or a chat under one or alone. */
internal sealed interface GroupedRow<out T> {
    data class Heading(val group: ThreadGroup, val count: Int, val collapsed: Boolean) : GroupedRow<Nothing>

    /** [last] closes its group's block. */
    data class Item<T>(val row: T, val group: ThreadGroup?, val last: Boolean = false) : GroupedRow<T>
}

/**
 * Gathers each group's chats where its first chat lists, under a heading. A collapsed group
 * lists only the chats [keep] holds on to, such as the one open.
 */
internal fun <T> groupedRows(
    rows: List<T>,
    groupOf: (T) -> ThreadGroup?,
    collapsed: (ThreadGroup) -> Boolean,
    keep: (T) -> Boolean = { false },
): List<GroupedRow<T>> {
    val blocks = LinkedHashMap<String, MutableList<T>>()
    for (row in rows) groupOf(row)?.let { blocks.getOrPut(it.id, ::mutableListOf).add(row) }
    if (blocks.isEmpty()) return rows.map { GroupedRow.Item(it, null) }
    val result = mutableListOf<GroupedRow<T>>()
    for (row in rows) {
        val group = groupOf(row)
        if (group == null) {
            result += GroupedRow.Item(row, null)
            continue
        }
        val block = blocks.remove(group.id) ?: continue
        val shown = block.firstNotNullOfOrNull { member -> groupOf(member)?.takeIf { it.icon != null } } ?: group
        val folded = collapsed(shown)
        result += GroupedRow.Heading(shown, block.size, folded)
        val listed = if (folded) block.filter(keep) else block
        listed.forEachIndexed { index, member -> result += GroupedRow.Item(member, shown, index == listed.lastIndex) }
    }
    return result
}
