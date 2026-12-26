package com.example.seniorenbeheerder.relay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/**
 * Contact photos on the way to her phone.
 *
 * A picture from the gallery is cropped to the middle square and shrunk to 480 pixels: that is
 * more than the phone's contact page shows, and small enough to travel in one relay frame. A copy
 * is kept here under its fingerprint, the same eight hex digits the phone reports back, so this
 * app can show which photo the phone actually has without ever downloading it from her.
 */
object ContactPhotos {

    private const val SIZE = 480

    /** What fits one relay frame once it is base64: 96 KiB of text is 72 KiB of JPEG. */
    private const val MAX_BYTES = 70 * 1024
    private const val DIR = "contact_photos"
    private const val LEFTOVER_MS = 24 * 60 * 60 * 1000L

    fun prepare(context: Context, picture: Uri): ByteArray {
        val bitmap = decode(context, picture)
        val side = minOf(bitmap.width, bitmap.height)
        val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
        val scaled = if (side > SIZE) Bitmap.createScaledBitmap(square, SIZE, SIZE, true) else square
        var quality = 85
        while (true) {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= MAX_BYTES || quality <= 40) return out.toByteArray()
            quality -= 10
        }
    }

    private fun decode(context: Context, picture: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder turns the picture the way the camera held it, and can shrink while
            // reading so a 12-megapixel photo never sits whole in memory.
            val source = ImageDecoder.createSource(context.contentResolver, picture)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val side = minOf(info.size.width, info.size.height)
                if (side > SIZE * 2) {
                    val factor = side / (SIZE * 2)
                    decoder.setTargetSize(info.size.width / factor, info.size.height / factor)
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(picture)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIZE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(picture)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("unreadable picture")
    }

    private fun captureDir(context: Context) = File(context.cacheDir, "camera")

    private fun captureFile(context: Context, capture: String) = File(captureDir(context), capture)

    /**
     * The name for the camera's next picture. Each has its own file, so a picture still being
     * prepared is never replaced or deleted by the next one.
     */
    fun newCapture(context: Context): String {
        // Whatever a closed app left behind.
        val yesterday = System.currentTimeMillis() - LEFTOVER_MS
        captureDir(context).listFiles()?.forEach { if (it.lastModified() < yesterday) it.delete() }
        return "${UUID.randomUUID()}.jpg"
    }

    /** Where the camera app may write the picture called [capture]. */
    fun captureTarget(context: Context, capture: String): Uri {
        captureDir(context).mkdirs()
        return FileProvider.getUriForFile(context, "${context.packageName}.camera", captureFile(context, capture))
    }

    /** The full-size picture has no use once the small one is made. */
    fun discardCapture(context: Context, capture: String) {
        captureFile(context, capture).delete()
    }

    /** The picture the camera just wrote. */
    fun captured(context: Context, capture: String): Uri = Uri.fromFile(captureFile(context, capture))

    /** Eight hex digits of the JPEG's SHA-1, as the phone computes them. */
    fun fingerprint(jpeg: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(jpeg).take(4).joinToString("") { "%02x".format(it) }

    fun remember(context: Context, jpeg: ByteArray) {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        File(dir, "${fingerprint(jpeg)}.jpg").writeBytes(jpeg)
    }

    /** The copy of the photo with this fingerprint, if it was sent from this app. */
    fun file(context: Context, fingerprint: String?): File? {
        if (fingerprint.isNullOrBlank() || !fingerprint.matches(Regex("[0-9a-f]{8}"))) return null
        return File(File(context.filesDir, DIR), "$fingerprint.jpg").takeIf { it.isFile }
    }
}
