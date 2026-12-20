package com.example.teethree.data

import java.time.Instant
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The agent's guess at what you'll ask next, made as [runId] completed. The host never keeps it. */
data class PromptSuggestion(val threadId: String, val runId: String, val text: String)

/**
 * Whether the machine predicts next prompts. Hosts from before the feature leave the setting out
 * and lack its stream, so only `true` turns it on.
 */
internal fun promptSuggestionsOn(config: JsonObject?): Boolean =
    config?.obj("settings")?.bool("promptSuggestionsEnabled") == true

/** One value of the suggestion stream: a suggestion, or null when there is none. */
internal fun parsePromptSuggestion(threadId: String, value: JsonElement): PromptSuggestion? {
    val suggestion = value as? JsonObject ?: return null
    val runId = suggestion.nullableString("runId") ?: return null
    val text = suggestion.string("text").trim().takeIf(String::isNotEmpty) ?: return null
    return PromptSuggestion(threadId, runId, text)
}

/**
 * The suggestion while its run is the thread's latest completed run, as the desktop decides. A
 * steer leaves a queued run that never started as the latest, and Edit from here leaves
 * rolled-back runs; both fall back to the last kept run that ran, but only once [runs], which
 * can lag the thread, include the run passed over.
 */
internal fun offeredPromptSuggestion(
    suggestion: PromptSuggestion?,
    thread: T3Thread?,
    runs: List<ConversationRun>,
): PromptSuggestion? {
    if (suggestion == null || thread == null || suggestion.threadId != thread.id) return null
    val latestId = thread.latestRunId ?: return null
    val latestStatus = if (thread.status == "idle") "completed" else thread.status
    fun ConversationRun.state() = id to status
    val announced =
        if (latestStatus != "cancelled" || thread.latestRunStartedAt != null) latestId to latestStatus
        else latestExecutedRun(runs)?.state()
    val run =
        if (announced?.second == "rolled_back")
            latestExecutedRun(runs.filter { it.status != "rolled_back" })?.state()
        else announced
    val passedOverUnseen =
        run?.first != latestId &&
            runs.none {
                it.id == latestId &&
                    (it.status == "rolled_back" || (it.status == "cancelled" && it.startedAt == null))
            }
    return suggestion.takeIf {
        !passedOverUnseen && run?.first == it.runId && run.second == "completed"
    }
}

/** The run that finished last among those that ran; one still going counts as last. */
private fun latestExecutedRun(runs: List<ConversationRun>): ConversationRun? =
    runs
        .filterNot { it.status == "queued" || (it.status == "cancelled" && it.startedAt == null) }
        .maxWithOrNull(compareBy<ConversationRun> { it.endedAt() }.thenBy { it.ordinal })

private fun ConversationRun.endedAt(): Long =
    completedAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
        ?: Long.MAX_VALUE
