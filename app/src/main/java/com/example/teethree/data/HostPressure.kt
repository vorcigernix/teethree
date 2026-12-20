package com.example.teethree.data

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * What can stall work on a machine, most actionable first: running out of memory or disk ends
 * turns, a busy CPU or disk only slows them.
 */
enum class PressureKind(val key: String) {
    Memory("memory"),
    Disk("disk"),
    Cpu("cpu"),
    Io("io"),
}

/** One of the agents using the most of what is short. A null thread is shared by several. */
data class PressureAgent(val threadId: String?, val agent: String, val memoryBytes: Long, val cpuCores: Double?)

/** The machine's reading, from its settings stream. Present only while something is strained. */
internal fun hostPressure(config: JsonObject?): JsonObject? = config?.get("hostPressure") as? JsonObject

private fun JsonObject.level(kind: PressureKind) = string(kind.key, "none")

/** macOS warns about memory before it turns severe: past that, it can suspend the whole app. */
internal fun pressureWarnings(pressure: JsonObject): List<PressureKind> {
    val severe = PressureKind.entries.filter { pressure.level(it) == "severe" }
    val macOS = pressure["macOSMemory"]
    return when {
        // Pressure macOS reports, but T3 Code is below the alert threshold or unmeasured.
        macOS is JsonNull -> severe - PressureKind.Memory
        macOS is JsonObject && pressure.level(PressureKind.Memory) == "elevated" -> listOf(PressureKind.Memory) + severe
        else -> severe
    }
}

internal fun pressureAgents(pressure: JsonObject): List<PressureAgent> =
    pressure.array("heaviestAgents").mapNotNull { raw ->
        val agent = raw as? JsonObject ?: return@mapNotNull null
        PressureAgent(
            agent.nullableString("threadId"),
            agent.string("agent").ifBlank { "agent" },
            agent.long("memoryBytes"),
            (agent["cpuCores"] as? JsonPrimitive)?.doubleOrNull,
        )
    }

/** Agents are ranked by memory, unless the CPU is under more pressure; macOS measures only memory. */
internal fun pressureRankedByCpu(pressure: JsonObject): Boolean {
    if (pressure["macOSMemory"] is JsonObject) return false
    val rank = mapOf("none" to 0, "elevated" to 1, "severe" to 2)
    return (rank[pressure.level(PressureKind.Cpu)] ?: 0) > (rank[pressure.level(PressureKind.Memory)] ?: 0)
}

/** When this spell of the problem began. A new time is a new spell; older hosts don't say. */
internal fun pressureEpisode(pressure: JsonObject, kind: PressureKind): Long? {
    val macOS = pressure["macOSMemory"] as? JsonObject
    if (kind == PressureKind.Memory && macOS != null) return (macOS["since"] as? JsonPrimitive)?.longOrNull
    return (pressure.obj("severeSince")[kind.key] as? JsonPrimitive)?.longOrNull
}

/** Without spell times the end of a problem can't be told, so a hide can only last a while. */
internal fun pressureCanHideUntilClear(pressure: JsonObject): Boolean = pressure.containsKey("severeSince")

/** One machine's warning of one kind, hidden on this phone. A null [until] lasts the spell. */
@Serializable
data class PressureDismissal(val environmentId: String, val kind: String, val since: Long?, val until: Long?)

enum class PressureHide {
    UntilClear,
    Hour,
    Tomorrow,
}

/** The warnings to show: a timed hide lasts until its time, "until it clears" for one spell. */
internal fun shownPressureWarnings(
    dismissals: List<PressureDismissal>,
    environmentId: String,
    pressure: JsonObject,
    now: Instant,
): List<PressureKind> =
    pressureWarnings(pressure).filter { kind ->
        dismissals.none { hidden ->
            hidden.environmentId == environmentId &&
                hidden.kind == kind.key &&
                (if (hidden.until == null) hidden.since == pressureEpisode(pressure, kind)
                else now.toEpochMilli() < hidden.until)
        }
    }

/**
 * Hides the warnings the notice showed, and drops hides that have run out. Tomorrow means 9:00
 * the next day here.
 */
