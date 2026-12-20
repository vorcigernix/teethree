package com.example.teethree.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Under a finished run's last reply: take the whole answer elsewhere, as it was written. */
@Composable
internal fun ReplyActions(text: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var copied by remember(text) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_600)
            copied = false
        }
    }
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    // The icons line up with the reply's left edge; their touch targets reach past it.
    Row(modifier.offset(x = (-11).dp).testTag("reply-actions")) {
        IconButton(
            onClick = {
                context
                    .getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("Reply", text))
                copied = true
            }
        ) {
            Icon(
                if (copied) Icons.Default.Check else Icons.Outlined.ContentCopy,
                if (copied) "Copied" else "Copy reply",
                Modifier.size(18.dp),
                tint = ink,
            )
        }
        IconButton(onClick = { shareReply(context, text) }) {
            Icon(Icons.Outlined.Share, "Share reply", Modifier.size(18.dp), tint = ink)
        }
    }
}

/** A share travels in one binder transaction of about a megabyte: a very long reply is cut short. */
internal fun shareableReply(text: String, limit: Int = 100_000) =
    if (text.length <= limit) text else text.take(limit - 1) + "…"

private fun shareReply(context: Context, text: String) {
    val send =
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareableReply(text))
    try {
        context.startActivity(Intent.createChooser(send, null))
    } catch (_: ActivityNotFoundException) {}
}
