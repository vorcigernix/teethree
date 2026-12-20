package com.example.teethree.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Images on their way to the desktop: sized as it sizes them, photos stripped of where they were taken. */
class PhotoPreparationTest {
    private val cache =
        File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "photo-preparation-test")
            .apply { mkdirs() }

    @After
    fun cleanUp() {
        cache.deleteRecursively()
    }

    private fun photo(width: Int, height: Int): File {
        val file = File(cache, "photo-${width}x$height.jpg")
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        file.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        image.recycle()
        ExifInterface(file.absolutePath).apply {
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "50/1,5/1,15/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "14/1,25/1,17/1")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "E")
            saveAttributes()
        }
        assertNotNull(location(file))
        return file
    }

    private fun location(file: File): String? =
        ExifInterface(file.absolutePath).getAttribute(ExifInterface.TAG_GPS_LATITUDE)

    private fun size(file: File): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        return bounds.outWidth to bounds.outHeight
    }

    @Test
    fun aPhotoFromTheCameraIsShrunkAndForgetsWhereItWasTaken() {
        val prepared = prepareSharedImage(photo(3000, 2000), "image/jpeg", "photo.jpg", cache, reencode = true)

        assertTrue(prepared.temporary)
        assertEquals(2000 to 1333, size(prepared.file))
        assertNull(location(prepared.file))
    }

    @Test
    fun aSmallPhotoFromTheCameraIsStillWrittenAgain() {
        val prepared = prepareSharedImage(photo(800, 600), "image/jpeg", "photo.jpg", cache, reencode = true)

        assertTrue(prepared.temporary)
        assertEquals(800 to 600, size(prepared.file))
        assertNull(location(prepared.file))
    }

    @Test
    fun aPickedImageIsShrunkOnlyWhenItIsTooBig() {
        val small = photo(800, 600)
        val kept = prepareSharedImage(small, "image/jpeg", "small.jpg", cache)
        assertFalse(kept.temporary)
        assertEquals(small, kept.file)

        val shrunk = prepareSharedImage(photo(2400, 3200), "image/jpeg", "big.jpg", cache)
        assertTrue(shrunk.temporary)
        assertEquals(1500 to 2000, size(shrunk.file))
    }
}
