package com.example.teethree.ui

import androidx.compose.foundation.border
import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.teethree.data.ApprovalOption
import com.example.teethree.data.RuntimeRequest

@Composable
internal fun RequestCard(
    request: RuntimeRequest,
    enabled: Boolean,
    onRespond: (String, String) -> Unit,
    onAnswer: (String, Map<String, List<String>>) -> Unit,
    voiceHints: Boolean = false,
    spokenLabels: Boolean = false,
    onAnswerFocus: (Boolean) -> Unit = {},
    /** Starts a spoken answer ("allow", "no", or a reply). Shown as a mic beside the choices. */
    onVoiceReply: (() -> Unit)? = null,
) {
    request.card?.let { card ->
        AgentRequestCard(card, enabled, onAnswerFocus)
        return
    }
    var alwaysAllow by remember(request.id) { mutableStateOf(false) }
    var confirmation by remember(request) { mutableStateOf<ApprovalOption?>(null) }
    // An answered card leaves while its field may still hold focus; bring the dock back.
    val latestFocus by rememberUpdatedState(onAnswerFocus)
    DisposableEffect(request.id) { onDispose { latestFocus(false) } }
    var answers by
        rememberSaveable(request.id) {
            mutableStateOf(
                request.questions.associate { question ->
                    question.id to listOfNotNull(question.initialAnswer?.takeIf(String::isNotBlank))
                }
            )
        }
    val accent = Color.White
    RequestResin {
            val question = request.questions.isNotEmpty()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    if (question) Icons.AutoMirrored.Outlined.HelpOutline else Icons.Outlined.Shield,
                    null,
                    Modifier.size(16.dp),
                    tint = Color.White.copy(alpha = .82f),
                )
                Text(
                    if (question) "Question" else "Ask first · ${requestKindLabel(request.kind)}",
                    color = Color.White.copy(alpha = .82f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                when {
                    question -> "Your agent has a question"
                    request.kind.contains("command") -> "Run this command?"
                    request.kind.contains("file") -> "Apply these changes?"
                    else -> "Your approval is needed"
                },
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 29.sp,
            )
            if (request.prompt.isNotBlank())
                SelectionContainer {
                    if (!question && request.kind.contains("command"))
                        Row(
                            Modifier.fillMaxWidth()
                                .background(Color(0xB80B0C10), RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("$", color = Color.White.copy(alpha = .5f), fontSize = 14.sp, fontFamily = T3MonoFontFamily)
                            Text(request.prompt, color = Color.White, fontSize = 14.sp, fontFamily = T3MonoFontFamily)
                        }
                    else Text(request.prompt, color = Color.White.copy(alpha = .85f), fontSize = 13.sp, lineHeight = 18.sp)
                }
            request.questions.forEach { question ->
                Text(question.prompt, style = MaterialTheme.typography.labelLarge)
                question.options.forEach { option ->
                    FilterChip(
                        selected = option in answers[question.id].orEmpty(),
                        onClick = {
                            val previous = answers[question.id].orEmpty()
                            val next =
                                if (!question.multiple) listOf(option)
                                else if (option in previous) previous - option
                                else previous + option
                            answers = answers + (question.id to next)
                        },
                        label = { Text(option) },
                        enabled = enabled,
                    )
                }
                if (question.allowCustomAnswer) {
                    OutlinedTextField(
                        value =
                            answers[question.id]
                                .orEmpty()
                                .filterNot { it in question.options }
                                .joinToString("\n"),
                        onValueChange = { text ->
                            val selected =
                                if (question.multiple)
                                    answers[question.id].orEmpty().filter { it in question.options }
                                else emptyList()
                            answers =
                                answers +
                                    (question.id to
                                        (selected + listOfNotNull(text.takeIf(String::isNotBlank))))
                        },
                        label = { Text("Your answer") },
                        enabled = enabled,
                        modifier =
                            Modifier.fillMaxWidth().onFocusChanged { onAnswerFocus(it.isFocused) },
                    )
                }
            }
            if (request.questions.isNotEmpty())
                Button(
                    onClick = {
                        onAnswer(
                            request.id,
                            answers.filterValues { values -> values.any(String::isNotBlank) },
                        )
                    },
                    enabled =
                        enabled &&
                            request.questions
                                .filter { it.required }
                                .all { answers[it.id].orEmpty().any(String::isNotBlank) },
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = MaterialTheme.colorScheme.onTertiary,
                            disabledContainerColor =
                                MaterialTheme.colorScheme.surfaceContainerHighest,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                ) {
                    Text("Send answers")
                }
            val choose: (ApprovalOption) -> Unit = { option ->
                confirmation = option.confirmationOrNull()
                if (confirmation == null) onRespond(request.id, option.decision)
            }
            // Decline first, the one-time allow last and filled, as on the design's card.
            val sorted = request.options.sortedBy { approvalRank(it.decision) }
            // A standing allow ("for this session" or "always") becomes a switch beside Approve,
            // so the row keeps two clear choices. It still asks for confirmation when used.
            val once = sorted.firstOrNull { it.decision == "accept" }
            val standing = sorted.firstOrNull { it.decision == "acceptForSession" }
                ?: sorted.firstOrNull { it.decision == "acceptAlways" }
            val options = if (once != null && standing != null) sorted - standing else sorted
            if (once != null && standing != null)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(standing.label, Modifier.weight(1f), color = Color.White, fontSize = 13.sp)
                    Switch(
                        checked = alwaysAllow,
                        onCheckedChange = { alwaysAllow = it },
                        enabled = enabled,
                        modifier = Modifier.testTag("always-allow"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ResinInk,
                            checkedTrackColor = Color.White,
                            uncheckedThumbColor = Color.White.copy(alpha = .75f),
                            uncheckedTrackColor = Color(0xA80B0C10),
                            uncheckedBorderColor = Color.White.copy(alpha = .25f),
                        ),
                    )
                }
            val pick: (ApprovalOption) -> Unit = { option ->
                choose(if (option == once && alwaysAllow && standing != null) standing else option)
            }
            val spoken =
                options.mapNotNull { option ->
                    approvalKeyword(option.decision)?.takeIf { option.warning == null }
                }
            if (spokenLabels && options.size <= 3)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { option ->
                        SpokenOptionButton(
                            option.label,
                            approvalKeyword(option.decision)?.takeIf { option.warning == null },
                            primary = option.decision == "accept",
                            enabled = enabled,
                            onClick = { pick(option) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            else {
                if (voiceHints && spoken.isNotEmpty())
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Default.Mic, null, Modifier.size(16.dp))
                        Text(spokenChoices(spoken), style = MaterialTheme.typography.bodyMedium)
                    }
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    // Two or three choices share the row, the one-time allow widest; more wrap.
                    maxItemsInEachRow =
                        if (options.size <= 3) options.size.coerceAtLeast(1) + (if (onVoiceReply != null) 1 else 0)
                        else Int.MAX_VALUE,
                ) {
                    if (onVoiceReply != null)
                        Box(
                            Modifier.size(52.dp)
                                .clip(CircleShape)
                                .background(Color(0xA80B0C10))
                                .clickable(enabled = enabled, onClick = onVoiceReply)
                                .semantics { contentDescription = "Answer by voice" }
                                .testTag("request-voice"),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Default.Mic, null, Modifier.size(24.dp), tint = Color.White) }
                    options.forEach { option ->
                        val share = if (options.size <= 3)
                            Modifier.weight(if (option.decision == "accept") 1.7f else 1f) else Modifier
                        when (option.decision) {
                            "accept" ->
                                Button(
                                    onClick = { pick(option) },
                                    enabled = enabled,
                                    modifier = share.height(52.dp),
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = Color.White,
                                            contentColor = ResinInk,
                                            disabledContainerColor = Color.White.copy(alpha = .4f),
                                            disabledContentColor = ResinInk.copy(alpha = .6f),
                                        ),
                                ) {
                                    Icon(Icons.Outlined.Check, null, Modifier.size(20.dp))
                                    Text(option.label, Modifier.padding(start = 6.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                }
                            "decline",
                            "cancel" ->
                                Button(
                                    onClick = { pick(option) },
                                    enabled = enabled,
                                    modifier = share.height(52.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = Color(0xA80B0C10),
                                            contentColor = Color.White,
                                            disabledContainerColor = Color(0x660B0C10),
                                            disabledContentColor = Color.White.copy(alpha = .5f),
                                        ),
                                ) {
                                    Text(option.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                }
                            else ->
                                OutlinedButton(
                                    onClick = { pick(option) },
                                    enabled = enabled,
                                    modifier = share.height(52.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                                    colors =
                                        ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.tertiary
                                        ),
                                ) {
                                    Text(option.label)
                                }
                        }
                    }
                }
            }
    }
    confirmation?.let { option ->
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text(option.label) },
            text = { Text(option.warning.orEmpty()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmation = null
                        onRespond(request.id, option.decision)
                    },
                    enabled = enabled,
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = { TextButton(onClick = { confirmation = null }) { Text("Cancel") } },
        )
    }
}

