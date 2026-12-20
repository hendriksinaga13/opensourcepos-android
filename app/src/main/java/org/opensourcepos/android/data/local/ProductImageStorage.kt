package org.opensourcepos.android.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class CropRect(
    val left: Int,
    val top: Int,
    val size: Int
)

/**
 * Penyimpanan foto produk offline lokal: otomatis center-crop kotak 512x512 & kompres JPEG 82%
 * ke internal storage (filesDir/product_images/) tanpa library eksternal.
 */
object ProductImageStorage {

    private const val DIR_NAME = "product_images"
    private const val TARGET_SIZE_PX = 512
    private const val JPEG_QUALITY = 82

    fun computeCenterCropRect(width: Int, height: Int): CropRect {
        val side = minOf(width, height).coerceAtLeast(1)
        val left = ((width - side) / 2).coerceAtLeast(0)
        val top = ((height - side) / 2).coerceAtLeast(0)
        return CropRect(left = left, top = top, size = side)
    }

    suspend fun saveFromUri(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val minDim = minOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        var sampleSize = 1
        while (minDim / (sampleSize * 2) >= TARGET_SIZE_PX) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalArgumentException("Gagal membaca gambar dari galeri")
        saveProcessedBitmap(context, decoded)
    }

    suspend fun saveFromBitmap(context: Context, bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        saveProcessedBitmap(context, bitmap)
    }

    private fun saveProcessedBitmap(context: Context, source: Bitmap): String {
        val crop = computeCenterCropRect(source.width, source.height)
        val cropped = Bitmap.createBitmap(source, crop.left, crop.top, crop.size, crop.size)
        val scaled = if (cropped.width != TARGET_SIZE_PX) {
            Bitmap.createScaledBitmap(cropped, TARGET_SIZE_PX, TARGET_SIZE_PX, true)
        } else {
            cropped
        }
        val dir = File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }
        val file = File(dir, "item_${UUID.randomUUID().toString().take(12)}.jpg")
        FileOutputStream(file).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        if (scaled !== cropped) scaled.recycle()
        if (cropped !== source) cropped.recycle()
        return file.absolutePath
    }

    fun deleteImage(path: String) {
        if (path.isBlank()) return
        runCatching {
            val f = File(path)
            if (f.exists()) f.delete()
        }
    }
}
