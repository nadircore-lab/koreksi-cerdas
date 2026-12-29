package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "ImageProcessor"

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
            val capturesDir = File(context.cacheDir, "captures").apply { mkdirs() }
            val tempFile = File(capturesDir, "src_${System.currentTimeMillis()}.tmp")

            try {
                // 1. Copy the content URI ONCE into a local seekable temp file.
                //    This avoids multi-open failures on Photo Picker / cloud URIs (Samsung, Xiaomi, Google Photos).
                copyUriToFile(context, uri, tempFile)

                if (!tempFile.exists() || tempFile.length() == 0L) {
                    throw IllegalStateException("File foto kosong (0 byte). Silakan ambil atau pilih ulang.")
                }

                // 2. Decode bitmap safely: prefer ImageDecoder on API 28+ (supports HEIC/HEIF/AVIF/WebP + auto EXIF),
                //    and fall back to BitmapFactory + manual EXIF rotation on older devices or edge formats.
                val decodedBitmap = decodeFromFileWithFallback(tempFile)

                // 3. Ensure longest edge <= MAX_DIMENSION_PX
                val finalBitmap = scaleDownIfNeeded(decodedBitmap, MAX_DIMENSION_PX)

                // 4. Re-encode to JPEG in memory to measure exact compressed size & ensure payload < 20 MB
                val baos = ByteArrayOutputStream()
                val compressedOk = finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
                val jpegBytes = baos.toByteArray()

                val optimized = if (compressedOk && jpegBytes.isNotEmpty()) {
                    BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: finalBitmap
                } else {
                    finalBitmap
                }

                if (decodedBitmap !== finalBitmap && decodedBitmap !== optimized && !decodedBitmap.isRecycled) {
                    decodedBitmap.recycle()
                }
                if (finalBitmap !== optimized && !finalBitmap.isRecycled) {
                    finalBitmap.recycle()
                }

                CompressedImageResult(
                    bitmap = optimized,
                    compressedBytes = jpegBytes.size.coerceAtLeast(1),
                    width = optimized.width,
                    height = optimized.height
                )
            } finally {
                runCatching { if (tempFile.exists()) tempFile.delete() }
            }
        }

    private fun copyUriToFile(context: Context, uri: Uri, dest: File) {
        val resolver = context.contentResolver
        val opened = try {
            resolver.openInputStream(uri)
                ?: resolver.openAssetFileDescriptor(uri, "r")?.createInputStream()
        } catch (e: Exception) {
            Log.w(TAG, "openInputStream failed for $uri, trying AssetFileDescriptor", e)
            resolver.openAssetFileDescriptor(uri, "r")?.createInputStream()
        } ?: throw IllegalStateException("Tidak dapat membuka file gambar dari perangkat.")

        opened.use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output, bufferSize = 32 * 1024)
            }
        }
    }

    private fun decodeFromFileWithFallback(file: File): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(file)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val srcW = info.size.width
                    val srcH = info.size.height
                    val longest = max(srcW, srcH)
                    if (longest > MAX_DIMENSION_PX) {
                        val ratio = MAX_DIMENSION_PX.toFloat() / longest.toFloat()
                        val targetW = (srcW * ratio).roundToInt().coerceAtLeast(1)
                        val targetH = (srcH * ratio).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "ImageDecoder failed, falling back to BitmapFactory", e)
            }
        }

        // BitmapFactory fallback (API < 28 or if ImageDecoder rejects unusual encoding)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalStateException("Format gambar tidak didukung (${bounds.outMimeType ?: "tidak dikenal"}).")
        }

        val maxSide = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxSide / (sampleSize * 2) >= MAX_DIMENSION_PX) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            ?: throw IllegalStateException("Gambar tidak valid atau gagal dibaca.")

        val orientation = try {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val rotated = rotateBitmapIfNeeded(decoded, orientation)
        if (rotated !== decoded && !decoded.isRecycled) {
            decoded.recycle()
        }
        return rotated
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
