package com.example.teethree.ui

import androidx.compose.animation.core.animateFloatAsState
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
import com.example.teethree.ui.adaptive.AdaptiveAlertDialog as AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.StrokeCap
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
 * doesn't carry, shows as the group mark in the icon's colour.
 */
@Composable
internal fun GroupGlyph(group: ThreadGroup, size: Dp = 20.dp) {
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
        else -> Icon(Icons.Outlined.Workspaces, null, Modifier.size(size), tint = color ?: MaterialTheme.colorScheme.outline)
    }
}

/**
 * A group's heading in the chat list: tap to fold its chats away or bring them back. Its menu
 * renames the group or breaks it up.
 */
@Composable
internal fun GroupHeadingRow(
    heading: GroupedRow.Heading,
    onToggle: () -> Unit,
    onRename: (() -> Unit)?,
    onUngroup: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val turn by animateFloatAsState(if (heading.collapsed) -90f else 0f, label = "group-fold")
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
            .clickable(onClickLabel = if (heading.collapsed) "Show chats" else "Hide chats", onClick = onToggle)
            .semantics {
                contentDescription = "Group ${heading.group.name}, ${heading.count} chats"
                stateDescription = if (heading.collapsed) "Folded" else "Open"
            }
            .testTag("group-heading")
            .padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GroupGlyph(heading.group)
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                heading.group.name,
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("  ·  ${heading.count}", style = MaterialTheme.typography.titleSmall, color = colors.outline)
        }
        Icon(
            Icons.Outlined.KeyboardArrowDown,
            null,
            Modifier.size(20.dp).rotate(turn),
            tint = colors.onSurfaceVariant,
        )
        if (onRename != null || onUngroup != null)
            Box {
                IconButton(onClick = { menu = true }, Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.MoreHoriz, "Group actions", Modifier.size(20.dp), tint = colors.onSurfaceVariant)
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

/** A chat under a group's heading: set in, with a line in the group's colour down its side. */
@Composable
internal fun GroupMemberFrame(
    group: ThreadGroup?,
    last: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val line = group?.let(::groupColor)?.copy(alpha = .6f) ?: MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier.then(
            if (group == null) Modifier
            else
                Modifier.padding(start = 14.dp).drawBehind {
                    val x = -4.dp.toPx()
                    val end = if (last) size.height - 14.dp.toPx() else size.height
                    drawLine(line, Offset(x, 0f), Offset(x, end), 2.dp.toPx(), cap = StrokeCap.Round)
                }
        )
    ) {
        content()
    }
}

/**
 * Picks the group chats move into: one listed already, or a new one named here. Typing the name
 * of a listed group joins that group rather than making a second of the same name.
 */
@Composable
internal fun GroupPickerDialog(
    groups: List<ThreadGroup>,
    title: String,
    onJoin: (ThreadGroup) -> Unit,
    onDismiss: () -> Unit,
    /** Off when the groups were offered already and only a name is asked for. */
    showGroups: Boolean = true,
) {
    var name by rememberSaveable { mutableStateOf("") }
    val typed = threadGroupName(name)
    fun create() {
        typed?.let { onJoin(threadGroupNamed(it, groups)) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (showGroups) groups.forEach { group ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { onJoin(group) }
                            .testTag("group-choice")
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        GroupGlyph(group)
                        Text(group.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (showGroups && groups.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(
                    "Chats in a group list together, across projects and machines.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                OutlinedTextField(
                    name,
                    { name = it.take(120) },
                    label = { Text("New group") },
                    singleLine = true,
                    keyboardOptions =
                        KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { create() }),
                    modifier = Modifier.fillMaxWidth().testTag("new-group-name"),
                )
            }
        },
        confirmButton = { TextButton(onClick = ::create, enabled = typed != null) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun GroupRenameDialog(group: ThreadGroup, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable(group.id) { mutableStateOf(group.name) }
    val typed = threadGroupName(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename group") },
        text = {
            OutlinedTextField(
                name,
                { name = it.take(120) },
                label = { Text("Group name") },
                singleLine = true,
                keyboardOptions =
                    KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { typed?.let(onRename) }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { typed?.let(onRename) }, enabled = typed != null && typed != group.name) {
                Text("Rename")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun GroupUngroupDialog(group: ThreadGroup, onUngroup: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ungroup ${group.name}?") },
        text = { Text("Its chats stay where they are in the list.") },
        confirmButton = { TextButton(onClick = onUngroup) { Text("Ungroup") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