/**
 * The frame every request sits in. The request carries the ongoing action, so it is rose resin
 * with white type. Everything inside reads the theme, so it swaps in white-on-resin colours rather
 * than styling each control.
 */
/** A request's sheet: rose like the card on the chat list, a beat apart so the two never move in step. */
private val RequestSheet = Auro.Rose.copy(phase = 17.4f)

@Composable
internal fun RequestResin(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    MaterialTheme(colorScheme = resinColorScheme()) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(
                modifier.fillMaxWidth()
                    .auroFlow(
                        RequestSheet, cornerRadius = 36.dp,
                        ambient = AmbientGlow(.86f, spread = .64f),
                        shadowAlpha = .4f, shadowBlur = 32.dp, shadowOffset = 14.dp,
                    )
                    .border(1.dp, Color(0x34FF7BA8), RoundedCornerShape(36.dp))
                    .padding(start = 22.dp, end = 18.dp, top = 18.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

private fun approvalRank(decision: String) =
    when (decision) {
        "decline" -> 0
        "cancel" -> 1
        "acceptForSession",
        "acceptAlways" -> 2
        "accept" -> 3
        else -> 4
    }

/** 'Say “allow” or “no”'. */
internal fun spokenChoices(words: List<String>): String {
    val quoted = words.reversed().map { "“$it”" }
    return "Say " +
        if (quoted.size == 1) quoted[0]
        else quoted.dropLast(1).joinToString(", ") + " or " + quoted.last()
}

/** An approval choice that also shows the word to say for it (hands-free mode). */
@Composable
private fun SpokenOptionButton(
    label: String,
    keyword: String?,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val content = if (primary) colors.onTertiary else colors.tertiary
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        color = if (primary) colors.tertiary else Color.Transparent,
        contentColor = content,
        border = if (primary) null else BorderStroke(1.dp, colors.tertiary),
        modifier = modifier,
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (keyword != null)
                Text(
                    "say “$keyword”",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Normal,
                    color = content.copy(alpha = if (primary) 0.8f else 1f),
                )
        }
    }
}

internal fun ApprovalOption.confirmationOrNull(): ApprovalOption? = when {
    warning != null -> this
    decision == "acceptForSession" -> copy(warning = "Allow this action for the rest of the session?")
    decision == "acceptAlways" -> copy(warning = "Allow this action for future requests too?")
    else -> null
}

/** Dark type on the white buttons that sit on resin. */
internal val ResinInk = Color(0xFF0B0C10)

private fun requestKindLabel(kind: String): String = when {
    kind.contains("command") -> "shell command"
    kind.contains("file") -> "file changes"
    kind.isBlank() -> "request"
    else -> kind.replace('_', ' ').replace('-', ' ')
}
