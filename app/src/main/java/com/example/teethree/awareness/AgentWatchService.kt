package com.example.teethree.awareness

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Keeps the app connected after it leaves the screen while an agent works, so the app itself
 * can say when a conversation needs you, finishes or fails. Its notification is the live card.
 * It holds nothing of its own: [AgentWatch] decides when it runs and what the card says.
 */
class AgentWatchService : Service() {
    private var lastStart = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        val shown = card
        // Started as a foreground service, it has to go foreground even when it is no longer
        // wanted, or Android stops the app.
        try {
            val notification = shown ?: AgentNotifications.watchFallback(this)
            if (Build.VERSION.SDK_INT >= 34)
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            else startForeground(NOTIFICATION_ID, notification)
        } catch (failure: Exception) {
            // Android can refuse a foreground service from the background, or the type.
            Log.w(TAG, "Android refused to keep the connection open", failure)
            requested = false
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (shown == null || !requested) finish()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        // Leave [requested] alone: a stop followed by a start can destroy this instance after the
        // new start is already on its way.
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun finish() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(lastStart)
    }

    companion object {
        internal const val NOTIFICATION_ID = 73002
        private const val TAG = "AgentWatch"

        @Volatile private var card: Notification? = null
        @Volatile private var instance: AgentWatchService? = null
        @Volatile private var requested = false

        /** Starts the watch, or updates the card of one already on. False when Android refuses. */
        internal fun show(context: Context, notification: Notification): Boolean {
            card = notification
            if (requested) {
                if (instance != null) post(context, notification)
                return true
            }
            return try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, AgentWatchService::class.java),
                )
                requested = true
                true
            } catch (failure: IllegalStateException) {
                // ForegroundServiceStartNotAllowedException: the app is too far in the background.
                Log.w(TAG, "Android refused to start the watch", failure)
                false
            } catch (failure: SecurityException) {
                Log.w(TAG, "Android refused to start the watch", failure)
                false
            }
        }

        /** Ends the watch. One still starting ends as soon as it has gone foreground. */
        internal fun stop() {
            card = null
            if (!requested) return
            requested = false
            instance?.finish()
        }

        private fun post(context: Context, notification: Notification) {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
            try {
                context
                    .getSystemService(NotificationManager::class.java)
                    .notify(NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // Permission can be revoked between checking it and posting.
            }
        }
    }
}

/**
 * Follows the agents for the app. It raises the alerts the relay would push, from the app's own
 * connections, while the app runs; and when the app leaves the screen with an agent at work, it
 * starts [AgentWatchService] so the connection stays open until the work is done. Everything
 * here runs on the main thread.
 */
internal class AgentWatch(
    private val app: Context,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val tracker = AgentWatchTracker()
    private val store = AwarenessStore(app)
    /** Runs that ended while the watch was on: the card keeps naming them until it closes. */
    private val ended = mutableListOf<WatchEvent>()
    private var foreground = false
    private var watching = false
    /** Android refused the service; asking again before the app is back on screen won't help. */
    private var refused = false
    private var sentAt = Long.MIN_VALUE / 2
    private var busyAt = 0L
    private var changedAt = 0L
    private var followedState: List<Any?> = emptyList()
    private var cardData: Map<String, String>? = null
    private var cardMode: Boolean? = null
    private var pendingStart: Job? = null
    private var ticker: Job? = null

    fun observe(environments: List<WatchedEnvironment>) {
        val now = clock()
        val events = tracker.update(environments, now, bridgeGaps = watching)
        AgentNotifications.watchedEnvironments =
            environments.filter(WatchedEnvironment::live).mapTo(hashSetOf(), WatchedEnvironment::key)
        val preferences = store.read()
        for (event in events) {
            if (watching && event.change != WatchChange.NeedsYou) {
                ended += event
                if (ended.size > 20) ended.removeAt(0)
            }
            val quiet = event.change == WatchChange.Finished && preferences.onlyWhenNeeded
            if (preferences.notificationsEnabled && !quiet)
                AgentNotifications.alertLocally(
                    app,
                    event.alertId,
                    event.title,
                    event.body,
                    event.thread.path,
                )
        }
        val state = tracker.followed(now).map { Triple(it.id, it.working, it.attention) }
        if (state != followedState || events.isNotEmpty()) {
            followedState = state
            changedAt = now
        }
        evaluate()
    }

    fun setForeground(value: Boolean) {
        foreground = value
        if (value) refused = false
        evaluate()
    }

    /** You just sent something: leaving right away still watches, before the host says it runs. */
    fun noteSend() {
        sentAt = clock()
        evaluate()
    }

    fun close() {
        pendingStart?.cancel()
        pendingStart = null
        stop()
        AgentNotifications.watchedEnvironments = emptySet()
    }

    private fun allowed(preferences: AwarenessPreferences) =
        (preferences.notificationsEnabled || preferences.ongoingEnabled) &&
            NotificationManagerCompat.from(app).areNotificationsEnabled()

    private fun busy(now: Long) = tracker.working(now) || now - sentAt < SEND_GRACE_MS

    private fun evaluate() {
        val now = clock()
        val preferences = store.read()
        if (foreground || !allowed(preferences)) {
            pendingStart?.cancel()
            pendingStart = null
            stop()
            return
        }
        val busy = busy(now)
        if (busy) busyAt = now
        if (!watching) {
            if (busy && !refused && pendingStart == null)
                // A rotation or a fold stops and starts the screen; wait out that blink.
                pendingStart = scope.launch {
                    delay(START_DELAY_MS)
                    pendingStart = null
                    if (!foreground && busy(clock())) start()
                }
            return
        }
        when {
            !busy && now - busyAt >= IDLE_GRACE_MS -> stop()
            now - changedAt >= STUCK_MS -> stop()
            else -> showCard(preferences)
        }
    }

    private fun start() {
        val preferences = store.read()
        if (foreground || !allowed(preferences)) return
        val now = clock()
        watching = true
        busyAt = now
        changedAt = now
        ended.clear()
        cardData = null
        if (!showCard(preferences)) {
            watching = false
            refused = true
            return
        }
        AgentNotifications.localCardShowing = true
        ticker = scope.launch {
            while (isActive) {
                delay(TICK_MS)
                evaluate()
            }
        }
    }

    private fun stop() {
        if (!watching) return
        watching = false
        ticker?.cancel()
        ticker = null
        ended.clear()
        cardData = null
        cardMode = null
        AgentWatchService.stop()
        AgentNotifications.localCardShowing = false
    }

    /** Posts the card when what it says has changed. False when Android refuses the service. */
    private fun showCard(preferences: AwarenessPreferences): Boolean {
        val now = clock()
        val followed = tracker.followed(now)
        val reconnecting = tracker.reconnecting(now)
        val data = watchCardData(followed, ended, reconnecting)
        if (data == cardData && preferences.ongoingEnabled == cardMode) return true
        cardData = data
        cardMode = preferences.ongoingEnabled
        val active = reconnecting || followed.any { it.working || it.attention != null }
        return AgentWatchService.show(
            app,
            AgentNotifications.watchNotification(app, data, active, preferences.ongoingEnabled),
        )
    }

    companion object {
        /** How long after a send the watch waits for the host to say the run started. */
        const val SEND_GRACE_MS = 60_000L
        const val START_DELAY_MS = 1_500L
        /** Nothing works: keep the card a little, in case the agent carries on. */
        const val IDLE_GRACE_MS = 20_000L
        /** Nothing has changed for this long: something is stuck, so stop holding the link. */
        const val STUCK_MS = 2 * 60 * 60_000L
        const val TICK_MS = 15_000L
    }
}
