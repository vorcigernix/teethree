package com.example.teethree.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.teethree.awareness.AgentPushTokens
import com.example.teethree.awareness.AwarenessPreferences
import com.example.teethree.awareness.AwarenessStore
import com.example.teethree.awareness.SubscriptionUsageSnapshot
import com.example.teethree.awareness.SubscriptionUsageWidget
import com.example.teethree.awareness.SubscriptionWidgetPublisher
import com.example.teethree.awareness.UsageProvider
import com.example.teethree.awareness.inkDriver
import java.time.Instant
import java.time.ZoneId

/**
 * [usage] fills the widget card's preview. Without it the card reads the snapshot the widget
 * itself shows, which the app keeps in step with the live one.
 */
@Composable
fun AwarenessSettingsScreen(
    onBack: () -> Unit,
    onPreferencesChanged: () -> Unit,
    registrationStatus: String? = null,
    usage: SubscriptionUsageSnapshot? = null,
) {
    val context = LocalContext.current
    val store = remember(context) { AwarenessStore(context) }
    var preferences by remember { mutableStateOf(store.read()) }
    var permission by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    val configured = remember(context) { AgentPushTokens.configured(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME)
                permission = NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val requestPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            permission = NotificationManagerCompat.from(context).areNotificationsEnabled()
            onPreferencesChanged()
        }
    fun openSystemSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
    }
    fun update(next: AwarenessPreferences) {
        preferences = next
        store.save(next)
        onPreferencesChanged()
    }
    val snapshot = usage ?: remember(context) { SubscriptionWidgetPublisher.cachedSnapshot(context) }
    val preview = remember(snapshot) { currentSubscriptionLimits(snapshot, System.currentTimeMillis()) }
    Scaffold(topBar = { KitTopBar("Notifications & widgets", onBack = onBack) }) { insets ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(screenPadding(insets)),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (!permission)
                    AlertsOffCard(
                        // Before Android 13 there is nothing to ask for: notifications are
                        // turned back on in system settings, so that is what Allow opens.
                        onAllow =
                            if (Build.VERSION.SDK_INT >= 33) {
                                { requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                            } else ::openSystemSettings,
                        onSystem = if (Build.VERSION.SDK_INT >= 33) ::openSystemSettings else null,
                    )
                Section("Alert preferences") {
                    KitCard {
                        SwitchRow(
                            "Agent alerts",
                            if (preferences.onlyWhenNeeded) "Approvals, questions and failures."
                            else "Approvals, questions, completed work and failures.",
                            checked = preferences.notificationsEnabled,
                            onChange = { update(preferences.copy(notificationsEnabled = it)) },
                        )
                        SwitchRow(
                            "Only when a thread needs you",
                            "Keep finished turns quiet unless action is needed.",
                            checked = preferences.onlyWhenNeeded,
                            onChange = { update(preferences.copy(onlyWhenNeeded = it)) },
                            enabled = preferences.notificationsEnabled,
                        )
                        SwitchRow(
                            "Ongoing agent activity",
                            "A live card while an agent works, with an Open action.",
                            checked = preferences.ongoingEnabled,
                            onChange = { update(preferences.copy(ongoingEnabled = it)) },
                            divider = permission,
                        )
                        // While notifications are off the card above offers System instead.
                        if (permission)
                            KitRow(
                                "Android notification settings",
                                divider = false,
                                chevron = false,
                                onClick = ::openSystemSettings,
                                trailing = {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.OpenInNew,
                                        null,
                                        Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.outline,
                                    )
                                },
                            )
                    }
                }
                Note(
                    "While an agent works on the machine you're connected to, Teethree stays " +
                        "connected after you leave the app, so alerts reach you in the background. " +
                        if (!configured)
                            "Alerts with the app closed need T3 Connect and Firebase config in this build."
                        else
                            registrationStatus
                                ?: "Sign into T3 Connect to get alerts with the app closed too."
                )
                Section("Home-screen widget") {
                    KitCard {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "Subscription usage widget",
                                    style = kitText(15f, FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    "Refreshes each provider's limits while connected.",
                                    style = kitText(12.5f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (preview.isNotEmpty())
                                WidgetPreview(
                                    // Three side by side is as many as stay readable here.
                                    preview.take(3),
                                    snapshot.providers.associate { it.name to it.inkDriver },
                                )
                            val manager = remember(context) { AppWidgetManager.getInstance(context) }
                            if (manager.isRequestPinAppWidgetSupported)
                                KitButton(
                                    "Add subscription widget",
                                    {
                                        manager.requestPinAppWidget(
                                            ComponentName(context, SubscriptionUsageWidget::class.java),
                                            null,
                                            null,
                                        )
                                    },
                                    Modifier.fillMaxWidth(),
                                    icon = Icons.Default.Add,
                                    height = 42.dp,
                                    textSize = 13.5f,
                                )
                            else
                                Text(
                                    "Add Subscription Usage from your home screen’s widget picker.",
                                    style = kitText(12.5f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SubscriptionUsageScreen(
    snapshot: SubscriptionUsageSnapshot,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onDetails: (() -> Unit)? = null,
) {
    val now = System.currentTimeMillis()
    Scaffold(
        topBar = {
            KitTopBar(
                "Subscription usage",
                subtitle =
                    snapshot.checkedAt.takeIf { it > 0 }?.let {
                        checkedPhrase(Instant.ofEpochMilli(it), Instant.ofEpochMilli(now), ZoneId.systemDefault())
                            .replaceFirstChar { c -> c.uppercase() }
                    },
                onBack = onBack,
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            Icons.Outlined.Refresh,
                            "Refresh limits",
                            Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        }
    ) { insets ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(screenPadding(insets)),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (snapshot.providers.isEmpty())
                    Note("Connect to an environment whose providers report limits to see them here.")
                else
                    Section("Subscription remaining", gap = 10.dp) {
                        snapshot.providers.forEach { ProviderLimitsCard(it, now) }
                    }
                onDetails?.let { open ->
                    KitCard {
                        KitRow(
                            "Cost, tokens, and usage history",
                            icon = Icons.Outlined.BarChart,
                            divider = false,
                            onClick = open,
                        )
                    }
                }
            }
        }
    }
}

/** One provider from the widget's snapshot: its name, then a meter for each of its limits. */
@Composable
private fun ProviderLimitsCard(provider: UsageProvider, now: Long) {
    val driver = provider.inkDriver
    val stale = provider.expiresAt <= now && provider.windows.isNotEmpty()
    KitCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KitIconBadge(usageProviderIcon(driver), usageProviderInk(driver), size = 32.dp, iconSize = 15.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        provider.name,
                        style = kitText(15.5f, FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        if (stale) "Open a connected environment and refresh to update these limits."
                        else provider.detail,
                        style = kitText(12f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!stale)
                provider.windows.forEach { window ->
                    UsageMeterRow(
                        window.label,
                        window.remaining,
                        usageMeterInk(driver, window.remaining),
                        window.reset,
                    )
                }
        }
    }
}

/** The widget in miniature: the mark, then each provider's tightest limit as a thin meter. */
@Composable
private fun WidgetPreview(limits: List<Pair<String, Int>>, drivers: Map<String, String>) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, kitLine(), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AgentMark(20.dp)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            limits.forEach { (name, remaining) ->
                val ink = usageMeterInk(drivers[name].orEmpty(), remaining)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            name,
                            Modifier.weight(1f),
                            style = kitText(11.5f, FontWeight.Medium),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text("$remaining%", style = kitText(11.5f, mono = true), color = colors.onSurface)
                    }
                    AuroProgressLine(
                        Modifier.fillMaxWidth(),
                        progress = { remaining / 100f },
                        height = 4.dp,
                        colors = listOf(ink, ink),
                    )
                }
            }
        }
    }
}

/** Rose resin, as a request waiting on you wears: the one thing on this screen to fix. */
private val AlertsResin = Auro.Rose.copy(phase = 17.5f)

/**
 * Shown only while Android blocks the app's notifications. It holds still: moving light is kept
 * for what an agent is doing right now.
 */
@Composable
private fun AlertsOffCard(onAllow: () -> Unit, onSystem: (() -> Unit)?) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier.fillMaxWidth()
            .auroFlow(AlertsResin, cornerRadius = 26.dp, shadowAlpha = .33f, shadowBlur = 24.dp, shadowOffset = 10.dp)
            .border(1.dp, Color(0x34FF7BA8), shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(36.dp).background(ResinInk.copy(alpha = .66f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                // Resin is dark in both themes, so the rose keeps its dark-theme tint.
                Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(18.dp), tint = Color(0xFFFF8DB2))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Turn on agent alerts", style = kitText(16f, FontWeight.SemiBold), color = Color.White)
                Text(
                    "Get pinged for approvals and finished turns",
                    style = kitText(12.5f),
                    color = Color.White.copy(alpha = .78f),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ResinButton("Allow notifications", onAllow, Modifier.weight(1f), primary = true)
            if (onSystem != null) ResinButton("System", onSystem)
        }
    }
}

/** A pill on resin: white for the thing to do, smoked glass for the way around it. */
@Composable
private fun ResinButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.height(44.dp)
            .clip(shape)
            .background(if (primary) Color.White else ResinInk.copy(alpha = .66f))
            .then(if (primary) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = .14f), shape))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = if (primary) kitText(14f, FontWeight.SemiBold) else kitText(13.5f, FontWeight.Medium),
            color = if (primary) ResinInk else Color.White,
            maxLines = 1,
        )
    }
}

