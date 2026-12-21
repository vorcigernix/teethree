package com.example.teethree.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.example.teethree.data.HandoffOption
import com.example.teethree.data.ThreadHandoff
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Where a thread is going, above its composer: waiting for its turn to end (it can still stay),
 * on its way, moved (it carries on there and only reads here), or a move that failed. A moved
 * thread in the chat shows [MovedThreadDock] in the composer's place instead.
 */
@Composable
internal fun HandoffBanner(
    threadId: String,
    handoff: ThreadHandoff,
    modifier: Modifier = Modifier,
    /** Opens the thread where it carries on; null when this phone can't reach that machine. */
    onOpenThere: (() -> Unit)? = null,
) {
    val actions = LocalAgentCardActions.current
    val scope = rememberCoroutineScope()
    var busy by remember(handoff.handoffId) { mutableStateOf(false) }
    var error by remember(handoff.handoffId) { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme
    val dark = darkFramework()
    val failed = handoff.state == "failed"
    val cancel: (() -> Unit)? =
        if (actions != null && handoff.handoffId.isNotBlank()) ({
            busy = true
            error = null
            scope.launch {
                try {
                    actions.cancelHandoff(threadId, handoff.handoffId)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = failure.message ?: "That didn't go through. Try again."
                } finally {
                    busy = false
                }
            }
        })
        else null
    val icon =
        when (handoff.state) {
            "pending" -> Icons.Outlined.Schedule
            "departing" -> Icons.Outlined.Sync
            "departed" -> Icons.Outlined.SwapHoriz
            else -> Icons.Outlined.ErrorOutline
        }
    val tint =
        when (handoff.state) {
            "departed" -> T3Colors.success
            "pending", "departing" -> accentInk()
            else -> dangerInk()
        }
    val text =
        when (handoff.state) {
            "pending" -> "Moving to ${handoff.label} when turn ends"
            "departing" -> "Moving to ${handoff.label}…"
            "departed" -> "Moved to ${handoff.label} · read-only here"
            else -> "Couldn’t move to ${handoff.label}"
        }
    val action: Pair<String, () -> Unit>? =
        when (handoff.state) {
            "pending" -> cancel?.let { "Keep here" to it }
            "departed" -> onOpenThere?.let { "Open" to it }
            "failed" -> cancel?.let { "Dismiss" to it }
            else -> null
        }
    val fill =
        if (failed) (if (dark) Color(0xFF24131B) else Color(0xFFFCEAF0)) else colors.surfaceContainer
    val edge =
        when {
            failed -> dangerInk().copy(alpha = .27f)
            handoff.state == "departing" -> accentInk().copy(alpha = .27f)
            else -> kitLine()
        }
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 8.dp)
            .testTag("handoff-banner")
            .clip(shape)
            .background(fill)
            .border(1.dp, edge, shape)
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val turn =
                if (handoff.state == "departing")
                    rememberInfiniteTransition(label = "handoff-sync")
                        .animateFloat(
                            0f,
                            -360f,
                            infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
                            label = "handoff-sync-turn",
                        )
                        .value
                else 0f
            Icon(icon, null, Modifier.size(18.dp).rotate(turn), tint = tint)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text, style = kitText(13f, FontWeight.Medium), color = colors.onSurface)
                // Why it failed, as the machine put it.
                if (failed)
                    handoff.lastError?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = kitText(12f).copy(lineHeight = 1.35.em), color = colors.onSurfaceVariant)
                    }
            }
            action?.let { (label, onClick) -> BannerAction(label, enabled = !busy, onClick = onClick) }
        }
        error?.let {
            Text(
                it,
                Modifier.padding(start = 28.dp, top = 4.dp),
                style = kitText(12f),
                color = colors.error,
            )
        }
    }
}

@Composable
private fun BannerAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        Modifier.clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = .08f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        style = kitText(12f, FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
    )
}

/**
 * The composer's place in a thread that moved to another machine: it carries on there and only
 * reads here. Fork here starts a copy on this machine; Open follows it there. Either is left out
 * when it can't be done from this phone.
 */
