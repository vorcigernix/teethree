package com.example.teethree.data

import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class ThreadFindMatch(val entryId: String, val runId: String?, val occurrence: Int)

data class ThreadFindGroup(
    val entryId: String,
    val runId: String?,
    val startIndex: Int,
    val count: Int,
)

data class ThreadFindResult(
    val complete: Boolean,
    val snapshotSequence: Long,
    val totalMatches: Int,
    val activeIndex: Int,
    val match: ThreadFindMatch?,
    val navigation: List<ThreadFindGroup>,
)

@Serializable
data class ThreadSearchJump(
    val connectionId: String,
    val threadId: String,
    val entryId: String,
    val occurrence: Int,
    val query: String,
    val id: String = UUID.randomUUID().toString(),
)

internal fun threadFindPayload(
    threadId: String,
    query: String,
    index: Int? = null,
    start: ThreadFindMatch? = null,
    offset: Int = 0,
): JsonObject {
    val trimmed = query.trim()
    require(threadId.isNotBlank() && trimmed.isNotEmpty() && trimmed.length <= 200) {
        "Enter between 1 and 200 characters to search."
    }
    require(index == null || index >= 0)
    require(start == null || (start.entryId.isNotBlank() && start.occurrence >= 0))
    return buildJsonObject {
        put("threadId", threadId)
        put("query", trimmed)
        index?.let { put("index", it) }
        start?.let { match ->
            put(
                "start",
                buildJsonObject {
                    put("entryId", match.entryId)
                    put("occurrence", match.occurrence)
                },
            )
        }
        if (offset != 0) put("offset", offset)
    }
}

/**
 * Reads one frame of `orchestration.searchThreadStream`. While the environment is still counting
 * it sends the first match it reached, with `complete: false`, a stand-in count of one and no
 * nearby messages; the counted result follows without `complete`.
 *
 * Every check names what it found wrong: a bare require once put "Failed requirement." on screen.
 */
internal fun parseThreadFindResult(value: JsonObject): ThreadFindResult {
    fun nonnegative(row: JsonObject, key: String): Int {
        val number = row.long(key, -1)
        require(number in 0..Int.MAX_VALUE.toLong()) { "The search result has no usable $key." }
        return number.toInt()
    }
    fun id(row: JsonObject, key: String): String =
        row.string(key).also { require(it.isNotBlank()) { "The search result has no $key." } }
    val count = nonnegative(value, "totalMatches")
    val active = nonnegative(value, "activeIndex")
    val sequence =
        value.long("snapshotSequence", -1).also {
            require(it >= 0) { "The search result has no usable snapshotSequence." }
        }
    val match =
        (value["match"] as? JsonObject)?.let { raw ->
            ThreadFindMatch(
                id(raw, "entryId"),
                raw.nullableString("runId"),
                nonnegative(raw, "occurrence"),
            )
        }
    require(
        (count == 0 && active == 0 && match == null) ||
            (count > 0 && active < count && match != null)
    ) {
        "The search selection is inconsistent."
    }
    val groups =
        value.array("navigation").mapNotNull { raw ->
            val row = raw as? JsonObject
            requireNotNull(row) { "The search result has a nearby message that is not an object." }
            val group =
                ThreadFindGroup(
                    id(row, "entryId"),
                    row.nullableString("runId"),
                    nonnegative(row, "startIndex"),
                    nonnegative(row, "count"),
                )
            require(group.startIndex.toLong() + group.count <= count) {
                "A nearby message reaches past the last match."
            }
            // The contract allows an empty one; it holds nothing to show or open.
            group.takeIf { it.count > 0 }
        }
    require(groups.size <= 17) { "The search result lists more nearby messages than it may." }
    // In a long chat the nearby messages are a window around the selected one that wraps from the
    // chat's end to its start, so their order is cyclic. They still never share a match.
    groups.sortedBy { it.startIndex }.zipWithNext().forEach { (before, after) ->
        require(before.startIndex.toLong() + before.count <= after.startIndex) {
            "Two nearby messages claim the same match."
        }
    }
    return ThreadFindResult(value.bool("complete", true), sequence, count, active, match, groups)
}

