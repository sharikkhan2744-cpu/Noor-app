package com.example.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object FileExportHelper {

    fun mediaDir(context: Context): File =
        File(context.filesDir, "media").apply { mkdirs() }

    fun exportsDir(context: Context): File =
        File(context.filesDir, "exports").apply { mkdirs() }

    fun saveBitmapPng(context: Context, bitmap: Bitmap, prefix: String = "img"): File {
        val file = File(mediaDir(context), "${prefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    fun saveTextExport(context: Context, content: String, fileName: String): File {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(exportsDir(context), safeName)
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    /**
     * Saves rendered MP4 directly into Android Gallery / Movies/IslamicStudioAI using MediaStore
     * (zero broad storage permissions required).
     */
    suspend fun saveVideoToDownloads(
        context: Context,
        videoFile: File,
        displayTitle: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (!videoFile.exists() || videoFile.length() == 0L) {
                return@withContext Result.failure(IllegalArgumentException("Rendered video file not found."))
            }
            val cleanBase = displayTitle
                .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
                .trim('_')
                .ifBlank { "islamic_studio_video" }
                .take(48)
            val fileName = "${cleanBase}_${System.currentTimeMillis()}.mp4"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(
                        MediaStore.Video.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_MOVIES}/IslamicStudioAI"
                    )
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Unable to create MediaStore video entry."))

                resolver.openOutputStream(uri)?.use { out ->
                    videoFile.inputStream().use { input -> input.copyTo(out) }
                } ?: return@withContext Result.failure(IllegalStateException("Unable to open MediaStore stream."))

                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success("Movies/IslamicStudioAI/$fileName")
            } else {
                val moviesDir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
                    "IslamicStudioAI"
                ).apply { mkdirs() }
                val dest = File(moviesDir, fileName)
                videoFile.copyTo(dest, overwrite = true)
                Result.success(dest.absolutePath)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String = "Share Export") {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun shareText(context: Context, title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format("%.1f MB", mb)
        return String.format("%.2f GB", mb / 1024.0)
    }

    fun calculateLocalStorageBytes(context: Context): Long {
        val mediaBytes = mediaDir(context).walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val exportBytes = exportsDir(context).walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return mediaBytes + exportBytes
    }
}
