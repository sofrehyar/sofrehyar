package ir.sofrehyar.app.feature.recipes

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.IntentCompat
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23, 24, 34], application = android.app.Application::class)
class RecipeSharingIntentTest {
    private val uri = Uri.parse("content://ir.sofrehyar.app.sharing/test/photo.jpg")

    @Test
    fun standardCameraCanWriteToTheOutputUri() {
        val intent = captureFoodPhoto(uri)
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, intent.action)
        assertEquals(uri, IntentCompat.getParcelableExtra(intent, MediaStore.EXTRA_OUTPUT, Uri::class.java))
        assertEquals(uri, intent.clipData?.getItemAt(0)?.uri)
        assertTrue(intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun compatibilityCameraCanReturnItsOwnThumbnailWithoutAnOutputUri() {
        val intent = captureFoodPhoto()
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, intent.action)
        assertFalse(intent.hasExtra(MediaStore.EXTRA_OUTPUT))
        assertNull(intent.clipData)
    }

    @Test
    fun sharingPassesTheImageAndFullCaptionWithReadOnlyAccess() {
        val caption = "دستور کامل"
        val intent = recipeCardShareIntent(uri, caption)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("image/jpeg", intent.type)
        assertEquals(uri, IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(caption, intent.getStringExtra(Intent.EXTRA_TEXT))
        assertTrue(intent.clipData?.description?.hasMimeType("image/jpeg") == true)
        assertEquals(uri, intent.clipData?.getItemAt(0)?.uri)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertFalse(intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
    }

    @Test
    fun firstCaptureUsesOutputWrittenAfterCameraReportsSuccess() = runTest {
        val photo = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        var paused = false
        val actual = loadCapturedPhoto(
            resultOk = true,
            readOutput = { if (paused) photo else null },
            readReturned = { null },
            pause = { paused = true },
        )
        assertSame(photo, actual)
    }

    @Test
    fun cameraCancelWithOutputUsesOnlyTheFileCreatedForThisCapture() = runTest {
        val photo = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        val actual = loadCapturedPhoto(
            resultOk = false,
            readOutput = { photo },
            readReturned = { error("Canceled camera results should not use a returned intent") },
            pause = { error("A complete output should not have to wait") },
        )
        assertSame(photo, actual)
    }

    @Test
    fun cameraCancelWithoutOutputFinishesWithoutUsingReturnedIntent() = runTest {
        var attempts = 0
        val actual = loadCapturedPhoto(
            resultOk = false,
            readOutput = { null },
            readReturned = { error("Canceled camera results should not use a returned intent") },
            pause = { attempts++ },
        )
        assertNull(actual)
        assertEquals(4, attempts)
    }

    @Test
    fun successfulFallbackUsesReturnedPhotoWithoutWaitingForTheOutput() = runTest {
        val photo = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        val actual = loadCapturedPhoto(
            resultOk = true,
            readOutput = { null },
            readReturned = { photo },
            pause = { error("A returned photo should not have to wait") },
        )
        assertSame(photo, actual)
    }

}
