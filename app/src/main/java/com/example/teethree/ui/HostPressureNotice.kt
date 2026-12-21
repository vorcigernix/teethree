package com.example.teethree.ui

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.example.teethree.data.PressureAgent
import com.example.teethree.data.PressureDismissal
import com.example.teethree.data.PressureHide
import com.example.teethree.data.PressureKind
import com.example.teethree.data.formatBytes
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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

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

/** The notice's amber, the one warm voice in the app; darker on the light framework. */
@Immutable
private class Amber(
    val ink: Color,
    val title: Color,
    val body: Color,
    val fill: Color,
    val openFill: Color,
    val edge: Color,
    val openEdge: Color,
    val nextBar: Color,
)

@Composable
private fun amber(): Amber =
    if (darkFramework())
        Amber(
            ink = Color(0xFFF5B864),
            title = Color(0xFFFDE7C4),
            body = Color(0xFFD4C4B0),
            fill = Color(0xFF231B12),
            openFill = Color(0xFF1B1612),
            edge = Color(0x42F5B864),
            openEdge = Color(0x48F5B864),
            nextBar = Color(0xFFE09A58),
        )
    else
        Amber(
            ink = Color(0xFF9A5B00),
            title = Color(0xFF4A2E05),
            body = Color(0xFF66533D),
            fill = Color(0xFFFFF1DC),
            openFill = Color(0xFFFFF7EC),
            edge = Color(0x5C9A5B00),
            openEdge = Color(0x669A5B00),
            nextBar = Color(0xFFC77A2E),
        )

/**
 * One notice however many machines are strained. Tap to read what is wrong and which agents
 * weigh most; it can be muted until the problem clears, for an hour, or until tomorrow.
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
    val tone = amber()
    val collapsedTitle =
        if (only != null) pressureTitle(only.kinds.first(), only.label) else pressureSummary(machines.map { it.kinds.first() })
    // Open, several problems on one machine read as one: what is short goes in the line under it.
    val openTitle =
        if (only != null && only.kinds.size > 1) "${only.label} is under pressure" else collapsedTitle
    val openSubtitle =
        when {
            only == null -> machines.joinToString(" · ") { it.label }
            only.kinds.size > 1 -> kindsLine(only.kinds)
            else -> null
        }
    val stat = only?.let(::pressureStat)
    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "pressure-fold")
    val corner by animateDpAsState(if (expanded) 22.dp else 18.dp, label = "pressure-corner")
    val fill by animateColorAsState(if (expanded) tone.openFill else tone.fill, label = "pressure-fill")
    val edge by animateColorAsState(if (expanded) tone.openEdge else tone.edge, label = "pressure-edge")
    val shape = RoundedCornerShape(corner)
    Column(
        modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .testTag("host-pressure")
            .clip(shape)
            .background(fill)
            .border(1.dp, edge, shape)
            .animateContentSize()
    ) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide details" else "Show details") {
                    expanded = !expanded
                }
                .padding(
                    start = if (expanded) 16.dp else 14.dp,
                    end = if (expanded) 16.dp else 14.dp,
                    top = if (expanded) 15.dp else 11.dp,
                    bottom = if (expanded) 0.dp else 11.dp,
                ),
            verticalAlignment = if (expanded && openSubtitle != null) Alignment.Top else Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                Icons.Outlined.WarningAmber,
                null,
                Modifier.size(18.dp).then(if (expanded && openSubtitle != null) Modifier.padding(top = 1.dp) else Modifier),
                tint = tone.ink,
            )
            if (expanded)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(openTitle, style = kitText(14.5f, FontWeight.SemiBold), color = tone.title)
                    openSubtitle?.let { Text(it, style = kitText(12f), color = tone.ink.copy(alpha = .75f)) }
                }
            else {
                Text(
                    collapsedTitle,
                    Modifier.weight(1f),
                    style = kitText(13.5f, FontWeight.Medium),
                    color = tone.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                stat?.let { (shown, spoken) ->
                    Text(
                        shown,
                        Modifier.semantics { contentDescription = spoken },
                        style = kitText(12f, mono = true),
                        color = tone.ink,
                        maxLines = 1,
                    )
                }
            }
            Icon(
                Icons.Outlined.KeyboardArrowDown,
                null,
                Modifier.size(18.dp).rotate(turn),
                tint = tone.ink.copy(alpha = .69f),
            )
        }
        if (expanded)
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 15.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val guidance =
                    if (only != null) only.kinds.joinToString(" ") { pressureExplanation(it, only.pressure) }
                    else
                        PressureKind.entries
                            .filter { kind -> machines.any { kind in it.kinds } }
                            .joinToString(" ") { pressureExplanation(it, null) }
                Text(guidance, style = kitText(12.5f).copy(lineHeight = 1.4.em), color = tone.body)
                machines.forEach { machine ->
                    val agents = pressureAgents(machine.pressure)
                    if (only == null || agents.isNotEmpty())
                        AgentUsage(machine, agents, heading = only == null, tone, threadTitle, onOpenThread)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Mute:", style = kitText(12f), color = MaterialTheme.colorScheme.outline)
                    if (machines.all { pressureCanHideUntilClear(it.pressure) })
                        MuteChoice("Until clear", "Mute until it clears") { onHide(PressureHide.UntilClear) }
                    MuteChoice("1 hour", "Mute for 1 hour") { onHide(PressureHide.Hour) }
                    MuteChoice("Tomorrow", "Mute until tomorrow") { onHide(PressureHide.Tomorrow) }
                }
            }
    }
}

/** "Low on memory · almost out of disk space". */
private fun kindsLine(kinds: List<PressureKind>): String =
    kinds.mapIndexed { index, kind ->
        pressureTitle(kind, null).let { if (index == 0) it else it.replaceFirstChar(Char::lowercase) }
    }.joinToString(" · ")

