package ir.sofrehyar.app.feature.recipes

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import ir.sofrehyar.app.ui.FirstUseGuide
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.SecondaryButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.content.res.ResourcesCompat
import ir.sofrehyar.app.R
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.domain.recommend.Suggestion
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CARD_WIDTH = 1080
private const val CARD_HEIGHT = 1350
private const val PHOTO_HEIGHT = 960

internal fun captureFoodPhoto(output: Uri? = null): Intent =
    Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
        if (output != null) {
            putExtra(MediaStore.EXTRA_OUTPUT, output)
            clipData = ClipData.newRawUri("عکس غذا", output)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

// Some camera apps signal completion before finishing their write to EXTRA_OUTPUT.
internal suspend fun loadCapturedPhoto(
    resultOk: Boolean,
    readOutput: (() -> Bitmap?)?,
    readReturned: () -> Bitmap?,
    pause: suspend () -> Unit = { delay(150) },
): Bitmap? {
    readOutput?.invoke()?.let { return it }
    if (resultOk) readReturned()?.let { return it }
    if (readOutput != null) repeat(4) {
        pause()
        readOutput()?.let { return it }
    }
    return null
}

@Composable
internal fun RecipeSharing(suggestion: Suggestion, open: Boolean, onOpenChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraCompatibilityMode by rememberSaveable { mutableStateOf(false) }
    var cardPath by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val caption = remember(suggestion) { fullRecipe(suggestion) }

    fun render(
        sourceFile: File? = null,
        fromCamera: Boolean = false,
        resultOk: Boolean = true,
        load: suspend () -> Bitmap?,
    ) {
        busy = true
        message = null
        scope.launch {
            try {
                val newCard = withContext(Dispatchers.IO) {
                    load()?.let { createCard(context, it, suggestion) }
                }
                if (newCard != null) {
                    preview = null
                    cardPath = newCard.path
                } else if (fromCamera && resultOk) {
                    cameraCompatibilityMode = true
                    message = "دوربین عکسی تحویل نداد. حالت سازگار یا گالری را امتحان کنید."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (fromCamera) {
                    cameraCompatibilityMode = true
                    message = "کارت با عکس دوربین ساخته نشد. حالت سازگار را امتحان کنید یا از گالری عکس بگیرید."
                } else {
                    message = "ساخت کارت انجام نشد. عکس دیگری انتخاب کنید."
                }
            } finally {
                sourceFile?.delete()
                busy = false
            }
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { render { decodeFoodPhoto(context, it) } }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val file = cameraPath?.let(::File)
        cameraPath = null
        val resultOk = result.resultCode == Activity.RESULT_OK
        if (resultOk || file != null) {
            render(file, fromCamera = true, resultOk = resultOk) {
                loadCapturedPhoto(
                    resultOk = resultOk,
                    readOutput = file?.let { output ->
                        {
                            if (output.length() == 0L) null
                            else decodeCameraImage { decodeFoodPhoto(context, sharingUri(context, output)) }
                        }
                    },
                    readReturned = {
                        val returned = result.data
                        returned?.data?.let { uri ->
                            decodeCameraImage { decodeFoodPhoto(context, uri) }
                        } ?: try {
                            returned?.let { IntentCompat.getParcelableExtra(it, "data", Bitmap::class.java) }
                        } catch (_: android.os.BadParcelableException) {
                            null
                        }
                    },
                )
            }
        }
    }
    LaunchedEffect(cardPath) {
        preview = cardPath?.let { path -> withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) } }
        if (cardPath != null && preview == null) {
            cardPath = null
            message = "پیش‌نمایش در دسترس نیست. دوباره عکس انتخاب کنید."
        }
    }

    SecondaryButton("اشتراک‌گذاری عکس و دستور", { onOpenChange(true) }, Modifier.fillMaxWidth())
    if (!open) return

    AlertDialog(
        onDismissRequest = {
            if (!busy) {
                onOpenChange(false)
                preview = null
                cardPath = null
                message = null
            }
        },
        title = { Text("کاسهٔ همسایه") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FirstUseGuide("sharing", "ساخت کارت غذا", "پیش از ارسال، عکس، آغاز دستور و لوگوی سفره‌یار را در کارت ببینید.")
                Text("عکسی را انتخاب کنید که خودتان گرفته‌اید یا اجازهٔ انتشارش را دارید.")
                Text("هنگام اشتراک‌گذاری، متن کامل دستور هم برای برنامهٔ مقصد آماده می‌شود.")
                preview?.let { bitmap ->
                    Image(
                        bitmap.asImageBitmap(),
                        contentDescription = "پیش‌نمایش کارت ${suggestion.recipe.nameFa} با لوگوی سفره‌یار",
                        modifier = Modifier.fillMaxWidth().aspectRatio(CARD_WIDTH.toFloat() / CARD_HEIGHT),
                    )
                }
                PrimaryButton("انتخاب از گالری", modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                    try {
                        gallery.launch("image/*")
                    } catch (_: ActivityNotFoundException) {
                        message = "برنامه‌ای برای انتخاب عکس پیدا نشد."
                    } catch (_: SecurityException) {
                        message = "گالری باز نشد. می‌توانید با دوربین عکس بگیرید."
                    }
                })
                SecondaryButton(if (cameraCompatibilityMode) "گرفتن عکس در حالت سازگار" else "گرفتن عکس", modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                    message = null
                    try {
                        val intent = if (cameraCompatibilityMode) captureFoodPhoto() else {
                            val file = tempImage(context, "camera")
                            cameraPath = file.path
                            captureFoodPhoto(sharingUri(context, file))
                        }
                        camera.launch(intent)
                    } catch (_: ActivityNotFoundException) {
                        cameraPath?.let { File(it).delete() }
                        cameraPath = null
                        message = "برنامهٔ دوربین پیدا نشد. می‌توانید از گالری عکس انتخاب کنید."
                    } catch (_: Exception) {
                        cameraPath?.let { File(it).delete() }
                        cameraPath = null
                        cameraCompatibilityMode = true
                        message = "باز کردن دوربین انجام نشد. دوباره امتحان کنید یا از گالری عکس انتخاب کنید."
                    }
                })
                TextButton(
                    enabled = !busy,
                    onClick = {
                        cameraCompatibilityMode = !cameraCompatibilityMode
                        message = null
                    },
                ) {
                    Text(if (cameraCompatibilityMode) "استفاده از حالت عادی دوربین" else "استفاده از حالت سازگار دوربین")
                }
                TextButton(onClick = {
                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                    clipboard.setPrimaryClip(ClipData.newPlainText(suggestion.recipe.nameFa, caption))
                    message = "دستور کامل کپی شد."
                }) { Text("کپی دستور کامل") }
                val status = if (busy) "در حال ساخت کارت…" else message
                status?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && preview != null && cardPath != null,
                onClick = {
                    try {
                        shareCard(context, File(requireNotNull(cardPath)), caption)
                    } catch (_: Exception) {
                        message = "اشتراک‌گذاری انجام نشد. دوباره امتحان کنید."
                    }
                },
            ) { Text("اشتراک‌گذاری کارت") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = {
            onOpenChange(false)
            preview = null
            cardPath = null
            message = null
        }) { Text("بستن") } },
    )
}

