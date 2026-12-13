package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

object ImageUtils {
    private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"

    suspend fun uriToCompressedDataUri(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 360,
        quality: Int = 72
    ): String? = withContext(Dispatchers.IO) {
        val bitmap = decodeScaledBitmapFromUri(context, uri, maxDimensionPx) ?: return@withContext null
        try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            var bytes = out.toByteArray()
            if (bytes.size > 68_000) {
                out.reset()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 52, out)
                bytes = out.toByteArray()
            }
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            "$DATA_URI_PREFIX$encoded"
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun decodeBitmapForAiSearch(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 768
    ): Bitmap? = withContext(Dispatchers.IO) {
        decodeScaledBitmapFromUri(context, uri, maxDimensionPx)
    }

    fun decodeDataUriToBitmap(dataUri: String): Bitmap? {
        if (!dataUri.startsWith(DATA_URI_PREFIX)) return null
        return try {
            val base64Part = dataUri.removePrefix(DATA_URI_PREFIX)
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeScaledBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int
    ): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        val origWidth = boundsOptions.outWidth
        val origHeight = boundsOptions.outHeight
        if (origWidth <= 0 || origHeight <= 0) return null

        var sampleSize = 1
        while (origWidth / sampleSize > maxDimensionPx * 2 || origHeight / sampleSize > maxDimensionPx * 2) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val sampled = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        val maxSide = max(sampled.width, sampled.height)
        if (maxSide <= maxDimensionPx) return sampled

        val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
        val targetW = (sampled.width * scale).toInt().coerceAtLeast(1)
        val targetH = (sampled.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(sampled, targetW, targetH, true)
        if (scaled !== sampled) {
            sampled.recycle()
        }
        return scaled
    }
}
