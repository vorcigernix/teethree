package com.example.teethree.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.teethree.data.ChatAttachment
import com.example.teethree.data.MessageImageLoader
import com.example.teethree.data.MessageImageSource
import com.example.teethree.data.MessagePicture
import com.example.teethree.data.label
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Loads the pictures in a thread's messages; without one, a picture stays its words. */
val LocalMessageImages = staticCompositionLocalOf<MessageImageLoader?> { null }

private val PictureShape = RoundedCornerShape(14.dp)
private val MaxPictureHeight = 520.dp
private val ThumbnailHeight = 120.dp

private sealed interface PictureState {
    data object Loading : PictureState

    class Ready(val picture: MessagePicture) : PictureState

    class Failed(val reason: String) : PictureState
}

/** The picture's state, and how to ask for it again. A picture already loaded shows at once. */
@Composable
private fun rememberPicture(
    key: Any,
    cached: () -> MessagePicture?,
    load: suspend () -> MessagePicture,
): Pair<PictureState, () -> Unit> {
    var attempt by remember(key) { mutableIntStateOf(0) }
    var state by
        remember(key) {
            mutableStateOf(cached()?.let { PictureState.Ready(it) } ?: PictureState.Loading)
        }
    LaunchedEffect(key, attempt) {
        if (state is PictureState.Ready) return@LaunchedEffect
        state = PictureState.Loading
        state =
            try {
                PictureState.Ready(load())
            } catch (failure: Exception) {
                // Leaving the screen ends here; a connection that changed under it is a failure.
                currentCoroutineContext().ensureActive()
                PictureState.Failed(
                    if (failure is CancellationException) "The connection changed."
                    else failure.message?.trim()?.take(160)?.ifBlank { null }
                        ?: "The picture could not be loaded."
                )
            }
    }
    return state to { attempt++ }
}

/** A picture a message shows, at the size it was made for, up to the width of the chat. */
@Composable
internal fun MessagePicture(
    alt: String,
    source: MessageImageSource,
    loader: MessageImageLoader,
    modifier: Modifier = Modifier,
) {
    val (state, retry) =
        rememberPicture(source to loader, { loader.cached(source) }) { loader.load(source) }
    val name = alt.ifBlank { source.label() }
    when (state) {
        is PictureState.Ready -> PictureImage(state.picture, name, modifier)
        PictureState.Loading ->
            Box(
                modifier
                    .fillMaxWidth()
                    .height(ThumbnailHeight)
                    .clip(PictureShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) {
                BusyLine("Loading picture…", style = MaterialTheme.typography.bodyMedium)
            }
        is PictureState.Failed -> PictureFailure(name, state.reason, retry, modifier)
    }
}

@Composable
private fun PictureImage(picture: MessagePicture, name: String, modifier: Modifier) {
    var open by remember(picture) { mutableStateOf(false) }
    val image = remember(picture) { picture.bitmap.asImageBitmap() }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val ratio = picture.height.toFloat() / picture.width
        // Drawn for a screen twice as dense as the picture's pixels, as the web shows them.
        var width = min(maxWidth, (picture.width / 2f).dp)
        var height = width * ratio
        if (height > MaxPictureHeight) {
            height = MaxPictureHeight
            width = height / ratio
        }
        Image(
            image,
            name,
            Modifier.size(width, height)
                .clip(PictureShape)
                .clickable(onClickLabel = "Open picture") { open = true },
            contentScale = ContentScale.Fit,
        )
    }
    if (open) PictureViewer(picture, name) { open = false }
}

@Composable
private fun PictureFailure(name: String, reason: String, retry: () -> Unit, modifier: Modifier) {
    Row(
        modifier
            .clip(PictureShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClickLabel = "Try again", onClick = retry)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Outlined.BrokenImage,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column {
            Text(
                name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "$reason Tap to try again.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The picture on its own, to zoom into. */
@Composable
private fun PictureViewer(picture: MessagePicture, name: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            ZoomableBitmap(picture.bitmap, name, Modifier.fillMaxSize())
            IconButton(
                onClick = onDismiss,
                modifier =
                    Modifier.align(Alignment.TopStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(8.dp),
            ) {
                Icon(Icons.Default.Close, "Close picture", tint = Color.White)
            }
        }
    }
}

internal fun ChatAttachment.isPicture() = type == "image" || mimeType.startsWith("image/")

/** An attached picture as itself rather than its name; it opens in the attachment viewer. */
@Composable
internal fun AttachmentThumbnail(
    attachment: ChatAttachment,
    loader: MessageImageLoader,
    onOpen: () -> Unit,
) {
    val (state, _) =
        rememberPicture(attachment.id to loader, { loader.cached(attachment) }) {
            loader.load(attachment)
        }
    when (state) {
        is PictureState.Ready -> {
            val image = remember(state.picture) { state.picture.bitmap.asImageBitmap() }
            val ratio = (state.picture.width.toFloat() / state.picture.height).coerceIn(0.5f, 2f)
            Image(
                image,
                attachment.name,
                Modifier.height(ThumbnailHeight)
                    .width(ThumbnailHeight * ratio)
                    .clip(PictureShape)
                    .clickable(onClickLabel = "Open ${attachment.name}", onClick = onOpen),
                contentScale = ContentScale.Crop,
            )
        }
        PictureState.Loading ->
            Box(
                Modifier.size(ThumbnailHeight)
                    .clip(PictureShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(onClickLabel = "Open ${attachment.name}", onClick = onOpen),
                contentAlignment = Alignment.Center,
            ) {
                AuroSpinner(size = 18.dp, colors = ProgressLight)
            }
        is PictureState.Failed ->
            AssistChip(onClick = onOpen, label = { Text(attachment.name) })
    }
}
