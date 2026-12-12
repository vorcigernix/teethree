package com.example.teethree

import com.example.teethree.data.ChatAttachment
import com.example.teethree.data.ComposerDraft
import com.example.teethree.data.ConnectionStatus
import com.example.teethree.data.RuntimeRequest
import com.example.teethree.data.T3Repository
import com.example.teethree.data.newId
import com.example.teethree.data.prepareDraftDispatch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

@Serializable
data class PendingReply(
    val connectionId: String,
    val threadId: String,
    val request: RuntimeRequest,
    val decision: String? = null,
    val answers: Map<String, List<String>>? = null,
    val commandId: String = newId(),
)

@Serializable
internal data class DeliverySnapshot(
    val drafts: Map<String, ComposerDraft> = emptyMap(),
    val outbox: Map<String, List<ComposerDraft>> = emptyMap(),
    val replies: List<PendingReply> = emptyList(),
    val bookmarks: Set<String> = emptySet(),
)

internal fun AppState.delivery() = DeliverySnapshot(drafts, outbox, pendingReplies, bookmarks)

internal fun AppState.withoutDeliveryFor(ids: Set<String>): AppState {
    fun keep(key: String) = ids.none { key.startsWith("$it:") }
    return copy(
        drafts = drafts.filterKeys(::keep),
        bookmarks = bookmarks.filterTo(mutableSetOf(), ::keep),
        outbox = outbox.filterKeys(::keep),
        pendingReplies = pendingReplies.filterNot { it.connectionId in ids },
        failedQueues = failedQueues.filterTo(mutableSetOf(), ::keep),
    )
}

internal fun AppState.changeQueue(key: String, queue: List<ComposerDraft>) =
    copy(outbox = if (queue.isEmpty()) outbox - key else outbox + (key to queue))

internal fun AppState.takeQueued(key: String, index: Int, edit: Boolean): AppState {
    val queue = outbox[key] ?: return this
    val message = queue.getOrNull(index) ?: return this
    if (key == sendingQueue && index == 0) return this
    val current = drafts[key]
    if (edit && current != null && current != ComposerDraft())
        return copy(error = "Send or clear the current draft before editing a queued message.")
    val rest = queue.filterIndexed { i, _ -> i != index }
    return changeQueue(key, rest).copy(
        drafts = if (edit) drafts + (key to message) else drafts,
        failedQueues = if (index == 0) failedQueues - key else failedQueues,
    )
}

/** Serialize reconnects and manual retries. Save dispatch IDs before any network side effect. */
internal class DeliveryManager(
    private val state: MutableStateFlow<AppState>,
    private val repository: T3Repository,
    private val persist: suspend () -> Unit,
) {
    private val lock = Mutex()

    suspend fun flush() = lock.withLock {
        val owner = repository.connectionId ?: return@withLock
        val generation = repository.connectionGeneration
        fun live() = repository.connectionId == owner &&
            repository.connectionGeneration == generation &&
            state.value.activeConnectionId == owner &&
            repository.state.value.connectionStatus == ConnectionStatus.Connected &&
            repository.state.value.shellReady
        if (!live()) return@withLock
        for (reply in state.value.pendingReplies.filter { it.connectionId == owner }) {
            if (!live()) return@withLock
            if (reply !in state.value.pendingReplies) continue
            state.update { it.copy(sendingReply = reply.commandId) }
            try {
                persist()
                if (!live() || reply !in state.value.pendingReplies) return@withLock
                val delivered = repository.deliverReply(reply)
                state.update {
                    it.copy(
                        pendingReplies = it.pendingReplies - reply,
                        error = if (delivered) it.error else "A queued reply expired or changed. Review the conversation.",
                    )
                }
                persist()
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                state.update { it.copy(error = "Could not deliver a reply. Retry from the conversation.") }
            } finally {
                state.update { it.copy(sendingReply = null) }
            }
        }
        var sent = 0
        for (key in state.value.outbox.keys.filter { it.startsWith("$owner:") }) {
            val threadId = key.removePrefix("$owner:")
            while (live()) {
                val queue = state.value.outbox[key].orEmpty()
                val next = queue.firstOrNull() ?: break
                state.update { it.copy(sendingQueue = key, failedQueues = it.failedQueues - key) }
                try {
                    val prepared = prepareDraftDispatch(
                        next, owner, threadId,
                        repository.state.value.threads.find { it.id == threadId }?.activeRunId,
                        state.value.preferences.followUpBehavior,
                    )
                    val pending = checkNotNull(prepared.pendingDispatch)
                    state.update { it.changeQueue(key, listOf(prepared) + queue.drop(1)) }
                    persist()
                    if (!live()) return@withLock
                    repository.sendMessage(
                        threadId, prepared.text, prepared.attachments.map(ChatAttachment::wire),
                        state.value.preferences.followUpBehavior,
                        context = pending.context, pendingDispatch = pending,
                    )
                    state.update {
                        if (it.outbox[key]?.firstOrNull() == prepared)
                            it.changeQueue(key, it.outbox.getValue(key).drop(1))
                        else it
                    }
                    sent++
                    persist()
                } catch (error: Exception) {
                    currentCoroutineContext().ensureActive()
                    state.update {
                        it.copy(failedQueues = it.failedQueues + key,
                            error = error.message ?: "A queued message could not be sent.")
                    }
                    break
                } finally {
                    state.update { it.copy(sendingQueue = null) }
                }
            }
        }
        if (sent > 0) state.update { it.copy(outboxSent = sent) }
    }
}
