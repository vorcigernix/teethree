package com.example.teethree.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * The pieces the settings-style screens and the floating sheets share, from the design
 * (teethree.pen): near-black surfaces split by hairlines, cards of rows, pill buttons, and sheets
 * that float above the bottom edge. Neutrals come from the theme, so light mode follows; the few
 * accents keep the design's hue on the dark framework and darken on the light one.
 */

@Composable
internal fun darkFramework() = MaterialTheme.colorScheme.surface.luminance() < .5f

/** Hairline around cards and between rows: white at 8% on the dark framework. */
@Composable
internal fun kitLine(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f)

/** Links, counts that lead somewhere, and what is selected: cyan. */
@Composable
internal fun accentInk(): Color = if (darkFramework()) Energy.CyanInk else Color(0xFF0B7285)

/** Running: violet. */
@Composable
internal fun runningInk(): Color = if (darkFramework()) Energy.VioletInk else Color(0xFF5646D0)

/** Stopping, failing, removing: rose. */
@Composable
internal fun dangerInk(): Color = if (darkFramework()) Color(0xFFFF8DB2) else Color(0xFFC2255C)

/** The fill behind a floating sheet, a step above the screen. */
@Composable
internal fun kitSheetFill(): Color =
    lerp(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.colorScheme.surfaceContainer, .5f)

/** A design text size, scaled with the app's text size setting as the theme's styles are. */
@Composable
internal fun kitText(
    size: Float,
    weight: FontWeight = FontWeight.Normal,
    mono: Boolean = false,
    tracking: Float = 0f,
): TextStyle {
    val scale = LocalClientAppearance.current.textScale
    return TextStyle(
        fontFamily = if (mono) T3MonoFontFamily else T3UiFontFamily,
        fontSize = (size * scale).sp,
        fontWeight = weight,
        letterSpacing = tracking.sp,
    )
}

internal val KitCardShape = RoundedCornerShape(22.dp)

/** A screen's bar: back, a title with an optional line under it, and actions on the right. */
@Composable
internal fun KitTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    navigationIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    navigationDescription: String = "Back",
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = 54.dp)
            .padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null)
            IconButton(onClick = onBack) { Icon(navigationIcon, navigationDescription) }
        else Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = kitText(18f, FontWeight.Medium, tracking = -.2f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null)
                Text(
                    subtitle,
                    style = kitText(12f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
        }
        actions()
    }
}

/** The small heading over a group, with an optional count or action on its right. */
@Composable
internal fun KitSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f),
            style = kitText(12f, FontWeight.Medium, tracking = .2f),
            color = MaterialTheme.colorScheme.outline,
        )
        trailing?.invoke()
    }
}

/** A section label's action on the right, such as "+ Add". */
@Composable
internal fun KitLabelAction(text: String, onClick: () -> Unit) {
    Text(
        text,
        Modifier.clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        style = kitText(12.5f, FontWeight.Medium),
        color = accentInk(),
    )
}

/** A section label's quiet count on the right, such as "8 items". */
@Composable
internal fun KitLabelCount(text: String) {
    Text(text, style = kitText(12f), color = MaterialTheme.colorScheme.outline)
}

/** A card: the design's surface with a hairline edge. Rows inside divide themselves. */
@Composable
internal fun KitCard(
    modifier: Modifier = Modifier,
    shape: Shape = KitCardShape,
    fill: Color = MaterialTheme.colorScheme.surfaceContainer,
    edge: Color = kitLine(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(shape).background(fill).border(1.dp, edge, shape),
        content = content,
    )
}

/**
 * A row in a card: icon, title with an optional line under it, then a quiet value, a custom
 * trailing control, and a chevron when the row opens something. [divider] draws the hairline
 * under it; leave it off on a card's last row.
 */
@Composable
internal fun KitRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    value: String? = null,
    monoValue: Boolean = false,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    divider: Boolean = true,
    enabled: Boolean = true,
    chevron: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val line = kitLine()
    Row(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
            .drawBehind {
                if (divider)
                    drawLine(line, Offset(0f, size.height - .5f), Offset(size.width, size.height - .5f), 1.dp.toPx())
            }
            .alpha(if (enabled) 1f else DisabledAlpha)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = iconTint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = kitText(15f, FontWeight.Medium), color = titleColor)
            if (subtitle != null)
                Text(subtitle, style = kitText(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (value != null)
            Text(
                value,
                style = if (monoValue) kitText(12f, mono = true) else kitText(12f, FontWeight.Medium),
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
            )
        trailing?.invoke()
        if (chevron && onClick != null)
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
    }
}