/** A preference in a card: what it does on the left, the design's switch on the right. */
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    divider: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val line = kitLine()
    Row(
        Modifier.fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .drawBehind {
                if (divider)
                    drawLine(line, Offset(0f, size.height - .5f), Offset(size.width, size.height - .5f), 1.dp.toPx())
            }
            .alpha(if (enabled) 1f else DisabledAlpha)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = kitText(15f, FontWeight.Medium), color = colors.onSurface)
            val style = kitText(12.5f)
            Text(subtitle, style = style.copy(lineHeight = style.fontSize * 1.35f), color = colors.onSurfaceVariant)
        }
        DesignSwitch(checked)
    }
}

/**
 * The design's switch, smaller than Material's: a light track with a dark knob when on, a raised
 * dark track with a grey knob when off. The row around it does the toggling.
 */
@Composable
private fun DesignSwitch(checked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(13.dp)
    val millis = if (rememberReducedMotion()) 0 else 160
    val bias by animateFloatAsState(if (checked) 1f else -1f, tween(millis), label = "knob")
    val track by animateColorAsState(
        if (checked) colors.onSurface else colors.surfaceContainerHigh,
        tween(millis),
        label = "track",
    )
    val knob by animateColorAsState(
        if (checked) colors.surface else colors.onSurfaceVariant,
        tween(millis),
        label = "knob-color",
    )
    Box(
        Modifier.size(44.dp, 26.dp)
            .clip(shape)
            .background(track)
            .border(1.dp, if (checked) Color.Transparent else kitLine(), shape)
            .padding(3.dp),
        contentAlignment = BiasAlignment(bias, 0f),
    ) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(knob))
    }
}

/** A section: its small label, then its cards. */
@Composable
private fun Section(
    title: String,
    gap: Dp = 8.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        KitSectionLabel(title)
        content()
    }
}

/** A quiet card for a note that sits between sections. */
@Composable
private fun Note(text: String) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .53f))
            .border(1.dp, kitLine(), shape)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Info, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.outline)
        val style = kitText(12f)
        Text(
            text,
            style = style.copy(lineHeight = style.fontSize * 1.35f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The design's body padding, inside the bars. */
private fun screenPadding(insets: PaddingValues) =
    PaddingValues(
        start = 20.dp,
        end = 20.dp,
        top = insets.calculateTopPadding() + 4.dp,
        bottom = insets.calculateBottomPadding() + 20.dp,
    )

