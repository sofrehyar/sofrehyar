package ir.sofrehyar.app.feature.recipes

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 34], application = android.app.Application::class)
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
        val context = ApplicationProvider.getApplicationContext<Context>()
        val caption = "دستور کامل"
        val intent = recipeCardShareIntent(context, uri, caption)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("image/jpeg", intent.type)
        assertEquals(uri, IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(caption, intent.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals(uri, intent.clipData?.getItemAt(0)?.uri)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertFalse(intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
    }
}
