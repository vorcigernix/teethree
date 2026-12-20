package com.example.teethree.data

import java.net.URI
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

/**
 * An agent's request that is answered through a call of its own rather than a runtime response:
 * a secret to store, a report to send, a move to another machine, or a link to one. Each lives in
 * the thread as a turn item and is answered by that item's id.
 */
sealed interface AgentCard {
    val threadId: String
    val itemId: String
}

/** One value a secret card asks for. [key] is the field's name, or "" for a single secret. */
data class SecretField(
    val key: String,
    val label: String,
    val placeholder: String,
    /** Masked while typed, with a toggle to show it. */
    val secret: Boolean,
    /** May be left empty; the answer then leaves it out. */
    val optional: Boolean,
)

data class SecretCard(
    override val threadId: String,
    override val itemId: String,
    val label: String,
    val reason: String,
    /** The http(s) page where the value can be found, if the agent named one. */
    val url: String?,
    /** The agent's shell commands can read the value for a day; otherwise it never sees it. */
    val agentReadable: Boolean,
    val fields: List<SecretField>,
) : AgentCard

data class FeedbackCard(
    override val threadId: String,
    override val itemId: String,
    val kind: String,
    val subject: String,
    val expected: String,
    val actual: String,
    val workaround: String,
    /** The report can carry the conversation's text, not only its outline. */
    val canIncludeConversation: Boolean,
) : AgentCard

data class HandoffCard(
    override val threadId: String,
    override val itemId: String,
    /** The machine the agent suggested; the user picks the one it goes to. */
    val environmentId: String?,
    val label: String?,
    /** The project the agent named there, which holds only for the machine it suggested. */
    val projectId: String?,
    val continuationPrompt: String?,
) : AgentCard

data class LinkCard(
    override val threadId: String,
    override val itemId: String,
    val reason: String,
    /** The address the agent named, if it named one. */
    val url: String?,
    /** The machine the agent named, when it named one without an address. */
    val environmentId: String?,
    val label: String?,
    /** The access the agent suggested; the user's choice is final. */
    val requestedAccess: String?,
) : AgentCard

/** A machine the thread could move to, as the thread's environment sees it. */
data class HandoffOption(
    val environmentId: String,
    val label: String,
    val projectId: String?,
    /** Why it can't take the thread as it is; null when it can. */
    val reason: String?,
    /** It can take the thread once a project there is picked. */
    val projectSelectionRequired: Boolean,
    val projects: List<HandoffProject>,
) {
    val available: Boolean
        get() = reason == null || projectSelectionRequired
}

data class HandoffProject(val id: String, val title: String, val workspaceRoot: String)

/** A machine the environment is already linked to. */
data class LinkedMachine(val environmentId: String, val label: String, val reachable: Boolean)

/** The access levels a link can grant, least first, with what the user sees. */
val LinkAccessLevels =
    listOf(
        "read-only" to "Read only",
        "approval-required" to "Ask before acting",
        "auto-accept-edits" to "Accept edits",
        "auto" to "Auto",
        "full-access" to "Full access",
    )

/** The pending card an item asks for, or null when it isn't one or has been answered. */
internal fun agentCard(threadId: String, item: JsonObject): AgentCard? {
    val id = item.string("id").ifBlank { return null }
    return when (item.string("type")) {
        "secret_request" ->
            if (item.string("secretStatus") != "pending") null
            else
                SecretCard(
                    threadId,
                    id,
                    label = item.string("label"),
                    reason = item.string("reason").trim(),
                    url = item.nullableString("url")?.let(::webPage) ?: reasonLink(item.string("reason")),
                    agentReadable = item.string("delivery") == "file",
                    fields = secretFields(item),
                )
        "feedback_request" ->
            if (item.string("feedbackStatus") != "pending") null
            else
                item.obj("preview").let { preview ->
                    FeedbackCard(
                        threadId,
                        id,
                        kind = preview.string("kind", "other"),
                        subject = preview.string("subject"),
                        expected = preview.string("expected"),
                        actual = preview.string("actual"),
                        workaround = preview.string("workaround"),
                        canIncludeConversation = item["conversationTrace"] is JsonObject,
                    )
                }
        "handoff_request" ->
            if (item.string("handoffStatus") != "pending") null
            else
                HandoffCard(
                    threadId,
                    id,
                    environmentId = item.nullableString("environmentId"),
                    label = item.nullableString("label"),
                    projectId = item.nullableString("projectId"),
                    continuationPrompt = item.nullableString("continuationPrompt"),
                )
        "link_request" ->
            if (item.string("linkStatus") != "pending") null
            else {
                val url = item.nullableString("url")
                LinkCard(
                    threadId,
                    id,
                    reason = item.string("reason").trim(),
                    url = url,
                    // Beside an address these came from an unauthenticated answer there: ignored.
                    environmentId = item.nullableString("environmentId").takeIf { url == null },
                    label = item.nullableString("label").takeIf { url == null },
                    requestedAccess =
                        item.nullableString("requestedAccess")?.takeIf { access ->
                            LinkAccessLevels.any { it.first == access }
                        },
                )
            }
        else -> null
    }
}