private fun fullRecipe(suggestion: Suggestion): String = buildString {
    val recipe = suggestion.recipe
    appendLine(recipe.nameFa)
    appendLine("برای ${PersianDigits.toPersian(suggestion.servings)} نفر")
    appendLine(recipe.summary)
    appendLine(recipe.reviewLevel.faLabel)
    appendLine("\nمواد لازم")
    suggestion.lines.forEach { line ->
        val ingredient = line.ingredient
        val minimum = line.need
        val maximum = ingredient.quantityMax
        val base = ingredient.quantity
        val amount = when {
            minimum == null -> "به میزان لازم"
            maximum != null && base != null && base > 0 ->
                "${minimum.format()} تا ${minimum.copy(amount = minimum.amount * maximum / base).format()}"
            else -> minimum.format()
        }
        appendLine(
            listOfNotNull(line.name, amount, "اختیاری".takeIf { ingredient.optional }, ingredient.note)
                .joinToString("، "),
        )
    }
    appendLine("\nمراحل پخت")
    recipe.steps.forEachIndexed { index, step ->
        appendLine("${PersianDigits.toPersian(index + 1)}. ${step.text}")
    }
    recipe.tips?.let { appendLine("\nنکته: $it") }
    append("سفره‌یار")
}

private fun tempImage(context: Context, folder: String): File {
    val directory = File(context.cacheDir, "recipe-sharing/$folder")
    directory.mkdirs()
    val expiredBefore = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
    directory.listFiles()?.filter { it.lastModified() < expiredBefore }?.forEach { it.delete() }
    return File.createTempFile("food-", ".jpg", directory)
}

