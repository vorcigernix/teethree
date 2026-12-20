package com.example.teethree.data

import com.example.teethree.BuildConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraCapturesTest {
    private val authority = "${BuildConfig.APPLICATION_ID}.files"

    @Test
    fun onlyAPhotoTakenFromTheComposerCountsAsOne() {
        assertTrue(CameraCaptures.isCapture(authority, listOf("camera", "photo-20261220-101500.jpg")))
        // An attachment opened from a message shares the provider but isn't a capture.
        assertFalse(CameraCaptures.isCapture(authority, listOf("attachments", "photo.jpg")))
        // A photo picked from another app's files.
        assertFalse(CameraCaptures.isCapture("com.android.providers.media.documents", listOf("camera", "photo.jpg")))
        // Nothing reaches outside the folder.
        assertFalse(CameraCaptures.isCapture(authority, listOf("camera", "nested", "photo.jpg")))
        assertFalse(CameraCaptures.isCapture(authority, listOf("camera")))
    }
}
