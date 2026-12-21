package com.example.teethree.ui

import com.example.teethree.awareness.AwarenessPreferences
import com.example.teethree.awareness.SubscriptionUsageSnapshot
import com.example.teethree.awareness.UsageProvider
import com.example.teethree.awareness.UsageWindow
import com.example.teethree.data.IncomingSharedDraft
import com.example.teethree.data.IncomingSharedFile
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class SettingsValuesTest {
    private val now = 1_800_000_000_000L
    private lateinit var locale: Locale

    @Before
    fun englishMonths() {
        locale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun restoreLocale() = Locale.setDefault(locale)

    private fun provider(name: String, vararg left: Int, expiresAt: Long = now + 60_000) =
        UsageProvider(
            name,
            "Subscription remaining",
            left.map { UsageWindow("weekly", "Weekly", it, "Next reset Dec 26, 15:00") },
            if (left.isEmpty()) 0L else expiresAt,
            left.size,
        )

    @Test
    fun theSettingsRowSumsUpEachProvidersTightestLimit() {
        val snapshot =
            SubscriptionUsageSnapshot(now, listOf(provider("Codex", 96, 40), provider("Claude", 96)))
        assertEquals(listOf("Codex" to 40, "Claude" to 96), currentSubscriptionLimits(snapshot, now))
        assertEquals("Codex 40% · Claude 96% remaining", subscriptionUsageSummary(snapshot, now))
    }

    @Test
    fun limitsPastTheirRefreshTimeStayOutOfTheSummary() {
        val snapshot =
            SubscriptionUsageSnapshot(
                now,
                listOf(provider("Codex", 96, expiresAt = now), provider("Claude", 12)),
            )
        assertEquals("Claude 12% remaining", subscriptionUsageSummary(snapshot, now))
        // Nothing current, or a provider with no limits at all: no line rather than a stale one.
        assertNull(subscriptionUsageSummary(SubscriptionUsageSnapshot(now, listOf(provider("Codex"))), now))
        assertNull(subscriptionUsageSummary(SubscriptionUsageSnapshot(), now))
    }

    @Test
    fun notificationsReadOnOnlyWhenAndroidAllowsThemAndSomethingIsTurnedOn() {
        assertEquals("On", notificationsValue(true, AwarenessPreferences()))
        assertEquals("On", notificationsValue(true, AwarenessPreferences(notificationsEnabled = false)))
        assertEquals("Off", notificationsValue(false, AwarenessPreferences()))
        assertEquals(
            "Off",
            notificationsValue(true, AwarenessPreferences(notificationsEnabled = false, ongoingEnabled = false)),
        )
    }

    @Test
    fun theSubtitleNamesTheAddressAndTheLinkInTheHostAvatarsWords() {
        assertEquals("devbox:3773 · connected", settingsSubtitle("devbox:3773", LinkPhase.Online))
        assertEquals("devbox:3773 · can't reach it", settingsSubtitle("devbox:3773", LinkPhase.Unreachable))
        assertEquals("Waiting for approval", linkWords(LinkPhase.AwaitingApproval))
        // Outside the app there is no link to describe; the address alone stays true.
        assertEquals("devbox:3773", settingsSubtitle("devbox:3773", null))
    }

    @Test
    fun theUsageSubtitleSaysWhenLimitsWereChecked() {
        val today = Instant.parse("2026-12-21T18:00:00Z")
        assertEquals(
            "checked 15:32",
            checkedPhrase(Instant.parse("2026-12-21T15:32:00Z"), today, ZoneOffset.UTC),
        )
        assertEquals(
            "checked Dec 20, 09:05",
            checkedPhrase(Instant.parse("2026-12-20T09:05:00Z"), today, ZoneOffset.UTC),
        )
        assertEquals(
            "Studio · checked 15:32",
            usageSubtitle("Studio", Instant.parse("2026-12-21T15:32:00Z"), today, ZoneOffset.UTC),
        )
        assertEquals("Studio", usageSubtitle("Studio", null, today, ZoneOffset.UTC))
    }

    @Test
    fun countsReadAsPlainEnglish() {
        assertEquals("1 account", accountCount(1))
        assertEquals("3 accounts", accountCount(3))
        assertEquals("1 reset credit banked", resetCreditsText(1))
        assertEquals("0 reset credits banked", resetCreditsText(0))
        assertEquals("2 reset credits banked", resetCreditsText(2))
    }

    @Test
    fun aSavedShareSaysWhatCameWithItAndHowLongItHasWaited() {
        val file = IncomingSharedFile("f", "f.bin", "trace.txt", "text/plain", 12)
        val share = IncomingSharedDraft("s", now - 3 * 3_600_000L, "", listOf(file, file), listOf("Too large"))
        assertEquals("2 files · 1 notice · 3 h ago", shareSummary(share, now))
        // Text alone: no "0 files".
        assertEquals("5 m ago", shareSummary(share.copy(createdAt = now - 300_000L, files = emptyList(), warnings = emptyList()), now))
        // A clock that moved backwards shows no age rather than a negative one.
        assertNull(shareSummary(share.copy(createdAt = now + 1, files = emptyList(), warnings = emptyList()), now))
    }
}
