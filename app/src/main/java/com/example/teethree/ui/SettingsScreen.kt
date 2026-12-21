package com.example.teethree.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.teethree.awareness.AwarenessPreferences
import com.example.teethree.awareness.AwarenessStore
import com.example.teethree.awareness.HostedAppHost
import com.example.teethree.awareness.SubscriptionUsageSnapshot
import com.example.teethree.awareness.SubscriptionWidgetPublisher
import com.example.teethree.data.SavedConnection
import com.example.teethree.localNetworkPermissionGranted
import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog

/**
 * [t3ConnectSignedIn], [usage] and [sharedDraftCount] fill the quiet values on the right of their
 * rows. Without [usage] the row reads the snapshot the home-screen widget shows, which the app
 * keeps in step with the live one.
 */
@Composable
fun SettingsScreen(
    theme: AppTheme,
    onThemeChange: (AppTheme) -> Unit,
    connections: List<SavedConnection>,
    activeConnectionId: String?,
    onConnectionSelect: (SavedConnection) -> Unit,
    onDisconnect: () -> Unit,
    onConnectionDelete: (SavedConnection) -> Unit,
    onAddConnection: () -> Unit,
    onBack: () -> Unit,
    onEnvironmentSettings: () -> Unit = {},
    onNotifications: () -> Unit = {},
    onUsage: () -> Unit = {},
    onT3Connect: () -> Unit = {},
    onCommands: () -> Unit = {},
    onIncomingShares: () -> Unit = {},
    t3ConnectSignedIn: Boolean = false,
    usage: SubscriptionUsageSnapshot? = null,
    sharedDraftCount: Int? = null,
) {
    val context = LocalContext.current
    var deleting by remember { mutableStateOf<SavedConnection?>(null) }
    val active = connections.find { it.id == activeConnectionId }
    val others = connections.filter { it.id != activeConnectionId }
    // The link's clock ticks every second while it is down; only a change of phase redraws here.
    val link = LocalLink.current
    val phase by remember(link) { derivedStateOf { link?.phase } }
    // All three can change in system settings while this screen is away, so read them again on
    // the way back.
    var alerts by remember { mutableStateOf(notificationsValue(context)) }
    var opensLinks by remember { mutableStateOf(opensHostedLinks(context)) }
    var localNetworkNeeded by remember { mutableStateOf(!localNetworkPermissionGranted(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        alerts = notificationsValue(context)
        opensLinks = opensHostedLinks(context)
        localNetworkNeeded = !localNetworkPermissionGranted(context)
    }
    val snapshot = usage ?: remember(context) { SubscriptionWidgetPublisher.cachedSnapshot(context) }
    val usageLine = remember(snapshot) { subscriptionUsageSummary(snapshot, System.currentTimeMillis()) }
    Scaffold(
        topBar = {
            KitTopBar(
                "Settings",
                subtitle = active?.let { settingsSubtitle(hostAddress(it) ?: hostLabel(it), phase) },
                onBack = onBack,
            )
        }
    ) { insets ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                contentPadding =
                    PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = insets.calculateTopPadding() + 4.dp,
                        bottom = insets.calculateBottomPadding() + 20.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // The card hides itself once access is granted; leaving its slot out too keeps
                // the list from opening on an empty gap.
                if (localNetworkNeeded) item { LocalNetworkPermissionCard() }
                if (active != null)
                    item {
                        Section(
                            "Active connection",
                            trailing = { KitLabelAction("+ Add", onAddConnection) },
                        ) {
                            ActiveConnectionCard(
                                active,
                                phase,
                                onDisconnect = onDisconnect,
                                onRemove = { deleting = active },
                            )
                        }
                    }
                if (active == null || others.isNotEmpty())
                    item {
                        Section(
                            if (active == null) "Connections" else "Other connections",
                            trailing =
                                if (active == null) {
                                    { KitLabelAction("+ Add", onAddConnection) }
                                } else null,
                        ) {
                            if (connections.isEmpty()) NoConnectionsCard(onAddConnection)
                            else
                                KitCard {
                                    others.forEachIndexed { index, connection ->
                                        SavedConnectionRow(
                                            connection,
                                            divider = index < others.lastIndex,
                                            onConnect = { onConnectionSelect(connection) },
                                            onRemove = { deleting = connection },
                                        )
                                    }
                                }
                        }
                    }
                item {
                    Section("Appearance") {
                        val themes = listOf(AppTheme.System, AppTheme.Light, AppTheme.Dark)
                        KitSegmented(
                            listOf("System", "Light", "Dark"),
                            selected = themes.indexOf(theme),
                            onSelect = { onThemeChange(themes[it]) },
                        )
                    }
                }
                item {
                    Section("Workspace & account") {
                        KitCard {
                            if (activeConnectionId != null)
                                KitRow(
                                    "Environment settings",
                                    icon = Icons.Outlined.Tune,
                                    subtitle = "Providers and scheduled tasks",
                                    onClick = onEnvironmentSettings,
                                )
                            KitRow(
                                "T3 Connect",
                                icon = Icons.Outlined.Hub,
                                subtitle = "Account and remote environments",
                                value = if (t3ConnectSignedIn) "Signed in" else null,
                                onClick = onT3Connect,
                            )
                            KitRow(
                                "Notifications & widget",
                                icon = Icons.Outlined.Notifications,
                                subtitle = "Agent alerts, ongoing activity, usage",
                                value = alerts,
                                onClick = onNotifications,
                            )
                            KitRow(
                                "Subscription usage",
                                icon = Icons.Outlined.BarChart,
                                subtitle = usageLine,
                                divider = false,
                                onClick = onUsage,
                            )
                        }
                    }
                }
                item {
                    Section("App & shortcuts") {
                        KitCard {
                            KitRow(
                                "Shared drafts",
                                icon = Icons.Outlined.Inbox,
                                subtitle = "Text and files sent from other apps",
                                value = sharedDraftCount?.toString(),
                                monoValue = true,
                                onClick = onIncomingShares,
                            )
                            KitRow(
                                "Commands & shortcuts",
                                icon = Icons.Outlined.Keyboard,
                                // Android keyboards have Ctrl where a Mac has Cmd; both work.
                                subtitle = "Ctrl/Cmd+K commands · Ctrl/Cmd+N new task",
                                onClick = onCommands,
                            )
                            KitRow(
                                "Open T3 Code links",
                                Modifier.testTag("hosted-links"),
                                icon = Icons.Outlined.Link,
                                // Off, the row says how to turn it on: Android only hands these
                                // links over once the person adds the address themselves.
                                subtitle =
                                    if (opensLinks) "Handle $HostedAppHost in teethree"
                                    else
                                        "Thread links from $HostedAppHost open in your browser. " +
                                            "Tap, turn on Open supported links, and add $HostedAppHost.",
                                divider = false,
                                onClick = { openHostedLinkSettings(context) },
                            )
                        }
                    }
                }
            }
        }
    }
    deleting?.let { connection ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Remove connection?") },
            text = {
                Text(
                    "Remove ${connection.baseUrl} from this device? You can pair with it again anytime."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        onConnectionDelete(connection)
                    }
                ) {
                    Text("Remove")
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

/** A section: its small label, then its card. */
@Composable
private fun Section(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KitSectionLabel(title, trailing = trailing)
        content()
    }
}

/** The desktop this phone is talking to: its name, address, the state of the link, and Disconnect. */
@Composable
private fun ActiveConnectionCard(
    connection: SavedConnection,
    phase: LinkPhase?,
    onDisconnect: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint = phase?.let { linkTint(it) } ?: colors.outline
    KitCard {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KitIconBadge(phase?.let(::linkIcon) ?: Icons.Outlined.Cloud, tint, iconSize = 19.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        hostLabel(connection),
                        style = kitText(15f, FontWeight.SemiBold),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        hostAddress(connection) ?: connection.baseUrl,
                        style = kitText(11.5f, mono = true),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                QuietIconButton(Icons.Outlined.DeleteOutline, "Remove ${connection.baseUrl}", onRemove)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (phase != null) KitStatusPill(linkWords(phase), tint)
                Spacer(Modifier.weight(1f))
                KitButton("Disconnect", onDisconnect, height = 28.dp, textSize = 12.5f)
            }
        }
    }
}

@Composable
private fun SavedConnectionRow(
    connection: SavedConnection,
    divider: Boolean,
    onConnect: () -> Unit,
    onRemove: () -> Unit,
) {
    KitRow(
        hostLabel(connection),
        icon = Icons.Outlined.Dns,
        subtitle = hostAddress(connection) ?: connection.baseUrl,
        divider = divider,
        trailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KitButton("Connect", onConnect, height = 28.dp, textSize = 12.5f)
                QuietIconButton(Icons.Outlined.DeleteOutline, "Remove ${connection.baseUrl}", onRemove)
            }
        },
    )
}

