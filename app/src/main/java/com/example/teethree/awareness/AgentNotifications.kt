package com.example.teethree.awareness

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.teethree.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class AgentMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        AgentPushTokens.changed(this, token)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        if (remoteMessage.data["t3_kind"] == "agent_activity") {
            AgentNotifications.receive(this, remoteMessage.data)
        } else {
            super.onMessageReceived(remoteMessage)
        }
    }
}

class AgentActivityDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AgentNotifications.dismiss(context)
    }
}

/** Handles data pushes natively so delivery does not depend on a running JS bridge. */
object AgentNotifications {
    private const val STORE = "t3-agent-notifications"
    private const val ACTIVITY_CHANNEL = "agent-activity"
    private const val ALERT_CHANNEL = "agent-alerts"
    private const val WATCH_CHANNEL = "agent-watch"
    private const val LOCAL_GROUP = "t3-agent-local"
    private const val ACTIVITY_TAG = "t3-agent-activity"
    private const val ALERT_TAG = "t3-agent-alert"
    private const val ACTIVITY_ID = 73001
    private const val RUNNING_LIFETIME_MS = 2 * 60 * 60 * 1000L
    private const val MAX_LIFETIME_MS = 24 * 60 * 60 * 1000L

    @Synchronized
    fun configure(
        context: Context,
        deviceId: String,
        userId: String,
        scheme: String,
        ongoingEnabled: Boolean,
        alertsEnabled: Boolean = true,
    ) {
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        // Preserve cards and replay history on cold starts for the same durable account.
        if (
            prefs.getString("userId", null) != userId ||
                prefs.getString("deviceId", null) != deviceId
        ) {
            clear(context)
        }
        val wasEnabled = prefs.getBoolean("ongoing", false)
        prefs
            .edit()
            .putString(
                "deviceId",
                deviceId,
            )
            .putString("userId", userId)
            .putString("scheme", scheme)
            .putBoolean("enabled", true)
            .putBoolean("ongoing", ongoingEnabled)
            .putBoolean("alerts", alertsEnabled)
            .apply()
        if (ongoingEnabled && !wasEnabled) prefs.edit().putBoolean("dismissed", false).apply()
        if (!ongoingEnabled) cancelActivity(context)
        channels(context)
    }

    @Synchronized
    fun clear(context: Context) {
        cancelActivity(context)
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit().clear().apply()
        val manager = manager(context)
        manager.activeNotifications
            .filter {
                it.tag == ACTIVITY_TAG ||
                    it.tag == ALERT_TAG ||
                    it.tag?.startsWith("$ALERT_TAG-summary:") == true
            }
            .forEach { manager.cancel(it.tag, it.id) }
    }

    @Volatile private var threadOnScreen: String? = null
    @Volatile private var appForeground: Boolean = false

    fun setAppForeground(foreground: Boolean) {
        appForeground = foreground
    }

    fun setThreadOnScreen(path: String?) {
        threadOnScreen = normalizedThreadPath(path)
    }

    @Synchronized
    fun dismiss(context: Context) {
        context
            .getSharedPreferences(
                STORE,
                Context.MODE_PRIVATE,
            )
            .edit()
            .putBoolean("dismissed", true)
            .apply()
        cancelActivity(context)
    }

    @Synchronized
    fun receive(context: Context, data: Map<String, String>) {
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val updatedAt = data["updated_at"]?.toLongOrNull() ?: return
        val registered =
            prefs.getBoolean("enabled", false) &&
                acceptAgentPush(
                    data,
                    prefs.getString("deviceId", null),
                    prefs.getString("userId", null),
                    System.currentTimeMillis(),
                )
        if (registered && NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            channels(context)
            val scheme = prefs.getString("scheme", "t3code") ?: "t3code"
            // A machine the app follows live already raised this alert itself, and its own card
            // stands in for the relay's while a watch is on.
            val followed =
                data["alert_path"]?.let(::parseThreadPath)?.environmentId in watchedEnvironments
            if (prefs.getBoolean("alerts", true) && !followed)
                showAlert(context, prefs, scheme, data)
            if (!localCardShowing) updateActivity(context, prefs, scheme, data, updatedAt)
        }
    }

    /** Machines whose conversations the app follows over its own live connection. */
    @Volatile internal var watchedEnvironments: Set<String> = emptySet()

    /** The watch service shows its own live card. */
    @Volatile internal var localCardShowing: Boolean = false

