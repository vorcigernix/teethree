package com.example.teethree.data

import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HostPressureTest {
    private fun json(value: String): JsonObject = Json.parseToJsonElement(value).jsonObject

    private fun pressure(
        memory: String = "none",
        disk: String = "none",
        cpu: String = "none",
        io: String = "none",
        extra: String = "",
    ) =
        json(
            """{"memory":"$memory","disk":"$disk","cpu":"$cpu","io":"$io","diskFreeBytes":null,"heaviestAgents":[]$extra}"""
        )

    private val now = Instant.parse("2026-12-20T15:00:00Z")

    @Test
    fun onlySevereProblemsWarnMostActionableFirst() {
        assertEquals(emptyList<PressureKind>(), pressureWarnings(pressure(memory = "elevated", cpu = "elevated")))
        assertEquals(
            listOf(PressureKind.Memory, PressureKind.Disk, PressureKind.Cpu, PressureKind.Io),
            pressureWarnings(pressure(memory = "severe", disk = "severe", cpu = "severe", io = "severe")),
        )
    }

    @Test
    fun macOSMemoryWarnsEarlyOrNotAtAll() {
        // Pressure T3 Code can't be blamed for, or can't measure, isn't its warning to give.
        assertEquals(
            listOf(PressureKind.Disk),
            pressureWarnings(pressure(memory = "severe", disk = "severe", extra = ""","macOSMemory":null""")),
        )
        // Before macOS suspends the app, elevated memory already warns.
        assertEquals(
            listOf(PressureKind.Memory),
            pressureWarnings(pressure(memory = "elevated", extra = ""","macOSMemory":{"since":5,"agentBytes":null}""")),
        )
    }

    @Test
    fun hidingUntilItClearsLastsOneSpell() {
        val spell = pressure(memory = "severe", extra = ""","severeSince":{"memory":100}""")
        val hidden = hidePressure(emptyList(), listOf(Triple("env", spell, listOf(PressureKind.Memory))), PressureHide.UntilClear, now)

        assertEquals(listOf(PressureDismissal("env", "memory", 100, null)), hidden)
        assertEquals(emptyList<PressureKind>(), shownPressureWarnings(hidden, "env", spell, now.plusSeconds(86_400)))
        // The problem came back: a new spell warns again.
        val again = pressure(memory = "severe", extra = ""","severeSince":{"memory":900}""")
        assertEquals(listOf(PressureKind.Memory), shownPressureWarnings(hidden, "env", again, now))
        // Another machine's warning was never hidden.
        assertEquals(listOf(PressureKind.Memory), shownPressureWarnings(hidden, "other", spell, now))
    }

    @Test
    fun withoutSpellTimesAHideLastsAnHour() {
        val old = pressure(disk = "severe")
        assertFalse(pressureCanHideUntilClear(old))

        val hidden = hidePressure(emptyList(), listOf(Triple("env", old, listOf(PressureKind.Disk))), PressureHide.UntilClear, now)

        assertEquals(now.toEpochMilli() + 3_600_000, hidden.single().until)
        assertEquals(emptyList<PressureKind>(), shownPressureWarnings(hidden, "env", old, now.plusSeconds(3_599)))
        assertEquals(listOf(PressureKind.Disk), shownPressureWarnings(hidden, "env", old, now.plusSeconds(3_600)))
    }

    @Test
    fun tomorrowMeansNineInTheMorningHere() {
        val zone = ZoneId.of("Europe/Prague")
        val hidden =
            hidePressure(
                emptyList(),
                listOf(Triple("env", pressure(cpu = "severe"), listOf(PressureKind.Cpu))),
                PressureHide.Tomorrow,
                now,
                zone,
            )
        assertEquals(Instant.parse("2026-12-21T08:00:00Z").toEpochMilli(), hidden.single().until)
    }

    @Test
    fun aNewHideReplacesTheOldOneAndRunOutHidesAreDropped() {
        val spent = PressureDismissal("env", "io", null, now.toEpochMilli() - 1)
        val earlier = PressureDismissal("env", "cpu", null, now.toEpochMilli() + 10)
        val kept = PressureDismissal("env", "memory", 7, null)

        val hidden =
            hidePressure(
                listOf(spent, earlier, kept),
                listOf(Triple("env", pressure(cpu = "severe"), listOf(PressureKind.Cpu))),
                PressureHide.Hour,
                now,
            )

        assertEquals(listOf(kept, PressureDismissal("env", "cpu", null, now.toEpochMilli() + 3_600_000)), hidden)
    }

    @Test
    fun theNoticeSaysWhatIsWrongAndWhoWeighsMost() {
        assertEquals("Studio is low on memory", pressureTitle(PressureKind.Memory, "Studio"))
        assertEquals("Disk I/O waits on Studio", pressureTitle(PressureKind.Io, "Studio"))
        assertEquals("2 machines are overloaded", pressureSummary(listOf(PressureKind.Cpu, PressureKind.Cpu)))
        assertEquals("2 machines need attention", pressureSummary(listOf(PressureKind.Cpu, PressureKind.Disk)))
        assertTrue(
            pressureExplanation(PressureKind.Disk, json("""{"diskFreeBytes":1610612736}""")).startsWith("1.5 GB left")
        )

        val loaded =
            pressure(
                cpu = "severe",
                extra =
                    ""","heaviestAgents":[{"threadId":"t1","agent":"codex","memoryBytes":3221225472,"cpuCores":2},{"threadId":null,"agent":"claude","memoryBytes":524288000,"cpuCores":null}]""",
            )
        val agents = pressureAgents(loaded)
        assertEquals(listOf("t1", null), agents.map { it.threadId })
        assertTrue(pressureRankedByCpu(loaded))
        assertEquals("2 cores", pressureAgentUsage(agents[0], byCpu = true))
        // Without a CPU reading yet, memory speaks for it.
        assertEquals("500 MB", pressureAgentUsage(agents[1], byCpu = true))
        assertEquals("3.0 GB", pressureAgentUsage(agents[0], byCpu = false))
    }

    @Test
    fun sizesReadAsTheDesktopWritesThem() {
        assertEquals("512 B", formatBytes(512))
        assertEquals("1.5 KB", formatBytes(1536))
        assertEquals("12 MB", formatBytes(12L * 1024 * 1024))
        assertEquals("4.0 GB", formatBytes(4L * 1024 * 1024 * 1024))
    }

    @Test
    fun aReadingArrivesOnItsOwnAndAReconnectStartsWithout() {
        val config = json("""{"environment":{"label":"Studio"}}""")
        val strained =
            mergeServerConfig(
                config,
                json("""{"version":1,"type":"hostPressureUpdated","payload":{"memory":"severe","disk":"none","cpu":"none","io":"none","diskFreeBytes":null,"heaviestAgents":[]}}"""),
            )!!
        assertEquals("severe", hostPressure(strained)!!.string("memory"))

        val resumed = mergeServerConfig(strained, json("""{"version":1,"type":"snapshotUnchanged","serverTime":"2026-12-20T15:00:00Z"}"""))!!
        assertNull(hostPressure(resumed))
        assertEquals("Studio", resumed.obj("environment").string("label"))
    }
}