/**
 * The number beside the closed notice, shown and spoken: what the agents hold when memory is
 * short, what is left when the disk is. Nothing when the machine didn't say.
 */
private fun pressureStat(machine: StrainedMachine): Pair<String, String>? {
    val pressure = machine.pressure
    return when (machine.kinds.first()) {
        PressureKind.Memory -> {
            val macOS = (pressure["macOSMemory"] as? JsonObject)?.get("agentBytes") as? JsonPrimitive
            val bytes =
                macOS?.longOrNull
                    ?: pressureAgents(pressure).sumOf { it.memoryBytes }.takeIf { it > 0 }
                    ?: return null
            formatBytes(bytes) to "Agents use ${formatBytes(bytes)}"
        }
        PressureKind.Disk -> {
            val free = (pressure["diskFreeBytes"] as? JsonPrimitive)?.longOrNull ?: return null
            "${formatBytes(free)} free" to "${formatBytes(free)} free"
        }
        PressureKind.Cpu, PressureKind.Io -> null
    }
}

/** The agents weighing most on one machine, each with a bar against the heaviest. */
@Composable
private fun AgentUsage(
    machine: StrainedMachine,
    agents: List<PressureAgent>,
    heading: Boolean,
    tone: Amber,
    threadTitle: (StrainedMachine, String) -> String?,
    onOpenThread: (StrainedMachine, String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val byCpu = pressureRankedByCpu(machine.pressure)
    fun weight(agent: PressureAgent): Double =
        if (byCpu) agent.cpuCores ?: 0.0 else agent.memoryBytes.toDouble()
    val heaviest = agents.maxOfOrNull(::weight)?.takeIf { it > 0 }
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(colors.surface.copy(alpha = .56f))
            .border(1.dp, colors.onSurface.copy(alpha = .07f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (heading)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    machine.label,
                    Modifier.weight(1f, fill = false),
                    style = kitText(12.5f, FontWeight.SemiBold),
                    color = tone.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    kindsLine(machine.kinds),
                    style = kitText(12f),
                    color = tone.ink.copy(alpha = .75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        var ownIndex = 0
        agents.forEach { agent ->
            val threadId = agent.threadId
            val title = threadId?.let { threadTitle(machine, it) }
            val shared = threadId == null
            val bar =
                when {
                    shared -> colors.onSurfaceVariant
                    ownIndex++ == 0 -> tone.ink
                    else -> tone.nextBar
                }
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .then(
                        if (threadId != null && title != null)
                            Modifier.clickable(role = Role.Button, onClickLabel = "Open chat") { onOpenThread(machine, threadId) }
                        else Modifier
                    ),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        title ?: if (shared) "${agent.agent} (shared)" else agent.agent,
                        Modifier.weight(1f),
                        style = kitText(12.5f),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        pressureAgentUsage(agent, byCpu),
                        style = kitText(12f, mono = true),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                val share = heaviest?.let { (weight(agent) / it).toFloat().coerceIn(0f, 1f) } ?: 0f
                Box(
                    Modifier.fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.onSurface.copy(alpha = .06f))
                ) {
                    if (share > 0f)
                        Box(Modifier.fillMaxWidth(share).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(bar))
                }
            }
        }
    }
}

@Composable
private fun MuteChoice(label: String, spoken: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Text(
        label,
        Modifier.clip(shape)
            .background(colors.onSurface.copy(alpha = .06f))
            .border(1.dp, colors.onSurface.copy(alpha = .09f), shape)
            .clickable(role = Role.Button, onClickLabel = spoken, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        style = kitText(12f, FontWeight.Medium),
        color = colors.onSurface,
        maxLines = 1,
    )
}
