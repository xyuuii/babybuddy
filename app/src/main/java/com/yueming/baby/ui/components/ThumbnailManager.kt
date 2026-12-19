package com.yueming.baby.ui.components

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.core.graphics.scale
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

internal fun videoThumbnailSize(width: Int, height: Int, maxEdge: Int): Pair<Int, Int> {
    val scale = minOf(1.0, maxEdge.toDouble() / maxOf(width, height))
    return (width * scale).roundToInt().coerceAtLeast(1) to
        (height * scale).roundToInt().coerceAtLeast(1)
}

internal fun MediaMetadataRetriever.thumbnailFrame(maxEdge: Int): Bitmap? {
    val option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        return getScaledFrameAtTime(-1L, option, maxEdge, maxEdge)
    }

    // API 26 only returns a full frame. Keep the aspect ratio and release the source.
    val frame = getFrameAtTime(-1L, option) ?: return null
    val (width, height) = videoThumbnailSize(frame.width, frame.height, maxEdge)
    if (width == frame.width && height == frame.height) return frame
    return try {
        frame.scale(width, height, filter = true)
    } finally {
        frame.recycle()
    }
}

/**
 * Generates and caches local thumbnails for grid display.
 * Full-resolution media is fetched from WebDAV only when viewing.
 * Google Photos best practice: keep only thumbnails locally.
 */
object ThumbnailManager {
    private const val THUMB_MAX_SIZE = 400
    private const val JPEG_QUALITY = 80

    fun generateThumbnail(context: Context, sourceUri: Uri, isVideo: Boolean = false): String? {
        return try {
            val thumbDir = File(context.filesDir, "thumbnails")
            if (!thumbDir.exists()) thumbDir.mkdirs()

            val bitmap: Bitmap? = if (isVideo) {
                generateVideoThumbnail(context, sourceUri)
            } else {
                generateImageThumbnail(context, sourceUri)
            }

            bitmap?.let { bmp ->
                val scaled = if (isVideo) bmp else ThumbnailUtils.extractThumbnail(
                    bmp, THUMB_MAX_SIZE, THUMB_MAX_SIZE, ThumbnailUtils.OPTIONS_RECYCLE_INPUT
                )
                try {
                    saveImportThumbnail(thumbDir) { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                    }
                } finally {
                    scaled.recycle()
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("ThumbnailManager", "Failed to generate thumbnail", e)
            null
        }
    }

    private fun generateImageThumbnail(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bitmap = try {
            decodeSampledImage { options ->
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            }
        } catch (_: SecurityException) {
            return null
        } catch (_: Exception) {
            null
        }
        if (bitmap != null) return bitmap
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.loadThumbnail(uri, Size(THUMB_MAX_SIZE, THUMB_MAX_SIZE), null)
            } else if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                // A virtual document may offer an image stream even when the original cannot be opened.
                decodeSampledImage { options ->
                    resolver.openTypedAssetFileDescriptor(uri, "image/*", null)?.use { descriptor ->
                        descriptor.createInputStream().use { BitmapFactory.decodeStream(it, null, options) }
                    }
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private inline fun decodeSampledImage(decode: (BitmapFactory.Options) -> Bitmap?): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        decode(options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        options.inSampleSize = calculateInSampleSize(options.outWidth, options.outHeight, THUMB_MAX_SIZE)
        options.inJustDecodeBounds = false
        return decode(options)
    }

    private fun generateVideoThumbnail(context: Context, uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            when (uri.scheme) {
                "content", "android.resource" -> retriever.setDataSource(context, uri)
                else -> retriever.setDataSource(uri.toString())
            }
            retriever.thumbnailFrame(THUMB_MAX_SIZE)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var size = 1
        if (height > reqSize || width > reqSize) {
            val halfH = height / 2
            val halfW = width / 2
            while (halfH / size >= reqSize && halfW / size >= reqSize) {
                size *= 2
            }
        }
        return size
    }

    fun deleteThumbnail(thumbnailPath: String?) {
        if (thumbnailPath != null) {
            try { File(thumbnailPath).delete() } catch (_: Exception) {}
        }
    }

    fun getCachedVideoThumbnail(context: android.content.Context, videoPath: String): String? {
        return try {
            val hash = videoPath.hashCode().toUInt().toString()
            val thumbDir = File(context.filesDir, "thumbnails")
            val thumbFile = File(thumbDir, "vthumb_$hash.jpg")
            if (thumbFile.exists()) thumbFile.absolutePath else null
        } catch (_: Exception) {
            null
        }
    }

    fun cacheVideoThumbnail(context: android.content.Context, videoPath: String, bitmap: Bitmap): String? {
        return try {
            val thumbDir = File(context.filesDir, "thumbnails")
            if (!thumbDir.exists()) thumbDir.mkdirs()
            val hash = videoPath.hashCode().toUInt().toString()
            val thumbFile = File(thumbDir, "vthumb_$hash.jpg")
            FileOutputStream(thumbFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            thumbFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}
