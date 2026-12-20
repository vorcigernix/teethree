package com.example.teethree.ui

import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.teethree.data.PressureDismissal
import com.example.teethree.data.PressureHide
import com.example.teethree.data.PressureKind
import com.example.teethree.data.pressureAgentUsage
import com.example.teethree.data.pressureAgents
import com.example.teethree.data.pressureCanHideUntilClear
import com.example.teethree.data.pressureExplanation
import com.example.teethree.data.pressureRankedByCpu
import com.example.teethree.data.pressureSummary
import com.example.teethree.data.pressureTitle
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** A connected machine short of memory, disk or CPU, with the warnings this phone still shows. */
internal data class StrainedMachine(
    val connectionId: String,
    val environmentId: String,
    val label: String,
    val pressure: JsonObject,
    val kinds: List<PressureKind>,
)

/** Warnings hidden on this phone, kept across restarts. */
internal class PressureDismissalStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("host-pressure", Context.MODE_PRIVATE)
    private val serializer = ListSerializer(PressureDismissal.serializer())

    fun read(): List<PressureDismissal> =
        preferences.getString("dismissals", null)?.let {
            runCatching { Json.decodeFromString(serializer, it) }.getOrNull()
        }.orEmpty()

    fun save(dismissals: List<PressureDismissal>) {
        preferences.edit().putString("dismissals", Json.encodeToString(serializer, dismissals)).apply()
    }
}

/**
 * One notice however many machines are strained. Tap to read what is wrong and which agents
 * weigh most; it can be hidden until the problem clears, for an hour, or until tomorrow.
 */
@Composable
internal fun HostPressureNotice(
    machines: List<StrainedMachine>,
    threadTitle: (StrainedMachine, String) -> String?,
    onOpenThread: (StrainedMachine, String) -> Unit,
    onHide: (PressureHide) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (machines.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    val only = machines.singleOrNull()
    val title =
        if (only != null) pressureTitle(only.kinds.first(), only.label) else pressureSummary(machines.map { it.kinds.first() })
    val warm = Color(0xFFF59E0B)
    val colors = MaterialTheme.colorScheme
    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "pressure-fold")
    Surface(
        modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("host-pressure"),
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainerHigh,
    ) {
        Column(
            Modifier.border(1.dp, warm.copy(alpha = .45f), RoundedCornerShape(22.dp)).animateContentSize()
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide details" else "Show details") {
                        expanded = !expanded
                    }
                    .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.WarningAmber, null, Modifier.size(20.dp), tint = warm)
                Text(
                    title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = if (expanded) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    Icons.Outlined.KeyboardArrowDown,
                    null,
                    Modifier.size(20.dp).rotate(turn),
                    tint = colors.onSurfaceVariant,
                )
            }
            if (expanded)
                Column(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (only != null) {
                        only.kinds.forEach { kind ->
                            if (only.kinds.size > 1)
                                Text(pressureTitle(kind, only.label), style = MaterialTheme.typography.labelLarge)
                            Text(pressureExplanation(kind, only.pressure), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        AgentRows(only, threadTitle, onOpenThread)
                    } else {
                        // Each problem explained once; each machine then lists its own and its agents.
                        val kinds = PressureKind.entries.filter { kind -> machines.any { kind in it.kinds } }
                        kinds.forEach { kind ->
                            if (kinds.size > 1) Text(pressureTitle(kind, null), style = MaterialTheme.typography.labelLarge)
                            Text(pressureExplanation(kind, null), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        machines.forEach { machine ->
                            HorizontalDivider()
                            Text(machine.label, style = MaterialTheme.typography.labelLarge)
                            if (kinds.size > 1)
                                Text(
                                    machine.kinds.joinToString(" · ") { pressureTitle(it, null) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            AgentRows(machine, threadTitle, onOpenThread)
                        }
                    }
                    Text("Hide this notice", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (machines.all { pressureCanHideUntilClear(it.pressure) })
                            HideChoice("Until it clears") { onHide(PressureHide.UntilClear) }
                        HideChoice("1 hour") { onHide(PressureHide.Hour) }
                        HideChoice("Tomorrow") { onHide(PressureHide.Tomorrow) }
                    }
                }
        }
    }
}

@Composable
private fun AgentRows(
    machine: StrainedMachine,
    threadTitle: (StrainedMachine, String) -> String?,
    onOpenThread: (StrainedMachine, String) -> Unit,
) {
    val byCpu = pressureRankedByCpu(machine.pressure)
    pressureAgents(machine.pressure).forEach { agent ->
        val threadId = agent.threadId
        val title = threadId?.let { threadTitle(machine, it) }
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .then(
                    if (threadId != null && title != null)
                        Modifier.clickable(role = Role.Button, onClickLabel = "Open chat") { onOpenThread(machine, threadId) }
                    else Modifier
                )
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                title ?: if (threadId == null) "${agent.agent} (shared)" else agent.agent,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                pressureAgentUsage(agent, byCpu),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HideChoice(label: String, onClick: () -> Unit) {
    Text(
        label,
        Modifier.clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}