@Composable
internal fun MovedThreadDock(
    handoff: ThreadHandoff,
    modifier: Modifier = Modifier,
    onFork: (suspend () -> Unit)? = null,
    onOpenThere: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var forking by remember(handoff.handoffId) { mutableStateOf(false) }
    var error by remember(handoff.handoffId) { mutableStateOf<String?>(null) }
    val accent = accentInk()
    val shape = RoundedCornerShape(30.dp)
    Column(
        modifier.fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .testTag("moved-dock")
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(1.dp, accent.copy(alpha = .21f), shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KitIconBadge(Icons.Outlined.SwapHoriz, accent, size = 40.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Moved to ${handoff.label}", style = kitText(15.5f, FontWeight.SemiBold), color = colors.onSurface)
                Text(
                    "The thread carries on there and is read-only here.",
                    style = kitText(12.5f).copy(lineHeight = 1.35.em),
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (onFork != null || onOpenThere != null)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onFork != null)
                    KitButton(
                        if (forking) "Forking…" else "Fork here",
                        onClick = {
                            forking = true
                            error = null
                            scope.launch {
                                try {
                                    onFork()
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: Exception) {
                                    error = failure.message ?: "Couldn't fork it. Try again."
                                } finally {
                                    forking = false
                                }
                            }
                        },
                        modifier = if (onOpenThere == null) Modifier.weight(1f) else Modifier,
                        textSize = 14f,
                        enabled = !forking,
                    )
                if (onOpenThere != null)
                    KitButton(
                        "Open on ${handoff.label}",
                        onClick = onOpenThere,
                        modifier = Modifier.weight(1f),
                        style = KitButtonStyle.Primary,
                        trailingIcon = Icons.AutoMirrored.Filled.ArrowForward,
                    )
            }
        error?.let { Text(it, style = kitText(12f), color = colors.error) }
    }
}

/**
 * Moving a thread to another linked machine, when you choose to: pick the machine, and a project
 * there when it needs one. It leaves once its current turn ends; until then it can stay.
 */
@Composable
internal fun MoveThreadSheet(
    loadOptions: suspend () -> List<HandoffOption>,
    onMove: suspend (HandoffOption, projectId: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var options by remember { mutableStateOf<List<HandoffOption>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<String?>(null) }
    var project by remember { mutableStateOf<String?>(null) }
    var moving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            val loaded = loadOptions()
            options = loaded
            picked = loaded.firstOrNull { it.available }?.environmentId
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            loadError = failure.message ?: "Couldn't find the machines it could move to."
        }
    }
    val loaded = options
    val chosen = loaded?.firstOrNull { it.environmentId == picked }
    val needsProject = chosen != null && chosen.projectSelectionRequired
    KitSheet(onDismiss) {
        KitSheetTitle(
            "Move to another machine",
            subtitle = "It moves with its history once this turn ends, and only reads here afterwards.",
        )
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                loadError != null -> Text(loadError.orEmpty(), style = kitText(13f), color = colors.error)
                loaded == null -> BusyLine("Finding machines…", style = kitText(13f))
                loaded.isEmpty() ->
                    Text(
                        "This machine isn't linked to any other yet. Link one in T3 Code first.",
                        style = kitText(13f),
                        color = colors.onSurfaceVariant,
                    )
                else ->
                    KitCard(shape = RoundedCornerShape(20.dp)) {
                        loaded.forEachIndexed { index, option ->
                            KitRow(
                                option.label,
                                icon = Icons.Outlined.Computer,
                                subtitle = option.reason,
                                divider = index < loaded.lastIndex,
                                enabled = option.available && !moving,
                                chevron = false,
                                onClick = {
                                    picked = option.environmentId
                                    project = null
                                },
                                trailing =
                                    if (option.environmentId == picked) ({
                                        Icon(Icons.Filled.CheckCircle, "Chosen", Modifier.size(20.dp), tint = accentInk())
                                    })
                                    else null,
                            )
                        }
                    }
            }
            if (needsProject && chosen != null) {
                KitSectionLabel("Project there")
                if (chosen.projects.isEmpty())
                    Text("No projects there yet. Add one in T3 Code first.", style = kitText(13f), color = colors.onSurfaceVariant)
                else
                    KitCard(shape = RoundedCornerShape(20.dp)) {
                        chosen.projects.forEachIndexed { index, choice ->
                            KitRow(
                                choice.title.ifBlank { choice.workspaceRoot },
                                icon = Icons.Outlined.Folder,
                                subtitle = choice.workspaceRoot.takeIf { choice.title.isNotBlank() },
                                divider = index < chosen.projects.lastIndex,
                                enabled = !moving,
                                chevron = false,
                                onClick = { project = choice.id },
                                trailing =
                                    if (choice.id == project) ({
                                        Icon(Icons.Filled.CheckCircle, "Chosen", Modifier.size(20.dp), tint = accentInk())
                                    })
                                    else null,
                            )
                        }
                    }
            }
            error?.let { Text(it, style = kitText(12.5f), color = colors.error) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KitButton("Cancel", onDismiss, Modifier.widthIn(min = 86.dp), height = 48.dp)
            KitButton(
                if (moving) "Moving…" else chosen?.let { "Move to ${it.label}" } ?: "Move",
                onClick = {
                    val target = chosen ?: return@KitButton
                    moving = true
                    error = null
                    scope.launch {
                        try {
                            onMove(target, project ?: target.projectId)
                            onDismiss()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            error = failure.message ?: "Couldn't move it. Try again."
                        } finally {
                            moving = false
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                style = KitButtonStyle.Primary,
                height = 48.dp,
                enabled = !moving && chosen != null && chosen.available && (!needsProject || project != null),
            )
        }
    }
}
