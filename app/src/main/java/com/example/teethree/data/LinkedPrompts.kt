package com.example.teethree.data

/** A prompt carried by a link, as the person opening it will read it. */
data class LinkedPrompt(val text: String, val hiddenCharacters: Int)

/** Prompt links longer than this are refused, as on the desktop. */
internal const val LinkedPromptMaxLength = 8_000

// Hidden characters let a model read instructions the person reviewing the prompt can't see.
private val HiddenCharacters =
    Regex(
        """[\x{0}-\x{8}\x{B}\x{C}\x{E}-\x{1F}\x{7F}-\x{9F}\x{AD}\x{34F}\x{61C}\x{115F}\x{1160}\x{17B4}\x{17B5}""" +
            """\x{180B}-\x{180F}\x{200B}\x{200C}\x{200E}\x{200F}\x{202A}-\x{202E}\x{2060}-\x{206F}\x{3164}""" +
            """\x{FE00}-\x{FE0D}\x{FEFF}\x{FFA0}\x{FFF0}-\x{FFFB}\x{1BCA0}-\x{1BCA3}\x{1D173}-\x{1D17A}""" +
            """\x{E0000}-\x{E0FFF}]"""
    )

// Spaces are Unicode spaces, as JavaScript's \s. Spelled out: Android's regex engine has no (?U)
// and fails to load the class, and its own \s is not the JVM's.
private const val JsSpace = """\t\n\u000B\f\r \u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000\uFEFF"""
private val SlashCommand = Regex("""^/[^$JsSpace/]+(?:[$JsSpace]|$)""")
private val LeadingBlankLines = Regex("""^[$JsSpace]*\n""")

private fun emojiPart(codePoint: Int?) =
    codePoint != null && (codePoint in 0x1F000..0x1FAFF || codePoint in 0x2190..0x2BFF || codePoint == 0xFE0F)

/**
 * The desktop's cleaning of a linked prompt: line breaks made plain, hidden characters dropped
 * and counted. A zero-width joiner stays only inside an emoji.
 */
internal fun sanitizeLinkedPrompt(raw: String): LinkedPrompt {
    var hidden = 0
    val visible =
        raw.replace(Regex("\r\n?|[\u2028\u2029]"), "\n")
            .replace(HiddenCharacters) {
                hidden++
                ""
            }
            .codePoints()
            .toArray()
    val kept = StringBuilder()
    visible.forEachIndexed { index, codePoint ->
        if (codePoint != 0x200D || (emojiPart(visible.getOrNull(index - 1)) && emojiPart(visible.getOrNull(index + 1))))
            kept.appendCodePoint(codePoint)
        else hidden++
    }
    return LinkedPrompt(trimMessageText(kept.toString()), hidden)
}

/** Leading blank lines and trailing space go; a one-line message or a command is trimmed whole. */
internal fun trimMessageText(text: String): String {
    val trimmed = text.replace(LeadingBlankLines, "").trimEnd()
    val body = trimmed.trimStart()
    return if ('\n' in trimmed && !SlashCommand.containsMatchIn(body)) trimmed else body
}

/** What a link's prompt comes to: one to read before sending, nothing, or why it was left out. */
internal sealed interface LinkedPromptResult {
    data class Ready(val prompt: LinkedPrompt) : LinkedPromptResult

    data class Refused(val reason: String) : LinkedPromptResult
}

internal fun readLinkedPrompt(raw: String?): LinkedPromptResult? {
    raw ?: return null
    if (raw.length > LinkedPromptMaxLength) return LinkedPromptResult.Refused("The link's prompt is too long, so it was left out.")
    val prompt = sanitizeLinkedPrompt(raw)
    if (prompt.text.isEmpty())
        return if (prompt.hiddenCharacters > 0)
            LinkedPromptResult.Refused("The link's prompt held only hidden characters, so it was left out.")
        else null
    return LinkedPromptResult.Ready(prompt)
}

/** What to tell the person about a prompt from a link before they send it. */
internal fun linkedPromptNotice(prompt: LinkedPrompt): String =
    if (prompt.hiddenCharacters > 0)
        "This prompt had hidden characters, it may be malicious. They were removed. Read it before you send."
    else "This prompt came from a link. Read it before you send."

/** Fill an empty draft; ask before replacing one that says something else. */
internal enum class LinkedDraftAction {
    Fill,
    Keep,
    Ask,
}

internal fun linkedDraftAction(current: ComposerDraft?, prompt: String): LinkedDraftAction {
    current ?: return LinkedDraftAction.Fill
    // What the draft says, without the references to context it carries.
    val text = composerEditableText(current.text, current.context)
    return when {
        current.attachments.isNotEmpty() -> LinkedDraftAction.Ask
        text.isBlank() -> LinkedDraftAction.Fill
        text == prompt -> LinkedDraftAction.Keep
        else -> LinkedDraftAction.Ask
    }
}
