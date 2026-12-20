package com.example.teethree.awareness

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class AwarenessPreferences(
    val notificationsEnabled: Boolean = true,
    val ongoingEnabled: Boolean = true,
    /** Alert only when a thread needs you: approvals, questions and failures, not finished turns. */
    val onlyWhenNeeded: Boolean = false,
)

sealed interface AwarenessRoute {
    /** [prompt] is what a thread link asks to write in it, as the link carried it. */
    data class Thread(val environmentId: String, val threadId: String, val prompt: String? = null) : AwarenessRoute

    data object Usage : AwarenessRoute
}

fun parseAwarenessRoute(value: String): AwarenessRoute? {
    val uri = runCatching { URI(value) }.getOrNull() ?: return null
    if (uri.scheme == "https") return hostedThreadLink(uri)
    if (
        uri.scheme !in setOf("teethree", "t3code-native") ||
            uri.rawQuery != null ||
            uri.rawFragment != null ||
            uri.rawUserInfo != null ||
            uri.port != -1
    )
        return null
    val path = if (uri.host != null) "/${uri.host}${uri.rawPath.orEmpty()}" else uri.rawPath
    if (path == "/settings/usage") return AwarenessRoute.Usage
    return parseThreadPath(path.orEmpty())
}

/** Where T3 Code's copied thread links point; the hosted app hands them to an app that opens them. */
const val HostedAppHost = "app.t3.codes"

/** A thread link copied from T3 Code, if [value] is one. */
fun hostedThreadLink(value: String): AwarenessRoute.Thread? =
    runCatching { URI(value.trim()) }.getOrNull()?.takeIf { it.scheme == "https" }?.let(::hostedThreadLink)

/**
 * https://app.t3.codes/threads/<environment>/<thread>, maybe with a `prompt` to write in the
 * thread. The ids are percent-escaped as the desktop writes them. A link to one of the thread's
 * own pages, such as its files or git view, opens the thread.
 */
internal fun hostedThreadLink(uri: URI): AwarenessRoute.Thread? {
    if (
        uri.host?.lowercase() != HostedAppHost ||
            uri.rawUserInfo != null ||
            (uri.port != -1 && uri.port != 443)
    )
        return null
    val pieces = uri.rawPath?.split('/') ?: return null
    val route = parseThreadPath(pieces.take(4).joinToString("/")) ?: return null
    val prompt =
        uri.rawQuery?.split('&')?.firstNotNullOfOrNull { pair ->
            val parts = pair.split('=', limit = 2)
            if (decodeQuery(parts[0]) == "prompt") decodeQuery(parts.getOrElse(1) { "" }) else null
        }
    return route.copy(prompt = prompt)
}

// A query reads as a form does: a plus is a space.
private fun decodeQuery(value: String): String? =
    runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrNull()

internal fun parseThreadPath(value: String): AwarenessRoute.Thread? {
    if (value.trim() != value || '?' in value || '#' in value) return null
    val pieces = value.split('/')
    if (pieces.size != 4 || pieces[0].isNotEmpty() || pieces[1] != "threads") return null
    val decoded =
        pieces.drop(2).map { raw ->
            runCatching { URLDecoder.decode(raw.replace("+", "%2B"), Charsets.UTF_8.name()) }
                .getOrNull() ?: return null
        }
    if (decoded.any { it.isBlank() || it.any { char -> char.isISOControl() } }) return null
    return AwarenessRoute.Thread(decoded[0], decoded[1])
}

internal fun normalizedThreadPath(value: String?): String? {
    val route = value?.let(::parseThreadPath) ?: return null
    fun encode(part: String) = URLEncoder.encode(part, Charsets.UTF_8.name()).replace("+", "%20")
    return "/threads/${encode(route.environmentId)}/${encode(route.threadId)}"
}

internal fun acceptAgentPush(
    data: Map<String, String>,
    deviceId: String?,
    userId: String?,
    now: Long,
): Boolean {
    val updated = data["updated_at"]?.toLongOrNull() ?: return false
    return data["t3_kind"] == "agent_activity" &&
        !deviceId.isNullOrBlank() &&
        !userId.isNullOrBlank() &&
        data["device_id"] == deviceId &&
        data["user_id"] == userId &&
        updated in (now - 600_000L)..(now + 600_000L)
}

internal fun alertHistory(seen: List<String>, next: String) =
    (seen.filterNot { it == next }.takeLast(63) + next)

fun relayDeviceRegistration(
    deviceId: String,
    label: String,
    apiLevel: Int,
    appVersion: String,
    bundleId: String,
    pushToken: String?,
    preferences: AwarenessPreferences,
    permissionGranted: Boolean,
): JsonObject = buildJsonObject {
    put("deviceId", deviceId)
    put("label", label)
    put("platform", "android")
    put("androidApiLevel", apiLevel)
    put("appVersion", appVersion)
    put("bundleId", bundleId)
    if (!pushToken.isNullOrBlank()) put("pushToken", pushToken)
    put(
        "preferences",
        buildJsonObject {
            put(
                "notificationsEnabled",
                preferences.notificationsEnabled && permissionGranted && !pushToken.isNullOrBlank(),
            )
            put(
                "liveActivitiesEnabled",
                preferences.ongoingEnabled && permissionGranted && !pushToken.isNullOrBlank(),
            )
            put("notifyOnApproval", true)
            put("notifyOnInput", true)
            put("notifyOnCompletion", !preferences.onlyWhenNeeded)
            put("notifyOnFailure", true)
        },
    )
}