@Composable
private fun NoConnectionsCard(onAdd: () -> Unit) {
    KitCard {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "No saved connections",
                    style = kitText(15f, FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "Add a server to access your projects and conversations.",
                    style = kitText(12.5f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            KitButton("Add connection", onAdd, style = KitButtonStyle.Primary, height = 36.dp)
        }
    }
}

/**
 * A small icon action inside a card, sized to the row rather than padding it out; Compose still
 * gives it a full-size touch target.
 */
@Composable
private fun QuietIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
    }
}

/** The link's state in a word or two, as the host avatar describes it. */
internal fun linkWords(phase: LinkPhase): String =
    when (phase) {
        LinkPhase.Online -> "Connected"
        LinkPhase.Connecting -> "Connecting"
        LinkPhase.Syncing -> "Syncing"
        LinkPhase.Unreachable -> "Can't reach it"
        LinkPhase.AwaitingApproval -> "Waiting for approval"
    }

/** Under the title: where the active connection points, and how the link is doing. */
internal fun settingsSubtitle(address: String, phase: LinkPhase?): String =
    if (phase == null) address else "$address · ${linkWords(phase).lowercase()}"

/** Green once live, rose while the host waits for someone to approve this phone, quiet otherwise. */
@Composable
private fun linkTint(phase: LinkPhase): Color =
    when (phase) {
        LinkPhase.Online -> T3Colors.success
        LinkPhase.AwaitingApproval -> attentionInk()
        else -> MaterialTheme.colorScheme.outline
    }

