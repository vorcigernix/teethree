package com.example.teethree.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.teethree.data.IncomingSharedDraft

@Composable
fun IncomingShareListScreen(
    shares: List<IncomingSharedDraft>,
    staging: Boolean,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            KitTopBar("Shared drafts", subtitle = "Inbox from Android share sheet", onBack = onBack)
        }
    ) { insets ->
        if (shares.isEmpty() && !staging)
            BoxWithConstraints(Modifier.fillMaxSize().padding(insets)) {
                // Centred while it fits; scrolls rather than clipping on a short or landscape screen.
                Column(
                    Modifier.fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    NoShares()
                }
            }
        else {
            val now = System.currentTimeMillis()
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = insets.calculateTopPadding() + 4.dp,
                            bottom = insets.calculateBottomPadding() + 20.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    if (staging)
                        KitCard {
                            BusyLine(
                                "Preparing a shared draft…",
                                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                style = kitText(13.5f),
                            )
                        }
                    if (shares.isNotEmpty())
                        KitCard {
                            shares.forEachIndexed { index, share ->
                                ShareRow(share, now, divider = index < shares.lastIndex) { onOpen(share.id) }
                            }
                        }
                }
            }
        }
    }
}

@Composable
private fun NoShares() {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(72.dp)
            .clip(CircleShape)
            .background(colors.surfaceContainer)
            .border(1.dp, kitLine(), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.MoveToInbox, null, Modifier.size(30.dp), tint = accentInk())
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "No shared drafts yet",
            style = kitText(20f, FontWeight.SemiBold, tracking = -.3f),
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
        val style = kitText(13.5f)
        Text(
            "Share text, logs, screenshots or files to teethree from any Android app. Saved shares wait here until you send them to a task or discard them.",
            Modifier.widthIn(max = 300.dp),
            style = style.copy(lineHeight = style.fontSize * 1.45f),
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
    KitCard(Modifier.widthIn(max = 480.dp)) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ShareTip(
                Icons.Outlined.IosShare,
                "Share from any app",
                "Tap Share → teethree on links, stack traces or images",
            )
            ShareTip(Icons.Outlined.Bolt, "Turn into a task", "Pick a project and hand straight to an agent")
        }
    }
}

@Composable
private fun ShareTip(icon: ImageVector, title: String, subtitle: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(17.dp), tint = colors.onSurface)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = kitText(14f, FontWeight.Medium), color = colors.onSurface)
            val style = kitText(12f)
            Text(subtitle, style = style.copy(lineHeight = style.fontSize * 1.35f), color = colors.onSurfaceVariant)
        }
    }
}

/**
 * A saved share, laid out like a card row but with its text cut at three lines, since a share can
 * be a whole log.
 */
@Composable
private fun ShareRow(share: IncomingSharedDraft, now: Long, divider: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val line = kitLine()
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .drawBehind {
                if (divider)
                    drawLine(line, Offset(0f, size.height - .5f), Offset(size.width, size.height - .5f), 1.dp.toPx())
            }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (share.text.isBlank()) Icons.Outlined.AttachFile else Icons.AutoMirrored.Outlined.Notes,
            null,
            Modifier.size(20.dp),
            tint = colors.onSurfaceVariant,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                // Three lines never need more than this, and a shared log can run to a megabyte.
                // Flowed as one paragraph, so a pasted stack trace doesn't stack its lines here.
                if (share.text.isBlank()) share.files.firstOrNull()?.name ?: "Shared draft"
                else share.text.take(1_000).replace(Regex("\\s+"), " ").trim(),
                style = kitText(15f, FontWeight.Medium),
                color = colors.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            shareSummary(share, now)?.let {
                Text(it, style = kitText(12.5f), color = colors.onSurfaceVariant)
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            null,
            Modifier.size(18.dp),
            tint = colors.outline,
        )
    }
}

/** "2 files · 1 notice · 3 h ago": what came with the share and how long it has waited. */
internal fun shareSummary(share: IncomingSharedDraft, now: Long): String? =
    listOfNotNull(
            share.files.size.takeIf { it > 0 }?.let { if (it == 1) "1 file" else "$it files" },
            share.warnings.size.takeIf { it > 0 }?.let { if (it == 1) "1 notice" else "$it notices" },
            share.createdAt
                .takeIf { it in 1..now }
                ?.let { "${elapsedShort(now - it)} ago" },
        )
        .joinToString(" · ")
        .ifEmpty { null }
