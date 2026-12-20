package com.example.teethree.ui

import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.core.net.toUri
import com.example.teethree.data.CameraCaptures

/** The ways to add something to a message: a file from the phone, or a photo taken now. */
@Stable
internal class AttachSources(
    val pickFile: () -> Unit,
    /** Null on a phone with no camera. */
    val takePhoto: (() -> Unit)?,
)

/**
 * Photos come from the phone's own camera app, so Teethree needs no camera permission. The
 * place the photo is saved survives this app being stopped while the camera is open.
 */
@Composable
internal fun rememberAttachSources(onAttach: (Uri) -> Unit): AttachSources {
    val context = LocalContext.current
    val attach by rememberUpdatedState(onAttach)
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(attach)
        }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
            val uri = pending?.toUri() ?: return@rememberLauncherForActivityResult
            pending = null
            if (saved) attach(uri) else CameraCaptures.discard(context, uri)
        }
    val hasCamera =
        remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    return remember(context, picker, camera, hasCamera) {
        AttachSources(
            pickFile = { picker.launch(arrayOf("*/*")) },
            takePhoto =
                if (!hasCamera) null
                else ({
                    val uri = CameraCaptures.create(context)
                    pending = uri.toString()
                    try {
                        camera.launch(uri)
                    } catch (_: ActivityNotFoundException) {
                        pending = null
                        CameraCaptures.discard(context, uri)
                        Toast.makeText(context, "No camera app is available.", Toast.LENGTH_LONG).show()
                    }
                }),
        )
    }
}

/**
 * An attach button that offers the camera as well as files. Without a camera the button goes
 * straight to files, as it always did.
 */
@Composable
internal fun AttachMenu(
    sources: AttachSources,
    modifier: Modifier = Modifier,
    button: @Composable (open: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        button { if (sources.takePhoto == null) sources.pickFile() else open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            sources.takePhoto?.let { takePhoto ->
                DropdownMenuItem(
                    text = { Text("Take photo") },
                    leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null) },
                    onClick = {
                        open = false
                        takePhoto()
                    },
                    modifier = Modifier.testTag("attach-camera"),
                )
            }
            DropdownMenuItem(
                text = { Text("Choose file") },
                leadingIcon = { Icon(Icons.Outlined.AttachFile, null) },
                onClick = {
                    open = false
                    sources.pickFile()
                },
                modifier = Modifier.testTag("attach-file"),
            )
        }
    }
}