    /**
     * An alert the app raises from its own connection, by the rules a pushed one follows: never
     * for the conversation on screen, and never twice for the same change.
     */
    @Synchronized
    internal fun alertLocally(
        context: Context,
        id: String,
        title: String,
        body: String,
        path: String?,
    ) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        channels(context)
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val data = buildMap {
            put("alert_id", id)
            put("alert_title", title)
            put("alert_body", body)
            put("alert_group", LOCAL_GROUP)
            if (path != null) put("alert_path", path)
        }
        showAlert(context, prefs, "teethree", data)
    }

    /**
     * The watch service's notification. With the ongoing card on, it is that card, promoted to a
     * Live Update while an agent works; with it off, a quiet line Android still requires.
     */
    internal fun watchNotification(
        context: Context,
        data: Map<String, String>,
        active: Boolean,
        card: Boolean,
    ): Notification {
        channels(context)
        val presentation = ActivityPresentation(data, active)
        val open = contentIntent(context, "teethree", data["activity_path"], AgentWatchService.NOTIFICATION_ID)
        val builder =
            base(context, if (card) ACTIVITY_CHANNEL else WATCH_CHANNEL)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                // Live Updates must remain uncolorized to qualify for promotion.
                .setColorized(false)
                .setContentIntent(open)
        if (card) builder.setRequestPromotedOngoing(active).setShortCriticalText(presentation.chip)
        presentation.applyTo(builder, context)
        val action = presentation.action
        if (card && action != null && open != null) builder.addAction(0, action, open)
        return builder.build()
    }

    /** What the watch service shows when it has to go foreground only to stop. */
    internal fun watchFallback(context: Context): Notification {
        channels(context)
        return base(context, WATCH_CHANNEL)
            .setContentTitle("Agent activity")
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun showAlert(
        context: Context,
        prefs: SharedPreferences,
        scheme: String,
        data: Map<String, String>,
    ) {
        // Queue retries carry the same alert id. Keep a bounded history even when
        // notification A is retried after notification B has already arrived.
        val alertId = data["alert_id"]
        val seen =
            prefs.getString("seenAlertsOrdered", null)?.split('\n')
                ?: prefs.getStringSet("seenAlerts", emptySet()).orEmpty().toList()
        if (alertId != null && alertId !in seen) {
            // Consume suppressed alerts so retries cannot resurface them later.
            val resumed = appForeground
            val visibleThread = threadOnScreen
            val onScreen =
                resumed &&
                    visibleThread != null &&
                    normalizedThreadPath(data["alert_path"]) == visibleThread
            if (!onScreen) {
                postAlert(context, scheme, data, alertId)
            }
            prefs
                .edit()
                .remove("seenAlerts")
                .putString(
                    "seenAlertsOrdered",
                    alertHistory(seen, alertId).joinToString("\n"),
                )
                .apply()
        }
    }

    private fun postAlert(
        context: Context,
        scheme: String,
        data: Map<String, String>,
        alertId: String,
    ) {
        val title = data["alert_title"].orEmpty().take(120)
        // Grouped alerts list up to five 120-character thread titles.
        val body = data["alert_body"].orEmpty().take(608)
        val id = alertId.hashCode()
        val group = data["alert_group"]?.takeIf { it.isNotBlank() } ?: ALERT_TAG
        val notification =
            base(context, ALERT_CHANNEL)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setGroup(group)
                .setContentIntent(contentIntent(context, scheme, data["alert_path"], id))
                .build()
        notify(context, ALERT_TAG, id, notification)
        val children =
            manager(context).activeNotifications.filter {
                it.tag == ALERT_TAG && it.notification.group == group
            }
        if (children.size > 1) {
            val style = NotificationCompat.InboxStyle()
            children.forEach {
                style.addLine(
                    it.notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)
                )
            }
            val summary =
                base(context, ALERT_CHANNEL)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(style)
                    .setGroup(group)
                    .setGroupSummary(true)
                    .setSilent(true)
                    .setAutoCancel(true)
                    .setContentIntent(contentIntent(context, scheme, data["alert_path"], 0))
                    .build()
            notify(context, "$ALERT_TAG-summary:$group", 0, summary)
        }
    }

    private fun updateActivity(
        context: Context,
        prefs: SharedPreferences,
        scheme: String,
        data: Map<String, String>,
        updatedAt: Long,
    ) {
        if (updatedAt < prefs.getLong("lastUpdate", 0)) return
        prefs.edit().putLong("lastUpdate", updatedAt).apply()
        val active = data["active"] == "true"
        // Use absolute state expiry: a replay must not extend a finished card or
        // make an abandoned host look active indefinitely. Older relays omit it.
        val expiresAt =
            data["activity_expires_at"]?.toLongOrNull()
                ?: if (active) updatedAt + RUNNING_LIFETIME_MS else 0L
        val remainingMs = (expiresAt - System.currentTimeMillis()).coerceAtMost(MAX_LIFETIME_MS)
        val wasActive = prefs.getBoolean("lastActive", false)
        prefs.edit().putBoolean("lastActive", active).apply()
        if (remainingMs <= 0 || !prefs.getBoolean("ongoing", false)) {
            cancelActivity(context)
            prefs.edit().putBoolean("dismissed", false).apply()
            return
        }
        // Dismissing a run includes its finished card. A new run, or toggling
        // activity off/on, arms it again; terminal replays stay dismissed.
        if (active && !wasActive) prefs.edit().putBoolean("dismissed", false).apply()
        if (!prefs.getBoolean("dismissed", false)) {
            showActivity(context, scheme, data, active, remainingMs)
        }
    }

    private fun showActivity(
        context: Context,
        scheme: String,
        data: Map<String, String>,
        active: Boolean,
        remainingMs: Long,
    ) {
        val dismissIntent =
            PendingIntent.getBroadcast(
                context,
                ACTIVITY_ID,
                Intent(context, AgentActivityDismissReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val presentation = ActivityPresentation(data, active)
        val openThread = contentIntent(context, scheme, data["activity_path"], ACTIVITY_ID)
        val builder =
            base(context, ACTIVITY_CHANNEL)
                .setOngoing(active)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setTimeoutAfter(remainingMs)
                // Live Updates must remain uncolorized to qualify for promotion.
                .setColorized(false)
                .setRequestPromotedOngoing(active)
                .setShortCriticalText(presentation.chip)
                .setContentIntent(openThread)
                .setDeleteIntent(dismissIntent)
        presentation.applyTo(builder, context)
        val action = presentation.action
        if (action != null) {
            if (openThread != null) builder.addAction(0, action, openThread)
            builder.addAction(0, "Dismiss", dismissIntent)
        }
        notify(context, ACTIVITY_TAG, ACTIVITY_ID, builder.build())
    }

    private fun cancelActivity(context: Context) {
        manager(context).cancel(ACTIVITY_TAG, ACTIVITY_ID)
    }

    private fun manager(context: Context) =
        context.getSystemService(NotificationManager::class.java)

    private fun notify(context: Context, tag: String, id: Int, notification: Notification) {
        if (
            Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
        )
            return
        try {
            manager(context).notify(tag, id, notification)
        } catch (_: SecurityException) {
            // Permission can be revoked between checking it and posting.
        }
    }

    private fun channels(context: Context) {
        manager(context)
            .createNotificationChannels(
                listOf(
                    NotificationChannel(
                        ALERT_CHANNEL,
                        "Agent alerts",
                        NotificationManager.IMPORTANCE_HIGH,
                    ),
                    NotificationChannel(
                        ACTIVITY_CHANNEL,
                        "Ongoing agent activity",
                        NotificationManager.IMPORTANCE_LOW,
                    ),
                    // Android needs a notification while the app stays connected for you; with
                    // the ongoing card off, this quiet one is it.
                    NotificationChannel(
                        WATCH_CHANNEL,
                        "Staying connected",
                        NotificationManager.IMPORTANCE_MIN,
                    ),
                )
            )
    }

    private fun base(context: Context, channel: String): NotificationCompat.Builder {
        val icon =
            context.resources.getIdentifier("notification_icon", "drawable", context.packageName)
        return NotificationCompat.Builder(context, channel)
            .setPriority(
                if (channel == ALERT_CHANNEL) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_LOW
                }
            )
            .setDefaults(if (channel == ALERT_CHANNEL) Notification.DEFAULT_ALL else 0)
            .setSmallIcon(if (icon != 0) icon else android.R.drawable.ic_dialog_info)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setShowWhen(false)
    }

    private fun contentIntent(
        context: Context,
        scheme: String,
        path: String?,
        id: Int,
    ): PendingIntent? {
        val route = normalizedThreadPath(path)
        val intent =
            context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        // Without a conversation to open, just bring the app forward: a bare teethree:// link
        // would read as a pairing link.
        if (route != null) intent.setAction(Intent.ACTION_VIEW).setData(Uri.parse("$scheme:/$route"))
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