private fun sharingUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.sharing", file)

private fun shareCard(context: Context, file: File, caption: String) {
    val image = sharingUri(context, file)
    context.startActivity(Intent.createChooser(recipeCardShareIntent(image, caption), "اشتراک‌گذاری کارت"))
}

internal fun recipeCardShareIntent(image: Uri, caption: String): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, image)
        putExtra(Intent.EXTRA_TEXT, caption)
        clipData = ClipData("کارت سفره‌یار", arrayOf("image/jpeg"), ClipData.Item(image))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

private fun createCard(context: Context, photo: Bitmap, suggestion: Suggestion): File {
    val card = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(card)
        canvas.drawColor(0xFF1F4D3A.toInt())
        val scale = maxOf(CARD_WIDTH.toFloat() / photo.width, PHOTO_HEIGHT.toFloat() / photo.height)
        val width = photo.width * scale
        val height = photo.height * scale
        val left = (CARD_WIDTH - width) / 2
        val top = (PHOTO_HEIGHT - height) / 2
        canvas.save()
        canvas.clipRect(0, 0, CARD_WIDTH, PHOTO_HEIGHT)
        canvas.drawBitmap(photo, null, RectF(left, top, left + width, top + height), Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()

        context.getDrawable(R.drawable.ic_launcher_foreground)?.apply {
            setBounds(36, PHOTO_HEIGHT + 22, 186, PHOTO_HEIGHT + 172)
            draw(canvas)
        }
        val body = ResourcesCompat.getFont(context, R.font.vazirmatn_regular)
        val bold = ResourcesCompat.getFont(context, R.font.vazirmatn_bold)
        drawCaption(canvas, suggestion.recipe.nameFa, 55f, PHOTO_HEIGHT + 28, 1, bold)
        val firstStep = suggestion.recipe.steps.firstOrNull()?.text
        val excerpt = firstStep?.let { "شروع پخت: $it" } ?: suggestion.recipe.summary
        drawCaption(canvas, excerpt, 38f, PHOTO_HEIGHT + 115, 3, body)
        drawCaption(canvas, "کاسهٔ همسایه · سفره‌یار", 36f, CARD_HEIGHT - 84, 1, bold)

        // Re-encoding pixels into a new JPEG leaves the input EXIF, including GPS, behind.
        val file = tempImage(context, "cards")
        try {
            file.outputStream().use {
                if (!card.compress(Bitmap.CompressFormat.JPEG, 92, it)) throw IOException("JPEG encode")
            }
            return file
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    } finally {
        photo.recycle()
        card.recycle()
    }
}

private fun drawCaption(
    canvas: Canvas,
    text: String,
    size: Float,
    y: Int,
    maxLines: Int,
    font: android.graphics.Typeface?,
) {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = android.graphics.Color.WHITE
        typeface = font
    }
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, CARD_WIDTH - 246)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setTextDirection(TextDirectionHeuristics.RTL)
        .setMaxLines(maxLines)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()
    canvas.save()
    canvas.translate(194f, y.toFloat())
    layout.draw(canvas)
    canvas.restore()
}

private fun decodeCameraImage(decode: () -> Bitmap): Bitmap? = try {
    decode()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

private fun decodeFoodPhoto(context: Context, uri: Uri): Bitmap {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val largest = maxOf(info.size.width, info.size.height)
            val scale = minOf(1f, 1600f / largest)
            decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    var sample = 1
    while (maxOf(options.outWidth, options.outHeight) / sample > 2000) sample *= 2
    options.inSampleSize = sample
    options.inJustDecodeBounds = false
    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: throw IOException("Image decode")
    val orientation = try {
        resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    } catch (_: IOException) {
        null
    }
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
    }
    if (matrix.isIdentity) return bitmap
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { bitmap.recycle() }
}