/** Two to four choices in one track; the chosen one is a light pill. */
@Composable
internal fun KitSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val track = RoundedCornerShape(18.dp)
    Row(
        modifier.fillMaxWidth()
            .clip(track)
            .background(colors.surfaceContainer)
            .border(1.dp, kitLine(), track)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, option ->
            val chosen = index == selected
            Box(
                Modifier.weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (chosen) colors.onSurface else Color.Transparent)
                    .clickable(enabled = enabled && !chosen, role = Role.Tab) { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option,
                    style = kitText(13.5f, if (chosen) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (chosen) colors.surface else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A filter chip; the chosen one is filled, with an optional count beside its label. */
@Composable
internal fun KitChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.height(30.dp)
            .clip(shape)
            .background(if (selected) colors.onSurface else colors.surfaceContainer)
            .then(if (selected) Modifier else Modifier.border(1.dp, kitLine(), shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .padding(horizontal = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null)
            Icon(icon, null, Modifier.size(15.dp), tint = if (selected) colors.surface else colors.onSurfaceVariant)
        Text(
            label,
            style = kitText(13f, FontWeight.Medium),
            color = if (selected) colors.surface else colors.onSurfaceVariant,
            maxLines = 1,
        )
        if (count != null)
            Text(
                count,
                style = kitText(12f, FontWeight.SemiBold, mono = true),
                color = if (selected) colors.surface.copy(alpha = .62f) else colors.outline,
            )
    }
}

internal enum class KitButtonStyle {
    /** The one thing to do: a light pill. */
    Primary,
    /** Everything else: a raised dark pill with a hairline. */
    Secondary,
    /** Removing or stopping, when it is the thing to do: a rose pill. */
    Danger,
}

/**
 * A pill button. Heights from the design: 46 for a sheet's actions, 36 inside a card, 42 for a
 * row of quick actions, 48 for a sheet's closing button.
 */
@Composable
internal fun KitButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: KitButtonStyle = KitButtonStyle.Secondary,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    height: Dp = 46.dp,
    corner: Dp = height / 2,
    textSize: Float = if (height >= 46.dp) 14.5f else 13f,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(corner)
    val (fill, ink) =
        when (style) {
            KitButtonStyle.Primary -> colors.onSurface to colors.surface
            KitButtonStyle.Secondary -> colors.surfaceContainerHigh to colors.onSurface
            KitButtonStyle.Danger -> (if (darkFramework()) Color(0xFFFF6B96) else Color(0xFFC2255C)) to colors.surface
        }
    Row(
        modifier.height(height)
            .clip(shape)
            .background(fill)
            .then(if (style == KitButtonStyle.Secondary) Modifier.border(1.dp, kitLine(), shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else DisabledAlpha)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(17.dp), tint = ink)
        Text(
            label,
            style = kitText(textSize, if (style == KitButtonStyle.Secondary) FontWeight.Medium else FontWeight.SemiBold),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailingIcon != null) Icon(trailingIcon, null, Modifier.size(17.dp), tint = ink)
    }
}

/** An icon in a tinted circle, as at the head of a card or a sheet. */
@Composable
internal fun KitIconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    iconSize: Dp = size / 2,
) {
    Box(
        modifier.size(size)
            .clip(CircleShape)
            .background(tint.copy(alpha = .1f))
            .border(1.dp, tint.copy(alpha = .25f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(iconSize), tint = tint)
    }
}

/** A small state pill with a dot, such as "Connected" or "Running". */
@Composable
internal fun KitStatusPill(
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    ink: Color = tint,
    edge: Boolean = false,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.clip(shape)
            .background(tint.copy(alpha = if (edge) .125f else .09f))
            .then(if (edge) Modifier.border(1.dp, tint.copy(alpha = .28f), shape) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(tint))
        Text(label, style = kitText(12f, FontWeight.SemiBold), color = ink, maxLines = 1)
    }
}

/**
 * A one-line field: optional icon, placeholder, and a clear button once there is text. The edge
 * turns cyan while it has focus.
 */
@Composable
internal fun KitTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.outline,
    mono: Boolean = false,
    fill: Color = MaterialTheme.colorScheme.surfaceContainer,
    enabled: Boolean = true,
    clearDescription: String? = "Clear",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val textStyle = kitText(14f, mono = mono).copy(color = colors.onSurface)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        enabled = enabled,
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(accentInk()),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clip(shape)
                    .background(fill)
                    .border(1.dp, if (focused) accentInk().copy(alpha = .4f) else kitLine(), shape)
                    .padding(start = 14.dp, end = if (value.isNotEmpty() && clearDescription != null) 4.dp else 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = iconTint)
                Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                    if (value.isEmpty())
                        Text(placeholder, style = textStyle, color = colors.outline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
                trailing?.invoke()
                if (value.isNotEmpty() && clearDescription != null && enabled)
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(
                            Icons.Default.Close,
                            clearDescription,
                            Modifier.size(16.dp),
                            tint = colors.outline,
                        )
                    }
            }
        },
    )
}

/**
 * A sheet that floats above the bottom edge: rounded on all sides, inset from the screen's edges,
 * with its own handle. It still drags away and dims the screen behind like any bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KitSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    gap: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(34.dp)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RectangleShape,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(
            modifier.fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 14.dp, end = 14.dp, bottom = 18.dp)
                .clip(shape)
                .background(kitSheetFill())
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = .12f)), shape)
                .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(36.dp, 4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = .17f))
                )
            }
            content()
        }
    }
}

/** A sheet's title, the line under it, and an optional pill on the right. */
@Composable
internal fun KitSheetTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleSize: Float = 20f,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = kitText(titleSize, FontWeight.SemiBold, tracking = -.3f))
            if (subtitle != null)
                Text(subtitle, style = kitText(12.5f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}
