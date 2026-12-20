package com.example.teethree.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.teethree.data.AgentCard
import com.example.teethree.data.FeedbackCard
import com.example.teethree.data.HandoffCard
import com.example.teethree.data.HandoffOption
import com.example.teethree.data.LinkAccessLevels
import com.example.teethree.data.LinkAnswer
import com.example.teethree.data.LinkCard
import com.example.teethree.data.LinkedMachine
import com.example.teethree.data.SecretCard
import com.example.teethree.data.T3Repository
import com.example.teethree.data.ThreadHandoff
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** How the cards reach the environment. Provided once for the app; tests can pass their own. */
internal interface AgentCardActions {
    suspend fun answerSecret(card: SecretCard, values: Map<String, String>?)

    suspend fun answerFeedback(card: FeedbackCard, send: Boolean, includeConversation: Boolean)

    suspend fun handoffOptions(card: HandoffCard): List<HandoffOption>

    suspend fun startHandoff(card: HandoffCard, option: HandoffOption, projectId: String?)

    suspend fun declineHandoff(card: HandoffCard)

    suspend fun cancelHandoff(threadId: String, handoffId: String)

    suspend fun linkedMachines(): List<LinkedMachine>

    suspend fun answerLink(card: LinkCard, answer: LinkAnswer?)
}

internal class RepositoryAgentCardActions(private val repository: T3Repository) : AgentCardActions {
    override suspend fun answerSecret(card: SecretCard, values: Map<String, String>?) =
        repository.answerSecret(card, values)

    override suspend fun answerFeedback(card: FeedbackCard, send: Boolean, includeConversation: Boolean) =
        repository.answerFeedback(card, send, includeConversation)

    override suspend fun handoffOptions(card: HandoffCard) = repository.handoffOptions(card.threadId)

    override suspend fun startHandoff(card: HandoffCard, option: HandoffOption, projectId: String?) =
        repository.startHandoff(card, option.environmentId, projectId)

    override suspend fun declineHandoff(card: HandoffCard) = repository.declineHandoff(card)

    override suspend fun cancelHandoff(threadId: String, handoffId: String) =
        repository.cancelHandoff(threadId, handoffId)

    override suspend fun linkedMachines() = repository.linkedMachines()

    override suspend fun answerLink(card: LinkCard, answer: LinkAnswer?) =
        repository.answerLink(card, answer)
}

internal val LocalAgentCardActions = staticCompositionLocalOf<AgentCardActions?> { null }

/**
 * A request an agent answers through a call of its own, on the same rose resin as approvals:
 * a secret to store, a report to send, a move to another machine, or a link to one. It leaves
 * once the environment records the answer.
 */
