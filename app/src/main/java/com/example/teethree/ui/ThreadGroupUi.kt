package com.example.teethree.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.teethree.data.GroupedRow
import com.example.teethree.data.ThreadGroup
import com.example.teethree.data.string
import com.example.teethree.data.threadGroupName
import com.example.teethree.data.threadGroupNamed

/** The desktop's project icon colours, which group icons share. */
private val GroupColors =
    mapOf(
        "gray" to 0xFF6B7280,
        "red" to 0xFFEF4444,
        "orange" to 0xFFF97316,
        "amber" to 0xFFF59E0B,
        "yellow" to 0xFFEAB308,
        "lime" to 0xFF84CC16,
        "green" to 0xFF22C55E,
        "emerald" to 0xFF10B981,
        "teal" to 0xFF14B8A6,
        "cyan" to 0xFF06B6D4,
        "sky" to 0xFF0EA5E9,
        "blue" to 0xFF3B82F6,
        "indigo" to 0xFF6366F1,
        "violet" to 0xFF8B5CF6,
        "purple" to 0xFFA855F7,
        "fuchsia" to 0xFFD946EF,
        "pink" to 0xFFEC4899,
        "rose" to 0xFFF43F5E,
    )

internal fun groupColor(group: ThreadGroup): Color? =
    group.icon?.string("color")?.let(GroupColors::get)?.let(::Color)

/**
 * A group's icon. Emoji and letters show as the desktop draws them; a drawn icon, which this app
 * doesn't carry, shows as the group mark in the icon's colour, or in [tint] when it has none.
 */
