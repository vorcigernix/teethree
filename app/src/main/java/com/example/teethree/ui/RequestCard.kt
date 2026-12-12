package com.example.teethree.ui

import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
) {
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
    // Neutral surface for the large card; tertiary only as an accent, so a light
    // tertiary palette (e.g. yellow) never floods the chat or washes out text.
    val accent = MaterialTheme.colorScheme.tertiary
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                if (request.questions.isEmpty()) "Your approval is needed"
                else "Your agent has a question",
                style = MaterialTheme.typography.titleMedium,
            )
            if (request.prompt.isNotBlank())
                SelectionContainer {
                    Text(request.prompt, style = MaterialTheme.typography.bodyMedium)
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
            val options = request.options.sortedBy { approvalRank(it.decision) }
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
                            onClick = { choose(option) },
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    options.forEach { option ->
                        when (option.decision) {
                            "accept" ->
                                Button(
                                    onClick = { choose(option) },
                                    enabled = enabled,
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.tertiary,
                                            contentColor = MaterialTheme.colorScheme.onTertiary,
                                        ),
                                ) {
                                    Text(option.label)
                                }
                            "decline",
                            "cancel" ->
                                TextButton(
                                    onClick = { choose(option) },
                                    enabled = enabled,
                                    colors =
                                        ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.tertiary
                                        ),
                                ) {
                                    Text(option.label)
                                }
                            else ->
                                OutlinedButton(
                                    onClick = { choose(option) },
                                    enabled = enabled,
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
