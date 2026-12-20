package com.example.teethree.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun mergeServerConfig(current: JsonObject?, event: JsonObject): JsonObject? =
    when (event.string("type")) {
        "snapshot" -> event.obj("config")
        // The host still has the settings this phone holds: only the clocks moved.
        "snapshotUnchanged" -> current?.let { unchangedServerConfig(it, event) }
        "providerStatuses",
        "settingsUpdated",
        "keybindingsUpdated" -> JsonObject(current.orEmpty() + event.obj("payload"))
        "usageLimitSourcesUpdated" ->
            JsonObject(
                current.orEmpty() + ("usageLimitSources" to event.obj("payload").array("sources"))
            )
        "environmentThemesUpdated" ->
            JsonObject(
                current.orEmpty() + ("environmentThemes" to event.obj("payload").array("themes"))
            )
        // Sent while something on the machine is strained, and again when it eases.
        "hostPressureUpdated" -> JsonObject(current.orEmpty() + ("hostPressure" to event.obj("payload")))
        else -> current
    }

/** The held settings with the check times and clock of a `snapshotUnchanged` reply. */
private fun unchangedServerConfig(config: JsonObject, event: JsonObject): JsonObject {
    val stamps =
        event
            .array("providerCheckStamps")
            .mapNotNull { it as? JsonObject }
            .associateBy { it.string("instanceId") }
    val providers =
        if (stamps.isEmpty()) null
        else
            JsonArray(
                config.array("providers").map { raw ->
                    val provider = raw as? JsonObject ?: return@map raw
                    val stamp = stamps[provider.string("instanceId")] ?: return@map raw
                    JsonObject(
                        provider +
                            buildMap {
                                stamp["checkedAt"]?.let { put("checkedAt", it) }
                                restamp(provider, "usageLimits", stamp["usageLimitsCheckedAt"])
                                    ?.let { put("usageLimits", it) }
                                restamp(
                                        provider,
                                        "versionAdvisory",
                                        stamp["versionAdvisoryCheckedAt"],
                                    )
                                    ?.let { put("versionAdvisory", it) }
                            }
                    )
                }
            )
    // Host pressure arrives on its own after the snapshot, and only while there is some: one held
    // from before the drop may have cleared since.
    return JsonObject(
        (config - "hostPressure") +
            buildMap {
                providers?.let { put("providers", it) }
                event["serverTime"]?.let { put("serverTime", it) }
                event["lastEventLoopStall"]?.let { put("lastEventLoopStall", it) }
            }
    )
}

private fun restamp(provider: JsonObject, key: String, checkedAt: JsonElement?): JsonObject? {
    val section = provider[key] as? JsonObject ?: return null
    if (checkedAt == null) return null
    return JsonObject(section + ("checkedAt" to checkedAt))
}

/**
 * T3 Code's `serverConfigSnapshotDigest` of the settings this phone holds. Sent back on a
 * reconnect, it lets the host answer "unchanged" instead of resending every provider and model;
 * any difference just brings the whole snapshot, as before. Leaves out what changes on every
 * connect or arrives on its own (clocks, themes, usage sources, host pressure, check times).
 */
internal fun serverConfigDigest(config: JsonObject): String {
    val providers =
        config.array("providers").map { raw ->
            val provider = raw as? JsonObject ?: return@map raw
            val kept =
                provider.filterKeys {
                    it !in
                        setOf(
                            "checkedAt",
                            "loadedCatalogDigest",
                            "slashCommands",
                            "skills",
                            "usageLimits",
                            "versionAdvisory",
                        )
                }
            JsonObject(
                kept +
                    buildMap {
                        // A catalog digest stands for the machine's commands and skills.
                        if (provider["catalogDigest"] == null) {
                            provider["slashCommands"]?.let { put("slashCommands", it) }
                            provider["skills"]?.let { put("skills", it) }
                        }
                        // Spread in JavaScript, a null section becomes an empty object.
                        for (key in listOf("usageLimits", "versionAdvisory")) {
                            when (val section = provider[key]) {
                                null -> Unit
                                is JsonObject -> put(key, JsonObject(section - "checkedAt"))
                                else -> put(key, JsonObject(emptyMap()))
                            }
                        }
                    }
            )
        }
    val digested =
        config.filterKeys {
            it !in
                setOf(
                    "serverTime",
                    "lastEventLoopStall",
                    "environmentThemes",
                    "usageLimitSources",
                    "hostPressure",
                )
        } + ("providers" to JsonArray(providers))
    return canonicalJsonDigest(JsonObject(digested))
}

/** T3 Code's `canonicalJsonDigest`: 64-bit FNV-1a over the UTF-16 code units of sorted JSON. */
internal fun canonicalJsonDigest(value: JsonElement): String {
    val canonical = StringBuilder().also { canonicalJson(value, it) }
    var hash = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
    for (char in canonical) {
        val code = char.code
        hash = (hash xor (code and 0xff).toLong()) * 0x100000001b3L
        hash = (hash xor (code ushr 8).toLong()) * 0x100000001b3L
    }
    return hash.toULong().toString(16).padStart(16, '0')
}

private fun canonicalJson(value: JsonElement, out: StringBuilder) {
    when (value) {
        is JsonNull -> out.append("null")
        is JsonPrimitive ->
            if (value.isString) jsString(value.content, out) else out.append(value.content)
        is JsonArray -> {
            out.append('[')
            value.forEachIndexed { index, item ->
                if (index > 0) out.append(',')
                canonicalJson(item, out)
            }
            out.append(']')
        }
        is JsonObject -> {
            out.append('{')
            // JavaScript sorts keys by UTF-16 code units, which is how Kotlin compares strings.
            value.keys.sorted().forEachIndexed { index, key ->
                if (index > 0) out.append(',')
                jsString(key, out)
                out.append(':')
                canonicalJson(value.getValue(key), out)
            }
            out.append('}')
        }
    }
}

/** `JSON.stringify` for a string. */
private fun jsString(value: String, out: StringBuilder) {
    out.append('"')
    var index = 0
    while (index < value.length) {
        val char = value[index]
        when {
            char == '"' -> out.append("\\\"")
            char == '\\' -> out.append("\\\\")
            char == '\b' -> out.append("\\b")
            char == '\u000C' -> out.append("\\f")
            char == '\n' -> out.append("\\n")
            char == '\r' -> out.append("\\r")
            char == '\t' -> out.append("\\t")
            char < ' ' -> out.append("\\u").append(char.code.toString(16).padStart(4, '0'))
            char.isHighSurrogate() &&
                index + 1 < value.length &&
                value[index + 1].isLowSurrogate() -> {
                out.append(char).append(value[index + 1])
                index++
            }
            char.isSurrogate() -> out.append("\\u").append(char.code.toString(16).padStart(4, '0'))
            else -> out.append(char)
        }
        index++
    }
    out.append('"')
}
