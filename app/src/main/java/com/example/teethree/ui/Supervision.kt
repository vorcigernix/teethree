package com.example.teethree.ui

import androidx.compose.runtime.staticCompositionLocalOf

internal enum class SupervisionCommand { Inbox, CatchUp, Next, NewTask, Read }

internal val LocalSupervision = staticCompositionLocalOf<(SupervisionCommand) -> Unit> { {} }

internal fun supervisionCommand(text: String): SupervisionCommand? =
    when (text.trim().lowercase().trimEnd('.', '?', '!')) {
        "open inbox", "what needs my attention" -> SupervisionCommand.Inbox
        "catch me up", "what changed since i left" -> SupervisionCommand.CatchUp
        "next request", "skip this approval" -> SupervisionCommand.Next
        "start a new task" -> SupervisionCommand.NewTask
        "read the latest response" -> SupervisionCommand.Read
        else -> null
    }

internal val LocalProjectCommand = staticCompositionLocalOf<(String) -> Unit> { {} }

internal fun spokenProject(text: String): String? =
    Regex("""switch to (?:the )?(.+?) project[.!?]?""", RegexOption.IGNORE_CASE)
        .matchEntire(text.trim())?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }

internal val taskTemplates = listOf(
    "Review changes" to "Review the current changes for regressions and missing tests. Report findings with file and line references.",
    "Investigate failure" to "Reproduce the failing test, explain the root cause, and propose the smallest fix.",
    "Plan a feature" to "Inspect the existing implementation and propose a step-by-step plan for ",
)
