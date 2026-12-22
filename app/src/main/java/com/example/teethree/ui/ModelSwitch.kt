package com.example.teethree.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.teethree.data.ModelSelection
import com.example.teethree.data.T3Model
import com.example.teethree.data.T3Provider
import com.example.teethree.data.array
import com.example.teethree.data.providerOptionValue
import com.example.teethree.data.string
import com.example.teethree.data.updateProviderOption
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The ids providers give the option that sets how hard a model thinks, most specific first. */
private val EffortOptionIds = listOf("reasoningEffort", "effort", "reasoning", "variant")

/** The option that sets how hard [model] thinks, if its provider offers one to choose from. */
internal fun effortOption(model: T3Model): JsonObject? {
    val choices = model.optionDescriptors.filterIsInstance<JsonObject>().filter { it.string("type") == "select" }
    return choices.firstOrNull { it.string("role") == "reasoning" }
        ?: EffortOptionIds.firstNotNullOfOrNull { id -> choices.firstOrNull { it.string("id") == id } }
}

/** "High": how hard [model] thinks with [options], as its provider names it, or null when it has no say. */
internal fun effortLabel(model: T3Model, options: JsonArray?): String? {
    val descriptor = effortOption(model) ?: return null
    val value = providerOptionValue(descriptor, options)?.content ?: return null
    return descriptor.array("options").filterIsInstance<JsonObject>()
        .firstOrNull { it.string("id") == value }
        ?.let { it.string("label", value) }
        ?.takeIf { it.isNotBlank() }
}

/**
 * A model's name without its provider's in front: "Opus 4.6", not "Claude Opus 4.6". A name that
 * is only the provider and a version keeps both: "Gemini 3", not "3".
 */
internal fun shortModelName(model: T3Model?, slug: String, provider: T3Provider?): String {
    val name = model?.name?.takeIf { it.isNotBlank() } ?: slug
    val prefix = provider?.displayName?.takeIf { it.isNotBlank() }?.let { "$it " } ?: return name
    return if (
        name.length > prefix.length &&
            name.startsWith(prefix, ignoreCase = true) &&
            name[prefix.length].isLetter()
    )
        name.substring(prefix.length)
    else name
}

/**
 * The model [selection] names, as the switch names it, for every other place that says which model
 * a conversation uses: "GPT-5.5", not its id "gpt-5.5". A model the catalogue lost keeps its id.
 */
internal fun selectedModelName(providers: List<T3Provider>, selection: ModelSelection): String {
    val provider = providers.find { it.instanceId == selection.instanceId }
    return shortModelName(provider?.models?.find { it.slug == selection.model }, selection.model, provider)
}

/** What the switch shows for the model at work: "Codex · high", or just the name. */
internal fun activeModelLabel(provider: T3Provider, selection: ModelSelection): String {
    val model = provider.models.find { it.slug == selection.model }
    val name = shortModelName(model, selection.model, provider)
    val effort = model?.let { effortLabel(it, selection.options) } ?: return name
    return "$name · ${effort.lowercase()}"
}

/**
 * Up to [limit] other models of the conversation's own provider, to switch to with one tap: the
 * ones it used last come first, so the model you just left is there to go back to, then the
 * provider's default, then its catalogue order. A conversation that has started keeps its
 * provider, as on the desktop, so models of other providers are never offered here.
 */
internal fun quickModels(provider: T3Provider, current: String, recent: List<String>, limit: Int = 2): List<T3Model> {
    val bySlug = provider.models.associateBy { it.slug }
    return (recent.mapNotNull(bySlug::get) + provider.models.filter { it.isDefault } + provider.models)
        .distinctBy { it.slug }
        .filter { it.slug != current }
        .take(limit)
}

/** The model a switch to [slug] asks for: a model's own options don't carry over to another. */
internal fun switchedModel(selection: ModelSelection, slug: String): ModelSelection =
    if (slug == selection.model) selection else selection.copy(model = slug, options = null)