/** Why a search stopped, in words for the screen; an exception's own message never gets there. */
internal enum class ThreadFindProblem(val detail: String) {
    NotAllowed("This connection isn't allowed to read this chat's history."),
    Unreadable("The environment sent an answer this app couldn't read."),
    Unfinished("The environment couldn't finish the search."),
}

/** [canRead]: the connection still holds the read permission searching needs. */
internal fun threadFindProblem(failure: Throwable, canRead: Boolean = true): ThreadFindProblem =
    when {
        !canRead || failure is ConnectionAccessDeniedException -> ThreadFindProblem.NotAllowed
        failure is EnvironmentHttpException && failure.status in setOf(401, 403) ->
            ThreadFindProblem.NotAllowed
        // The parser's checks, and kotlinx serialization's errors, which extend it.
        failure is IllegalArgumentException -> ThreadFindProblem.Unreadable
        else -> ThreadFindProblem.Unfinished
    }

internal fun threadSearchOffsets(text: String, query: String): List<Int> {
    if (query.isEmpty()) return emptyList()
    fun fold(source: String): String {
        val output = StringBuilder()
        var cursor = 0
        while (cursor < source.length) {
            val code = source.codePointAt(cursor)
            val character = String(Character.toChars(code))
            val lowered =
                character
                    .lowercase(Locale.ROOT)
                    .replace('ς', 'σ')
                    .replace('‘', '\'')
                    .replace('’', '\'')
            output.append(if (lowered.length == character.length) lowered else character)
            cursor += character.length
        }
        return output.toString()
    }
    val source = fold(text)
    val needle = fold(query)
    val offsets = mutableListOf<Int>()
    var cursor = 0
    while (cursor <= source.length - needle.length) {
        val found = source.indexOf(needle, cursor)
        if (found < 0) break
        offsets.add(found)
        cursor = found + needle.length
    }
    return offsets
}

private val SnippetWhitespace = Regex("\\s+")

/**
 * The part of a message from just before one of its matches, on one line. A match deep in a long
 * message would otherwise fall past the few lines a result shows. Without that match in [text]
 * (an earlier page, or text the environment renders differently) it is the message's start.
 */
internal fun threadSearchSnippet(
    text: String,
    query: String,
    occurrence: Int = 0,
    lead: Int = 48,
): String {
    val flat = text.replace(SnippetWhitespace, " ").trim()
    val offsets = threadSearchOffsets(flat, query.replace(SnippetWhitespace, " ").trim())
    val at = offsets.getOrNull(occurrence) ?: offsets.firstOrNull() ?: return flat
    if (at <= lead) return flat
    // Open on a word rather than inside one, and never between the halves of a surrogate pair.
    var start = at - lead
    val space = flat.indexOf(' ', start)
    if (space in start until at) start = space + 1
    else if (Character.isLowSurrogate(flat[start])) start--
    return "…" + flat.substring(start)
}

class ThreadSearchTools(private val repository: T3Repository) {
    fun find(
        threadId: String,
        query: String,
        index: Int? = null,
        start: ThreadFindMatch? = null,
        offset: Int = 0,
    ): Flow<ThreadFindResult> = callbackFlow {
        val environment =
            repository.connectionId
                ?: throw IllegalStateException("Connect to an environment to search its history.")
        val payload = threadFindPayload(threadId, query, index, start, offset)
        val stream =
            repository.streamTool(
                "orchestration.searchThreadStream",
                payload,
                onError = { close(it) },
            ) { value ->
                if (
                    repository.connectionId != environment ||
                        repository.state.value.selectedThreadId != threadId
                )
                    close(CancellationException("The conversation changed."))
                else
                    try {
                        val result = parseThreadFindResult(value)
                        trySend(result)
                        if (result.complete) close()
                    } catch (failure: Exception) {
                        close(failure)
                    }
            }
        if (repository.connectionId != environment) {
            stream.close()
            throw CancellationException("The environment changed.")
        }
        awaitClose { stream.close() }
    }
        .distinctUntilChanged()
}