private fun linkIcon(phase: LinkPhase): ImageVector =
    when (phase) {
        LinkPhase.Online,
        LinkPhase.Syncing -> Icons.Outlined.CloudDone
        LinkPhase.Connecting -> Icons.Outlined.CloudSync
        LinkPhase.Unreachable -> Icons.Outlined.CloudOff
        LinkPhase.AwaitingApproval -> Icons.Outlined.PhonelinkLock
    }

/**
 * "On" while the app can reach you: Android lets it post, and agent alerts or the ongoing
 * activity card is turned on.
 */
internal fun notificationsValue(allowed: Boolean, preferences: AwarenessPreferences): String =
    if (allowed && (preferences.notificationsEnabled || preferences.ongoingEnabled)) "On" else "Off"

private fun notificationsValue(context: Context): String =
    notificationsValue(
        NotificationManagerCompat.from(context).areNotificationsEnabled(),
        AwarenessStore(context).read(),
    )

/**
 * Each provider's tightest limit, as its name and the percent left. Providers whose limits are
 * past their refresh time are left out rather than shown with old numbers.
 */
internal fun currentSubscriptionLimits(
    snapshot: SubscriptionUsageSnapshot,
    now: Long,
): List<Pair<String, Int>> =
    snapshot.providers.mapNotNull { provider ->
        if (provider.expiresAt <= now) return@mapNotNull null
        provider.windows.minOfOrNull { it.remaining }?.let { provider.name to it }
    }

/** "Codex 96% · Claude 40% remaining", or null while no limits are current. */
internal fun subscriptionUsageSummary(snapshot: SubscriptionUsageSnapshot, now: Long): String? =
    currentSubscriptionLimits(snapshot, now)
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" · ", postfix = " remaining") { (name, left) -> "$name $left%" }