@Composable
internal fun GroupGlyph(group: ThreadGroup, size: Dp = 20.dp, tint: Color? = null) {
    val icon = group.icon
    val color = groupColor(group)
    when (icon?.string("kind")) {
        "emoji" ->
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                Text(icon.string("emoji"), fontSize = (size.value * .78f).sp, maxLines = 1)
            }
        "monogram" ->
            Box(
                Modifier.size(size).background(color ?: MaterialTheme.colorScheme.outline, RoundedCornerShape(size / 3.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    icon.string("text").take(2),
                    color = Color.White,
                    fontSize = (size.value * .5f).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        else ->
            Icon(
                Icons.Outlined.Workspaces,
                null,
                Modifier.size(size),
                tint = color ?: tint ?: MaterialTheme.colorScheme.outline,
            )
    }
}

/** Where a list item sits in a card that spans several items, as a group's heading and chats do. */
internal enum class CardSegment { Single, Top, Middle, Bottom }

private val GroupCardRadius = 22.dp

private fun CardSegment.shape(radius: Dp = GroupCardRadius) =
    when (this) {
        CardSegment.Single -> RoundedCornerShape(radius)
        CardSegment.Top -> RoundedCornerShape(topStart = radius, topEnd = radius)
        CardSegment.Middle -> RectangleShape
        CardSegment.Bottom -> RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
    }

/**
 * Draws one slice of a card that spans several list items: its fill and hairline edge, with no
 * seam where it meets the next slice. The rounded rectangle runs on past the item's open sides
 * and is clipped there, so only the slice's own corners and sides show.
 */
internal fun Modifier.cardSegment(
    segment: CardSegment,
    fill: Color,
    edge: Color,
    radius: Dp = GroupCardRadius,
): Modifier = drawBehind {
    val r = radius.toPx()
    val overhang = r + 2.dp.toPx()
    val top = if (segment == CardSegment.Single || segment == CardSegment.Top) 0f else -overhang
    val bottom =
        if (segment == CardSegment.Single || segment == CardSegment.Bottom) size.height else size.height + overhang
    val stroke = 1.dp.toPx()
    clipRect {
        drawRoundRect(fill, Offset(0f, top), Size(size.width, bottom - top), CornerRadius(r))
        drawRoundRect(
            edge,
            Offset(stroke / 2, top + stroke / 2),
            Size(size.width - stroke, bottom - top - stroke),
            CornerRadius(r),
            style = Stroke(stroke),
        )
    }
}

/** The ripple bounds of a row at [segment]'s place in a card. */
internal fun Modifier.clipSegment(segment: CardSegment) = clip(segment.shape())

private fun chatsLabel(count: Int) = if (count == 1) "1 chat" else "$count chats"

/**
 * A group's heading in the chat list, at the top of the card its chats list in: tap to fold them
 * away or bring them back. Its menu renames the group or breaks it up. [open] is whether any of
 * its chats list under it, which a folded group still does for the one that's open.
 */
@Composable
internal fun GroupHeadingRow(
    heading: GroupedRow.Heading,
    open: Boolean,
    onToggle: () -> Unit,
    onRename: (() -> Unit)?,
    onUngroup: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val turn by animateFloatAsState(if (heading.collapsed) -90f else 0f, label = "group-fold")
    var menu by remember { mutableStateOf(false) }
    val line = kitLine()
    val segment = if (open) CardSegment.Top else CardSegment.Single
    val tint = groupColor(heading.group) ?: accentInk()
    Row(
        modifier.fillMaxWidth()
            .padding(top = 12.dp)
            .cardSegment(segment, colors.surfaceContainer, line)
            .clipSegment(segment)
            .clickable(onClickLabel = if (heading.collapsed) "Show chats" else "Hide chats", onClick = onToggle)
            .semantics {
                contentDescription = "Group ${heading.group.name}, ${heading.count} chats"
                stateDescription = if (heading.collapsed) "Folded" else "Open"
            }
            .testTag("group-heading")
            .drawBehind {
                if (open)
                    drawLine(line, Offset(0f, size.height - .5f), Offset(size.width, size.height - .5f), 1.dp.toPx())
            }
            .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(tint.copy(alpha = .11f)),
            contentAlignment = Alignment.Center,
        ) {
            GroupGlyph(heading.group, 16.dp, tint)
        }
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                heading.group.name,
                Modifier.weight(1f, fill = false),
                style = kitText(14.5f, FontWeight.SemiBold),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${heading.count}",
                Modifier.clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceContainerHigh)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                style = kitText(11.5f, mono = true),
                color = colors.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Outlined.KeyboardArrowDown,
            null,
            Modifier.size(18.dp).rotate(turn),
            tint = colors.onSurfaceVariant,
        )
        if (onRename != null || onUngroup != null)
            Box {
                IconButton(onClick = { menu = true }, Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.MoreHoriz, "Group actions", Modifier.size(18.dp), tint = colors.outline)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    onRename?.let { rename ->
                        DropdownMenuItem(
                            text = { Text("Rename group") },
                            onClick = {
                                menu = false
                                rename()
                            },
                        )
                    }
                    onUngroup?.let { ungroup ->
                        DropdownMenuItem(
                            text = { Text("Ungroup") },
                            onClick = {
                                menu = false
                                ungroup()
                            },
                        )
                    }
                }
            }
        else Box(Modifier.size(8.dp))
    }
}

/** A chat under a group's heading: a slice of the group's card, the last one closing it. */
@Composable
internal fun GroupMemberFrame(
    group: ThreadGroup?,
    last: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        if (group == null) modifier
        else
            modifier.padding(bottom = if (last) 4.dp else 0.dp)
                .cardSegment(
                    if (last) CardSegment.Bottom else CardSegment.Middle,
                    MaterialTheme.colorScheme.surfaceContainer,
                    kitLine(),
                )
    ) {
        content()
    }
}

/**
 * Picks the group chats move into: one listed already, or a new one named here. Typing the name
 * of a listed group joins that group rather than making a second of the same name. Nothing moves
 * until the button below says where.
 */