/** The models this conversation used before [current] while it has been open here, latest first. */
@Composable
internal fun rememberPreviousModels(threadId: String, current: String): List<String> {
    val previous = remember(threadId) { mutableStateListOf<String>() }
    var last by remember(threadId) { mutableStateOf(current) }
    LaunchedEffect(threadId, current) {
        if (current != last) {
            previous.remove(last)
            previous.add(0, last)
            previous.remove(current)
            last = current
        }
    }
    return previous
}

private val SwitchFill = Color(0xA808071A)
private val SwitchEdge = Color(0x2AFFFFFF)
private val QuickFill = Color(0x6608071A)
private val QuickEdge = Color(0x1AFFFFFF)

/**
 * The model a conversation's next message goes to, and the others it can switch to between turns:
 * the agent keeps its context. The pill opens every model of the provider and how hard the
 * model thinks; the chips beside it switch in one tap and give way when the row runs out of room.
 */
@Composable
internal fun ModelSwitchRow(
    provider: T3Provider,
    selection: ModelSelection,
    recent: List<String>,
    enabled: Boolean,
    onSelect: (ModelSelection) -> Unit,
    onMoreSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    SwitchRow(
        activeModelLabel(provider, selection),
        quickModels(provider, selection.model, recent).map { model ->
            QuickModel(shortModelName(model, model.slug, provider), model.slug) {
                onSelect(switchedModel(selection, model.slug))
            }
        },
        enabled,
        modifier,
    ) { expanded, dismiss -> ModelMenu(expanded, dismiss, listOf(provider), selection, onSelect, onMoreSettings) }
}

/**
 * The model a new task starts with. Nothing runs yet, so any provider's model will do: the chips
 * offer the other providers' defaults (or, with one provider, its other models), and the pill
 * opens every model of every provider.
 */
@Composable
internal fun NewTaskModelSwitch(
    providers: List<T3Provider>,
    selection: ModelSelection,
    enabled: Boolean,
    onSelect: (ModelSelection) -> Unit,
    onMoreSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val provider = providers.find { it.instanceId == selection.instanceId } ?: return
    SwitchRow(
        activeModelLabel(provider, selection),
        newTaskQuickModels(providers, selection).map { (owner, model) ->
            QuickModel(shortModelName(model, model.slug, owner), model.slug) {
                onSelect(ModelSelection(owner.instanceId, model.slug, null))
            }
        },
        enabled,
        modifier,
    ) { expanded, dismiss -> ModelMenu(expanded, dismiss, providers, selection, onSelect, onMoreSettings) }
}

/**
 * Up to [limit] models a new task could start with instead of [selection]: each other provider's
 * default first, then the current provider's own default and catalogue.
 */
internal fun newTaskQuickModels(
    providers: List<T3Provider>,
    selection: ModelSelection,
    limit: Int = 2,
): List<Pair<T3Provider, T3Model>> {
    val others =
        providers.filter { it.instanceId != selection.instanceId }.mapNotNull { other ->
            (other.models.firstOrNull { it.isDefault } ?: other.models.firstOrNull())?.let { other to it }
        }
    val own =
        providers.find { it.instanceId == selection.instanceId }?.let { provider ->
            quickModels(provider, selection.model, emptyList(), limit).map { provider to it }
        }.orEmpty()
    return (others + own).take(limit)
}

private class QuickModel(val name: String, val slug: String, val onClick: () -> Unit)

