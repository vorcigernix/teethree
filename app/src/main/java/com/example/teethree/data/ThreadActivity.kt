package com.example.teethree.data

import java.time.Instant

internal fun T3Thread.isWorking() =
    activeRunId != null || status in setOf("queued", "preparing", "starting", "running", "waiting")

internal val T3Thread.failed get() = status in setOf("failed", "error")

internal fun T3Thread.activityLabel(): String = when {
    needsAttention && pendingRequestKind == "user_input" -> "Answer a question"
    needsAttention && pendingRequestKind == "command" -> "Review command"
    needsAttention && pendingRequestKind in setOf("file_change", "file_write") -> "Review file changes"
    needsAttention && hasPendingRuntimeRequest -> "Review request"
    needsAttention && interactionMode == "plan" -> "Review plan"
    needsAttention -> "Needs your input"
    latestRunStopRequested && isWorking() -> "Stopping"
    failed -> "Run failed"
    status == "completed" -> "Done"
    status == "idle" && activeRunId != null -> "Running"
    else -> status.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

internal fun T3Thread.completedSinceVisit(): Boolean {
    val completed = parsedInstant(latestRunCompletedAt) ?: return false
    val visited = parsedInstant(lastVisitedAt) ?: return false
    return !isWorking() && completed > visited
}

internal fun List<WorkspaceEnvironmentShell>.attentionQueue(
    now: Instant = Instant.now(),
): List<WorkspaceThreadRef> = flatMap { source ->
    val hidden = hiddenThreadIds(source.threads, source.serverConfig)
    source.threads.filter {
        it.needsAttention && !it.archived && threadIsListed(it) &&
            it.id !in hidden && !threadSnoozed(it, now)
    }.sortedBy { it.updatedAt }.map {
        WorkspaceThreadRef(source.connectionId, source.environmentId, it.id)
    }
}