@Composable
internal fun GroupPickerSheet(
    groups: List<ThreadGroup>,
    title: String,
    onJoin: (ThreadGroup) -> Unit,
    onDismiss: () -> Unit,
    /** How many chats each group holds, by group id, shown beside its name. */
    counts: Map<String, Int> = emptyMap(),
    /** Off when the groups were offered already and only a name is asked for. */
    showGroups: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    // The first group starts chosen, so adding to it is one tap.
    var picked by rememberSaveable { mutableStateOf(if (showGroups) groups.firstOrNull()?.id else null) }
    var name by rememberSaveable { mutableStateOf("") }
    val typed = threadGroupName(name)
    val target = typed?.let { threadGroupNamed(it, groups) } ?: groups.firstOrNull { it.id == picked }
    val existing = target != null && groups.any { it.id == target.id }
    fun join() {
        target?.let(onJoin)
    }
    val line = kitLine()
    KitSheet(onDismiss = onDismiss, gap = 14.dp) {
        KitSheetTitle(
            title,
            subtitle = if (showGroups) "Grouped chats list together across projects and machines." else null,
        )
        if (showGroups && groups.isNotEmpty())
            KitCard(shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.heightIn(max = 252.dp).verticalScroll(rememberScrollState())) {
                    groups.forEachIndexed { index, group ->
                        val chosen = typed == null && group.id == picked
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    picked = group.id
                                    name = ""
                                }
                                .semantics { selected = chosen }
                                .testTag("group-choice")
                                .drawBehind {
                                    if (index < groups.lastIndex)
                                        drawLine(
                                            line,
                                            Offset(0f, size.height - .5f),
                                            Offset(size.width, size.height - .5f),
                                            1.dp.toPx(),
                                        )
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            GroupGlyph(group, 18.dp, accentInk())
                            Text(
                                group.name,
                                Modifier.weight(1f),
                                style = kitText(14.5f, FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            counts[group.id]?.let {
                                Text(chatsLabel(it), style = kitText(12f), color = colors.outline)
                            }
                            if (chosen)
                                Icon(Icons.Outlined.CheckCircle, "Chosen", Modifier.size(18.dp), tint = accentInk())
                        }
                    }
                }
            }
        KitTextField(
            name,
            { name = it.take(120) },
            placeholder = if (showGroups && groups.isNotEmpty()) "Or create a new group…" else "Group name",
            icon = Icons.Outlined.Add,
            fill = colors.surface,
            clearDescription = "Clear name",
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { join() }),
            modifier = Modifier.testTag("new-group-name"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KitButton("Cancel", onDismiss, Modifier.widthIn(min = 86.dp), height = 48.dp)
            KitButton(
                when {
                    target == null -> if (showGroups) "Add to group" else "Create group"
                    existing -> "Add to ${target.name}"
                    else -> "Create group"
                },
                ::join,
                Modifier.weight(1f).testTag("group-join"),
                style = KitButtonStyle.Primary,
                height = 48.dp,
                enabled = target != null,
            )
        }
    }
}

@Composable
internal fun GroupRenameSheet(group: ThreadGroup, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var name by rememberSaveable(group.id) { mutableStateOf(group.name) }
    val typed = threadGroupName(name)
    val canSave = typed != null && typed != group.name
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    KitSheet(onDismiss = onDismiss) {
        KitSheetTitle("Rename group")
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Group name", style = kitText(12.5f, FontWeight.Medium), color = colors.onSurfaceVariant)
            KitTextField(
                name,
                { name = it.take(120) },
                placeholder = "Group name",
                icon = Icons.Outlined.Workspaces,
                iconTint = groupColor(group) ?: accentInk(),
                fill = colors.surface,
                clearDescription = "Clear name",
                keyboardOptions =
                    KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSave) typed?.let(onRename) }),
                modifier = Modifier.focusRequester(focus),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KitButton("Cancel", onDismiss, Modifier.widthIn(min = 84.dp))
            KitButton(
                "Save name",
                { typed?.let(onRename) },
                Modifier.weight(1f),
                style = KitButtonStyle.Primary,
                enabled = canSave,
            )
        }
    }
}

/** Breaking a group up asks first; [count] is how many chats it holds, when known. */
@Composable
internal fun GroupUngroupSheet(group: ThreadGroup, count: Int?, onUngroup: () -> Unit, onDismiss: () -> Unit) {
    KitSheet(onDismiss = onDismiss, gap = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KitIconBadge(Icons.Outlined.LinkOff, dangerInk(), size = 40.dp, iconSize = 20.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Ungroup ${group.name}?", style = kitText(19f, FontWeight.SemiBold, tracking = -.2f))
                Text(
                    when (count) {
                        null, 0 -> "Its chats stay right where they are in your list."
                        1 -> "Its chat stays right where it is in your list."
                        else -> "All $count chats stay right where they are in your list."
                    },
                    style = kitText(13f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KitButton("Cancel", onDismiss, Modifier.weight(1f))
            KitButton("Ungroup", onUngroup, Modifier.weight(1f), style = KitButtonStyle.Danger)
        }
    }
}