/** The pill for the model at work, with its menu, and the quick chips that fit beside it. */
@Composable
private fun SwitchRow(
    label: String,
    quick: List<QuickModel>,
    enabled: Boolean,
    modifier: Modifier,
    menu: @Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Layout(
        content = {
            Box {
                val pill = RoundedCornerShape(16.dp)
                Row(
                    Modifier.clip(pill).background(SwitchFill).border(1.dp, SwitchEdge, pill)
                        .clickable(enabled = enabled, onClickLabel = "Switch model", role = Role.Button) { open = true }
                        .semantics(mergeDescendants = true) { contentDescription = "Model $label. Switch model" }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("model-switch"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(14.dp), tint = DockAccent)
                    Text(
                        label,
                        Modifier.weight(1f, fill = false),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = if (enabled) 1f else DisabledAlpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Default.UnfoldMore, null, Modifier.size(15.dp), tint = Color(0xA8FFFFFF))
                }
                // The menu floats over the app, not on the resin: it takes the app's colours.
                OffResin { menu(open) { open = false } }
            }
            quick.forEach { model ->
                val chip = RoundedCornerShape(15.dp)
                Text(
                    model.name,
                    Modifier.clip(chip).background(QuickFill).border(1.dp, QuickEdge, chip)
                        .clickable(enabled = enabled, onClickLabel = "Switch to ${model.name}", role = Role.Button, onClick = model.onClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("model-quick-${model.slug}"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = if (enabled) .72f else .72f * DisabledAlpha),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val gap = 8.dp.roundToPx()
        val chipGap = 6.dp.roundToPx()
        val width = constraints.maxWidth
        // The model at work always shows; the chips take what is left, the first one first.
        val switch = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        var room = width - switch.width - gap
        val chips = mutableListOf<Placeable>()
        for (measurable in measurables.drop(1)) {
            val chip = measurable.measure(Constraints())
            val need = chip.width + if (chips.isEmpty()) 0 else chipGap
            if (need > room) break
            chips += chip
            room -= need
        }
        val height = maxOf(switch.height, chips.maxOfOrNull { it.height } ?: 0)
        layout(width, height) {
            switch.placeRelative(0, (height - switch.height) / 2)
            var x = width
            chips.asReversed().forEach { chip ->
                x -= chip.width
                chip.placeRelative(x, (height - chip.height) / 2)
                x -= chipGap
            }
        }
    }
}

/** Every model of each provider, how hard the current one thinks, and the rest of the settings. */
@Composable
private fun ModelMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    providers: List<T3Provider>,
    selection: ModelSelection,
    onSelect: (ModelSelection) -> Unit,
    onMoreSettings: (() -> Unit)?,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        providers.forEachIndexed { index, provider ->
            if (index > 0) HorizontalDivider()
            MenuHeading(provider.displayName)
            provider.models.forEach { model ->
                val current = provider.instanceId == selection.instanceId && model.slug == selection.model
                DropdownMenuItem(
                    text = { Text(shortModelName(model, model.slug, provider)) },
                    trailingIcon = if (current) ({ Icon(Icons.Default.Check, "Current model") }) else null,
                    onClick = {
                        onDismiss()
                        if (!current)
                            onSelect(
                                if (provider.instanceId == selection.instanceId) switchedModel(selection, model.slug)
                                else ModelSelection(provider.instanceId, model.slug, null)
                            )
                    },
                )
            }
        }
        val model =
            providers.find { it.instanceId == selection.instanceId }?.models?.find { it.slug == selection.model }
        val effort = model?.let(::effortOption)
        if (effort != null) {
            val value = providerOptionValue(effort, selection.options)?.content
            HorizontalDivider()
            MenuHeading(effort.string("label", "Effort"))
            effort.array("options").filterIsInstance<JsonObject>().forEach { option ->
                val id = option.string("id")
                if (id.isEmpty()) return@forEach
                val current = id == value
                DropdownMenuItem(
                    text = { Text(option.string("label", id)) },
                    trailingIcon = if (current) ({ Icon(Icons.Default.Check, "Current") }) else null,
                    onClick = {
                        onDismiss()
                        if (!current)
                            onSelect(selection.copy(options = updateProviderOption(effort, selection.options, JsonPrimitive(id))))
                    },
                )
            }
        }
        if (onMoreSettings != null) {
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("All model settings") },
                leadingIcon = { Icon(Icons.Outlined.Tune, null) },
                onClick = {
                    onDismiss()
                    onMoreSettings()
                },
            )
        }
    }
}

@Composable
private fun MenuHeading(text: String) {
    Text(
        text,
        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