@Composable
internal fun AgentRequestCard(card: AgentCard, enabled: Boolean, onAnswerFocus: (Boolean) -> Unit) {
    val actions = LocalAgentCardActions.current
    val scope = rememberCoroutineScope()
    var busy by remember(card.itemId) { mutableStateOf<String?>(null) }
    var error by remember(card.itemId) { mutableStateOf<String?>(null) }
    // Runs one answer at a time; the card leaves on success, so only a failure needs showing.
    val answer: (String, suspend (AgentCardActions) -> Unit) -> Unit = { key, call ->
        if (busy == null && actions != null) {
            busy = key
            error = null
            scope.launch {
                try {
                    call(actions)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = failure.message ?: "That didn't go through. Try again."
                } finally {
                    busy = null
                }
            }
        }
    }
    val ready = enabled && actions != null && busy == null
    RequestResin(Modifier.testTag("agent-card")) {
        when (card) {
            is SecretCard -> SecretBody(card, ready, busy, answer, onAnswerFocus)
            is FeedbackCard -> FeedbackBody(card, ready, busy, answer)
            is HandoffCard -> HandoffBody(card, ready, busy, answer, actions)
            is LinkCard -> LinkBody(card, ready, busy, answer, actions, onAnswerFocus)
        }
        error?.let {
            Text(
                it,
                Modifier.fillMaxWidth()
                    .background(Color(0xB80B0C10), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

private typealias Answer = (String, suspend (AgentCardActions) -> Unit) -> Unit

@Composable
private fun SecretBody(
    card: SecretCard,
    ready: Boolean,
    busy: String?,
    answer: Answer,
    onAnswerFocus: (Boolean) -> Unit,
) {
    // Kept only in memory, never in saved state: these are secrets.
    var values by remember(card.itemId) { mutableStateOf(card.fields.associate { it.key to "" }) }
    var shown by remember(card.itemId) { mutableStateOf(emptySet<String>()) }
    CardHeader(
        Icons.Outlined.Key,
        if (card.agentReadable) "Secret · Agent access for 24h" else "Secret · Hidden from agent",
    )
    CardTitle(card.label.ifBlank { "Your agent needs a secret" })
    if (card.reason.isNotBlank()) CardText(card.reason)
    card.url?.let { url ->
        val uriHandler = LocalUriHandler.current
        TextButton(
            onClick = { runCatching { uriHandler.openUri(url) } },
            contentPadding = PaddingValues(horizontal = 0.dp),
        ) {
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp), tint = Color.White)
            Text(
                "Open ${runCatching { URI(url).host }.getOrNull() ?: url}",
                Modifier.padding(start = 6.dp),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
    card.fields.forEach { field ->
        val visible = !field.secret || field.key in shown
        OutlinedTextField(
            value = values[field.key].orEmpty(),
            onValueChange = { values = values + (field.key to it) },
            label = { Text(field.label.ifBlank { "Secret" }) },
            placeholder = field.placeholder.takeIf(String::isNotBlank)?.let { { Text(it) } },
            singleLine = true,
            enabled = ready,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions =
                KeyboardOptions(keyboardType = if (field.secret) KeyboardType.Password else KeyboardType.Text),
            trailingIcon =
                if (!field.secret) null
                else {
                    {
                        IconButton(
                            onClick = { shown = if (field.key in shown) shown - field.key else shown + field.key }
                        ) {
                            Icon(
                                if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (visible) "Hide" else "Show",
                            )
                        }
                    }
                },
            modifier =
                Modifier.fillMaxWidth()
                    .testTag("secret-field")
                    .onFocusChanged { onAnswerFocus(it.isFocused) },
        )
    }
    CardText(
        when {
            !card.agentReadable -> "Stored securely, never shown to the agent"
            card.fields.size > 1 -> "Kept out of chat, in private files this agent's commands can read for 24 hours"
            else -> "Kept out of chat, in a private file this agent's commands can read for 24 hours"
        },
        alpha = .7f,
        size = 12,
    )
    val complete = card.fields.all { it.optional || values[it.key].orEmpty().isNotBlank() }
    CardButtons(
        decline = "Decline",
        primary = if (busy == "save") "Saving…" else "Save",
        ready = ready,
        primaryReady = complete,
        onDecline = { answer("decline") { it.answerSecret(card, null) } },
        onPrimary = { answer("save") { it.answerSecret(card, values) } },
    )
}

@Composable
private fun FeedbackBody(card: FeedbackCard, ready: Boolean, busy: String?, answer: Answer) {
    var includeConversation by remember(card.itemId) { mutableStateOf(false) }
    CardHeader(Icons.Outlined.Feedback, "Feedback report · ${feedbackKindLabel(card.kind)}")
    CardTitle("Send this report to the T3 team?")
    Column(
        Modifier.fillMaxWidth()
            .background(Color(0xB80B0C10), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (card.subject.isNotBlank())
            Text(card.subject, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        listOf("Expected" to card.expected, "What happened" to card.actual, "Workaround" to card.workaround)
            .filter { it.second.isNotBlank() }
            .forEach { (label, text) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(label, color = Color.White.copy(alpha = .6f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(text, color = Color.White.copy(alpha = .9f), fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
    }
    if (card.canIncludeConversation)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Include the conversation", color = Color.White, fontSize = 13.sp)
                Text(
                    "Sends what you and the agent wrote, not only an outline",
                    color = Color.White.copy(alpha = .7f),
                    fontSize = 12.sp,
                )
            }
            Switch(
                checked = includeConversation,
                onCheckedChange = { includeConversation = it },
                enabled = ready,
                colors = resinSwitchColors(),
            )
        }
    CardButtons(
        decline = "Don't send",
        primary = if (busy == "send") "Sending…" else "Send",
        ready = ready,
        onDecline = { answer("decline") { it.answerFeedback(card, send = false, includeConversation = false) } },
        onPrimary = { answer("send") { it.answerFeedback(card, send = true, includeConversation) } },
    )
}

@Composable
private fun HandoffBody(
    card: HandoffCard,
    ready: Boolean,
    busy: String?,
    answer: Answer,
    actions: AgentCardActions?,
) {
    var options by remember(card.itemId) { mutableStateOf<List<HandoffOption>?>(null) }
    var loadError by remember(card.itemId) { mutableStateOf<String?>(null) }
    var picked by remember(card.itemId) { mutableStateOf<String?>(null) }
    var project by remember(card.itemId) { mutableStateOf<String?>(null) }
    LaunchedEffect(card.itemId, actions) {
        if (actions == null) return@LaunchedEffect
        try {
            val loaded = actions.handoffOptions(card)
            options = loaded
            picked = loaded.firstOrNull { it.environmentId == card.environmentId && it.available }?.environmentId
                ?: loaded.firstOrNull { it.available }?.environmentId
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            loadError = failure.message ?: "Couldn't find the machines it could move to."
        }
    }
    CardHeader(Icons.Outlined.SwapHoriz, "Move thread")
    CardTitle(
        card.label?.let { "Move this thread to $it?" } ?: "Move this thread to another machine?"
    )
    CardText(
        "The agent asks to carry on there. The thread moves with its history, and only reads here afterwards."
    )
    card.continuationPrompt?.takeIf(String::isNotBlank)?.let {
        CardText("It picks up with: $it", alpha = .7f, size = 12, maxLines = 4)
    }
    val loaded = options
    val chosen = loaded?.firstOrNull { it.environmentId == picked }
    // The project the agent named holds only on the machine it suggested.
    val suggestedProject = card.projectId?.takeIf { chosen?.environmentId == card.environmentId }
    val needsProject = chosen != null && suggestedProject == null && chosen.projectSelectionRequired
    when {
        loadError != null -> CardText(loadError.orEmpty())
        loaded == null -> CardText("Finding machines…", alpha = .7f)
        loaded.isEmpty() ->
            CardText("This machine isn't linked to any other yet. Link one in T3 Code, then ask again.")
        else ->
            Column {
                loaded.forEach { option ->
                    ChoiceRow(
                        label = option.label,
                        detail = option.reason,
                        selected = option.environmentId == picked,
                        enabled = ready && option.available,
                        onClick = {
                            picked = option.environmentId
                            project = null
                        },
                    )
                }
            }
    }
    if (needsProject && chosen != null) {
        Text("Project there", color = Color.White.copy(alpha = .7f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        if (chosen.projects.isEmpty()) CardText("No projects there yet. Add one in T3 Code first.")
        Column {
            chosen.projects.forEach { choice ->
                ChoiceRow(
                    label = choice.title.ifBlank { choice.workspaceRoot },
                    detail = choice.workspaceRoot.takeIf { choice.title.isNotBlank() },
                    selected = choice.id == project,
                    enabled = ready,
                    onClick = { project = choice.id },
                )
            }
        }
    }
    CardButtons(
        decline = "Stay here",
        primary = if (busy == "move") "Moving…" else "Move",
        ready = ready,
        primaryReady = chosen != null && chosen.available && (!needsProject || project != null),
        onDecline = { answer("decline") { it.declineHandoff(card) } },
        onPrimary = {
            val target = chosen ?: return@CardButtons
            val into = suggestedProject ?: project ?: target.projectId
            answer("move") { it.startHandoff(card, target, into) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkBody(
    card: LinkCard,
    ready: Boolean,
    busy: String?,
    answer: Answer,
    actions: AgentCardActions?,
    onAnswerFocus: (Boolean) -> Unit,
) {
    var linked by remember(card.itemId) { mutableStateOf<List<LinkedMachine>>(emptyList()) }
    // An already-linked machine's id, or null for a new link.
    var existing by remember(card.itemId) { mutableStateOf<String?>(null) }
    var address by remember(card.itemId) { mutableStateOf(card.url.orEmpty()) }
    var code by remember(card.itemId) { mutableStateOf("") }
    var access by remember(card.itemId) { mutableStateOf(card.requestedAccess ?: "approval-required") }
    LaunchedEffect(card.itemId, actions) {
        if (actions == null) return@LaunchedEffect
        val machines = runCatching { actions.linkedMachines() }.getOrDefault(emptyList())
        linked = machines
        if (card.url == null)
            existing = machines.firstOrNull { it.environmentId == card.environmentId }?.environmentId
    }
    val named = card.label ?: card.url?.let { runCatching { URI(it).host }.getOrNull() }
    CardHeader(Icons.Outlined.Link, "Link a machine")
    CardTitle(named?.let { "Link $it?" } ?: "Link another machine?")
    if (card.reason.isNotBlank()) CardText(card.reason)
    if (linked.isNotEmpty()) {
        Text("Already linked", color = Color.White.copy(alpha = .7f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Column {
            linked.forEach { machine ->
                ChoiceRow(
                    label = machine.label,
                    detail = if (machine.reachable) null else "Not reachable right now",
                    selected = existing == machine.environmentId,
                    enabled = ready,
                    onClick = { existing = machine.environmentId },
                )
            }
            ChoiceRow(
                label = "A new link",
                detail = null,
                selected = existing == null,
                enabled = ready,
                onClick = { existing = null },
            )
        }
    }
    if (existing == null) {
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text("Address") },
            placeholder = { Text("https://machine.example:3773") },
            singleLine = true,
            enabled = ready,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth().onFocusChanged { onAnswerFocus(it.isFocused) },
        )
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text("Pairing code") },
            singleLine = true,
            enabled = ready,
            modifier = Modifier.fillMaxWidth().onFocusChanged { onAnswerFocus(it.isFocused) },
        )
        CardText("Make a code on that machine: run t3 pair there, or open its Connections settings.", alpha = .7f, size = 12)
        Text("Access", color = Color.White.copy(alpha = .7f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LinkAccessLevels.forEach { (level, label) ->
                FilterChip(
                    selected = access == level,
                    onClick = { access = level },
                    label = { Text(label) },
                    enabled = ready,
                )
            }
        }
    }
    val newLinkReady = address.isNotBlank() && code.isNotBlank()
    CardButtons(
        decline = "Decline",
        primary = if (busy == "link") "Linking…" else "Link",
        ready = ready,
        primaryReady = existing != null || newLinkReady,
        onDecline = { answer("decline") { it.answerLink(card, null) } },
        onPrimary = {
            val choice =
                existing?.let { LinkAnswer.Existing(it) }
                    ?: LinkAnswer.New(address.trim(), code.trim(), access)
            answer("link") { it.answerLink(card, choice) }
        },
    )
}

@Composable
private fun CardHeader(icon: ImageVector, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(16.dp), tint = Color.White.copy(alpha = .82f))
        Text(
            label,
            color = Color.White.copy(alpha = .82f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CardTitle(text: String) {
    Text(text, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium, lineHeight = 29.sp)
}

@Composable
private fun CardText(text: String, alpha: Float = .85f, size: Int = 13, maxLines: Int = Int.MAX_VALUE) {
    Text(
        text,
        color = Color.White.copy(alpha = alpha),
        fontSize = size.sp,
        lineHeight = (size + 5).sp,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** One choice in a list: a machine, a project, or a link. */
@Composable
private fun ChoiceRow(label: String, detail: String?, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
            colors =
                RadioButtonDefaults.colors(
                    selectedColor = Color.White,
                    unselectedColor = Color.White.copy(alpha = .7f),
                    disabledSelectedColor = Color.White.copy(alpha = .4f),
                    disabledUnselectedColor = Color.White.copy(alpha = .3f),
                ),
        )
        Column(Modifier.padding(start = 8.dp)) {
            Text(label, color = Color.White.copy(alpha = if (enabled) 1f else .5f), fontSize = 14.sp)
            detail?.let { Text(it, color = Color.White.copy(alpha = .6f), fontSize = 12.sp) }
        }
    }
}

/** Decline on the left, the answer filled and widest on the right, as on approvals. */
@Composable
private fun CardButtons(
    decline: String,
    primary: String,
    ready: Boolean,
    onDecline: () -> Unit,
    onPrimary: () -> Unit,
    primaryReady: Boolean = true,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onDecline,
            enabled = ready,
            modifier = Modifier.weight(1f).height(52.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = Color(0xA80B0C10),
                    contentColor = Color.White,
                    disabledContainerColor = Color(0x660B0C10),
                    disabledContentColor = Color.White.copy(alpha = .5f),
                ),
        ) {
            Text(decline, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Button(
            onClick = onPrimary,
            enabled = ready && primaryReady,
            modifier = Modifier.weight(1.7f).height(52.dp).testTag("agent-card-primary"),
            contentPadding = PaddingValues(horizontal = 18.dp),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = ResinInk,
                    disabledContainerColor = Color.White.copy(alpha = .4f),
                    disabledContentColor = ResinInk.copy(alpha = .6f),
                ),
        ) {
            Text(primary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun resinSwitchColors() =
    SwitchDefaults.colors(
        checkedThumbColor = ResinInk,
        checkedTrackColor = Color.White,
        uncheckedThumbColor = Color.White.copy(alpha = .75f),
        uncheckedTrackColor = Color(0xA80B0C10),
        uncheckedBorderColor = Color.White.copy(alpha = .25f),
    )

private fun feedbackKindLabel(kind: String) =
    when (kind) {
        "bug" -> "Bug"
        "confusing" -> "Confusing"
        "missing_capability" -> "Missing capability"
        "wrong_docs" -> "Wrong docs"
        else -> "Other"
    }

/**
 * Where a thread is going, above its composer: waiting for its turn to end (it can still stay),
 * on its way, moved (it carries on there and only reads here), or a move that failed.
 */
@Composable
internal fun HandoffBanner(threadId: String, handoff: ThreadHandoff, modifier: Modifier = Modifier) {
    val actions = LocalAgentCardActions.current
    val scope = rememberCoroutineScope()
    var busy by remember(handoff.handoffId) { mutableStateOf(false) }
    var error by remember(handoff.handoffId) { mutableStateOf<String?>(null) }
    val (text, action) =
        when (handoff.state) {
            "pending" -> "Moving to ${handoff.label} when this turn ends" to "Keep it here"
            "departing" -> "Moving to ${handoff.label}…" to null
            "departed" -> "Moved to ${handoff.label}. It carries on there and only reads here." to null
            else ->
                "Couldn't move to ${handoff.label}" +
                    (handoff.lastError?.let { ": $it" } ?: ".") to "Dismiss"
        }
    androidx.compose.material3.Surface(
        modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 8.dp).testTag("handoff-banner"),
        shape = RoundedCornerShape(20.dp),
        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.SwapHoriz,
                    null,
                    Modifier.size(18.dp),
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text,
                    Modifier.weight(1f).padding(start = 10.dp, end = 4.dp),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
                if (action != null && actions != null && handoff.handoffId.isNotBlank())
                    TextButton(
                        onClick = {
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
                        },
                        enabled = !busy,
                    ) { Text(action) }
            }
            error?.let {
                Text(
                    it,
                    Modifier.padding(start = 28.dp, top = 2.dp),
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
