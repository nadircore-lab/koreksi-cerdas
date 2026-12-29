package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class CompressedImageResult(
    val bitmap: Bitmap,
    val compressedBytes: Int,
    val width: Int,
    val height: Int
) {
    val sizeLabel: String
        get() = if (compressedBytes >= 1024 * 1024) {
            String.format("%.1f MB", compressedBytes / (1024f * 1024f))
        } else {
            "${(compressedBytes / 1024f).roundToInt().coerceAtLeast(1)} KB"
        }
}

object ImageProcessor {
    private const val MAX_DIMENSION_PX = 1600
    private const val JPEG_QUALITY = 82

    fun createTempCaptureFile(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "lembar_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return file to uri
    }

    suspend fun compressUri(context: Context, uri: Uri): CompressedImageResult =
        withContext(Dispatchers.IO) {
            // 1. Read bounds first to avoid OOM on large camera photos
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: throw IllegalStateException("Tidak dapat membuka file gambar.")

            val maxSide = max(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxSide / (sampleSize * 2) >= MAX_DIMENSION_PX) {
                sampleSize *= 2
            }

            // 2. Decode subsampled bitmap
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: throw IllegalStateException("Gambar tidak valid atau gagal dibaca.")

            // 3. Apply EXIF rotation if present
            val orientation = try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }

            val rotated = rotateBitmapIfNeeded(decoded, orientation)

            // 4. Precise downscale so longest edge <= MAX_DIMENSION_PX
            val finalBitmap = scaleDownIfNeeded(rotated, MAX_DIMENSION_PX)

            // 5. Re-encode to JPEG in memory to measure exact compressed size & ensure crisp payload < 20MB
            val baos = ByteArrayOutputStream()
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
            val jpegBytes = baos.toByteArray()

            // Decode compressed JPEG back so Gemini receives the exact compressed image
            val optimized = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: finalBitmap

            if (rotated !== decoded && rotated !== finalBitmap && !rotated.isRecycled) rotated.recycle()
            if (decoded !== finalBitmap && decoded !== optimized && !decoded.isRecycled) decoded.recycle()
            if (finalBitmap !== optimized && !finalBitmap.isRecycled) finalBitmap.recycle()

            CompressedImageResult(
                bitmap = optimized,
                compressedBytes = jpegBytes.size,
                width = optimized.width,
                height = optimized.height
            )
        }

    private fun rotateBitmapIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    suspend fun saveTempBitmapForShare(context: Context, bitmap: Bitmap, filename: String): Uri =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "cards").apply { mkdirs() }
            val file = File(dir, filename)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
}