private fun secretFields(item: JsonObject): List<SecretField> {
    val fields = item["fields"]
    if (fields !is JsonArray)
        return listOf(
            SecretField(
                key = "",
                label = item.string("label"),
                placeholder = item.nullableString("placeholder") ?: "Paste the secret",
                secret = true,
                optional = false,
            )
        )
    return fields.mapNotNull { raw ->
        val field = runCatching { raw.jsonObject }.getOrNull() ?: return@mapNotNull null
        val name = field.string("name").ifBlank { return@mapNotNull null }
        val optional = field.bool("optional")
        val label = field.string("label").ifBlank { name }
        SecretField(
            key = name,
            label = if (optional) "$label (optional)" else label,
            placeholder = field.string("placeholder"),
            secret = field.bool("secret", true),
            optional = optional,
        )
    }
}

/** The value as an http(s) page with a host, or null for anything else. */
internal fun webPage(value: String): String? =
    runCatching { URI(value.trim()) }
        .getOrNull()
        ?.takeIf { (it.scheme == "https" || it.scheme == "http") && !it.host.isNullOrEmpty() }
        ?.toString()

private val ReasonLink = Regex("""https?://[^\s<>"'`\[\]()]+""")

/** The page a reason points to, when every link in it points to the same one. */
private fun reasonLink(reason: String): String? {
    val links = ReasonLink.findAll(reason).map { it.value.trimEnd('.', ',', ';', ':', '!', '?') }.toList()
    val first = links.firstOrNull() ?: return null
    return if (links.all { it == first }) webPage(first) else null
}

/** What the user answers a secret card with: its values by field key, or null to decline. */
internal fun secretAnswer(card: SecretCard, values: Map<String, String>?): JsonObject =
    buildJsonObject {
        if (values == null) {
            put("type", JsonPrimitive("decline"))
            return@buildJsonObject
        }
        put("type", JsonPrimitive("save"))
        val single = card.fields.singleOrNull()?.takeIf { it.key.isEmpty() }
        if (single != null) {
            val secret = values[""].orEmpty().trim()
            require(secret.isNotEmpty()) { "Enter ${card.label.ifBlank { "the secret" }}." }
            put("secret", JsonPrimitive(secret))
        } else {
            val entries =
                card.fields.mapNotNull { field ->
                    val value = values[field.key].orEmpty().trim()
                    require(value.isNotEmpty() || field.optional) { "Enter ${field.label}." }
                    value.takeIf(String::isNotEmpty)?.let { field.key to it }
                }
            put(
                "values",
                JsonObject(entries.associate { (key, value) -> key to JsonPrimitive(value) }),
            )
        }
    }

internal fun parseHandoffOptions(result: JsonObject): List<HandoffOption> =
    result.array("options").mapNotNull { raw ->
        val option = runCatching { raw.jsonObject }.getOrNull() ?: return@mapNotNull null
        HandoffOption(
            environmentId = option.string("environmentId").ifBlank { return@mapNotNull null },
            label = option.string("label").ifBlank { option.string("environmentId") },
            projectId = option.nullableString("projectId"),
            reason = option.nullableString("reason"),
            projectSelectionRequired = option.bool("projectSelectionRequired"),
            projects =
                option.array("projectChoices").mapNotNull { choice ->
                    val project = runCatching { choice.jsonObject }.getOrNull() ?: return@mapNotNull null
                    HandoffProject(
                        project.string("id").ifBlank { return@mapNotNull null },
                        project.string("title"),
                        project.string("workspaceRoot"),
                    )
                },
        )
    }

internal fun parseLinkedMachines(result: JsonObject): List<LinkedMachine> =
    result.array("links").mapNotNull { raw ->
        val link = runCatching { raw.jsonObject }.getOrNull() ?: return@mapNotNull null
        if (link.string("status") == "expired") return@mapNotNull null
        LinkedMachine(
            environmentId = link.string("environmentId").ifBlank { return@mapNotNull null },
            label = link.string("label").ifBlank { link.string("environmentId") },
            reachable = link.string("status") == "reachable",
        )
    }

/** How the user answers a link card, other than declining it. */
sealed interface LinkAnswer {
    /** A machine the environment is already linked to, as it is. */
    data class Existing(val environmentId: String) : LinkAnswer

    /** A new link, from the machine's address and a pairing code made on it. */
    data class New(val url: String, val pairingCode: String, val access: String) : LinkAnswer
}
