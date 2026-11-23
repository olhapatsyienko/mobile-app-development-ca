package com.olha.ca1

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream

// gallery content uris often cannot be drawn with setImageURI, and the read
// permission ends when the add screen closes. a copy in app storage stays readable.
object TrailImages {
    private const val FOLDER = "trail-images"
    private const val MAX_SIZE = 1280

    fun keep(context: Context, source: Uri): Uri? {
        val folder = File(context.filesDir, FOLDER)
        val existing = source.path?.let { File(it).canonicalFile }
        if (source.scheme == "file" && existing != null && existing.parentFile == folder.canonicalFile && existing.exists()) {
            return source
        }
        if (!folder.exists() && !folder.mkdirs()) return null

        val dest = File(folder, "${System.currentTimeMillis()}.jpg")
        return try {
            open(context, source)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return null
            if (dest.length() == 0L) {
                dest.delete()
                null
            } else {
                Uri.fromFile(dest)
            }
        } catch (_: Exception) {
            dest.delete()
            null
        }
    }

    fun load(context: Context, uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open(context, uri)?.use { stream ->
                BitmapFactory.decodeStream(BufferedInputStream(stream), null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / sample > MAX_SIZE || bounds.outHeight / sample > MAX_SIZE) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            open(context, uri)?.use { stream ->
                BitmapFactory.decodeStream(BufferedInputStream(stream), null, options)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun open(context: Context, uri: Uri) = when (uri.scheme) {
        "file" -> uri.path?.let { path ->
            val file = File(path)
            if (file.exists()) file.inputStream() else null
        }
        else -> context.contentResolver.openInputStream(uri)
    }
}