internal fun hidePressure(
    dismissals: List<PressureDismissal>,
    shown: List<Triple<String, JsonObject, List<PressureKind>>>,
    hide: PressureHide,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): List<PressureDismissal> {
    val nowMs = now.toEpochMilli()
    val tomorrow = now.atZone(zone).toLocalDate().plusDays(1).atTime(LocalTime.of(9, 0)).atZone(zone).toInstant()
    val added =
        shown.flatMap { (environmentId, pressure, kinds) ->
            kinds.map { kind ->
                val since = pressureEpisode(pressure, kind)
                PressureDismissal(
                    environmentId,
                    kind.key,
                    since,
                    when {
                        hide == PressureHide.Tomorrow -> tomorrow.toEpochMilli()
                        hide == PressureHide.Hour || since == null -> nowMs + 60 * 60 * 1000
                        else -> null
                    },
                )
            }
        }
    val kept =
        dismissals.filter { old ->
            added.none { it.environmentId == old.environmentId && it.kind == old.kind } &&
                (old.until == null || nowMs < old.until)
        }
    return kept + added
}

internal fun pressureTitle(kind: PressureKind, machine: String?): String =
    when (kind) {
        PressureKind.Memory -> if (machine == null) "Low on memory" else "$machine is low on memory"
        PressureKind.Disk -> if (machine == null) "Almost out of disk space" else "$machine is almost out of disk space"
        PressureKind.Io -> if (machine == null) "Disk I/O waits" else "Disk I/O waits on $machine"
        PressureKind.Cpu -> if (machine == null) "Machine overloaded" else "$machine is overloaded"
    }

/** Several machines at once: one line for them all. */
internal fun pressureSummary(firstKinds: List<PressureKind>): String {
    val count = firstKinds.size
    return when (firstKinds.distinct().singleOrNull()) {
        PressureKind.Memory -> "$count machines are low on memory"
        PressureKind.Disk -> "$count machines are almost out of disk space"
        PressureKind.Io -> "$count machines have disk I/O waits"
        PressureKind.Cpu -> "$count machines are overloaded"
        null -> "$count machines need attention"
    }
}

internal fun pressureExplanation(kind: PressureKind, pressure: JsonObject?): String =
    when (kind) {
        PressureKind.Memory -> {
            val macOS = pressure?.get("macOSMemory") as? JsonObject
            if (macOS != null) {
                val agentBytes = (macOS["agentBytes"] as? JsonPrimitive)?.longOrNull
                if (agentBytes == null) "macOS can include local agents and their tools in T3 Code's memory total."
                else
                    "Local agents and their tools use about ${formatBytes(agentBytes)}. macOS can include this in " +
                        "T3 Code's memory total."
            } else
                "Agents keep waiting while the system frees up memory, so they may stop responding. Stopping the " +
                    "largest agent helps the rest."
        }
        PressureKind.Disk -> {
            val free = (pressure?.get("diskFreeBytes") as? JsonPrimitive)?.longOrNull
            if (free == null) "Agents fail once the disk is full. Remove worktrees you no longer need."
            else
                "${formatBytes(free)} left where T3 Code keeps its data and worktrees. Agents fail once it is full. " +
                    "Remove worktrees you no longer need."
        }
        PressureKind.Cpu -> "Some tasks are waiting for a free CPU."
        PressureKind.Io -> "Some tasks are waiting for disk reads or writes."
    }

/** Memory or cores, whichever the agents were ranked by. */
internal fun pressureAgentUsage(agent: PressureAgent, byCpu: Boolean): String {
    val cores = agent.cpuCores
    if (!byCpu || cores == null) return formatBytes(agent.memoryBytes)
    val count = if (cores % 1.0 == 0.0) cores.toLong().toString() else String.format(Locale.US, "%.1f", cores)
    return if (cores == 1.0) "1 core" else "$count cores"
}

/** The desktop's byte sizes: binary steps, one decimal under ten. */
internal fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    fun step(value: Double) = String.format(Locale.US, if (value < 10) "%.1f" else "%.0f", value)
    val kb = step(bytes / 1024.0)
    if (kb.toDouble() < 1024) return "$kb KB"
    val mb = step(bytes / (1024.0 * 1024))
    if (mb.toDouble() < 1024) return "$mb MB"
    return String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024 * 1024))
}
