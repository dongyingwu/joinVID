package com.joinvid.app.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class SavedMediaResult(
    val uri: Uri,
    val displayPath: String,
    val fileName: String
)

/**
 * Saves the rendered MP4 into the device's public Movies/joinVID folder using
 * MediaStore (Android 10+) or public Movies directory (Android 7–9).
 */
object MediaSaver {

    private const val SUBFOLDER = "joinVID"

    suspend fun saveToMovies(
        context: Context,
        sourceFile: File,
        requestedFileName: String
    ): Result<SavedMediaResult> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = ensureMp4Extension(requestedFileName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$SUBFOLDER")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val insertedUri = resolver.insert(collection, values)
                    ?: throw IllegalStateException("Could not create MediaStore entry for $safeName")

                try {
                    resolver.openOutputStream(insertedUri)?.use { output ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(output, bufferSize = 64 * 1024)
                        }
                    } ?: throw IllegalStateException("Could not open output stream for $safeName")

                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(insertedUri, values, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(insertedUri, null, null) }
                    throw e
                }

                SavedMediaResult(
                    uri = insertedUri,
                    displayPath = "Movies/$SUBFOLDER/$safeName",
                    fileName = safeName
                )
            } else {
                @Suppress("DEPRECATION")
                val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                val targetDir = File(moviesDir, SUBFOLDER)
                if (!targetDir.exists()) targetDir.mkdirs()

                val targetFile = uniqueFile(targetDir, safeName)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }

                val shareUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    targetFile
                )
                SavedMediaResult(
                    uri = shareUri,
                    displayPath = "Movies/$SUBFOLDER/${targetFile.name}",
                    fileName = targetFile.name
                )
            }
        }
    }

    suspend fun copyToUri(
        context: Context,
        sourceUri: Uri,
        destUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(destUri)?.use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                } ?: throw IllegalStateException("Could not open destination for writing.")
            } ?: throw IllegalStateException("Could not open exported video for reading.")
            Unit
        }
    }

    private fun ensureMp4Extension(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        val withoutExt = if (cleaned.lowercase().endsWith(".mp4")) {
            cleaned.dropLast(4)
        } else {
            cleaned
        }
        val base = withoutExt
            .take(com.joinvid.app.model.JoinUiState.MAX_OUTPUT_BASE_NAME_LENGTH)
            .trimEnd(' ', '.', '_', '-')
            .ifEmpty { "joined_video" }
        return "$base.mp4"
    }

    private fun uniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "mp4")
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$idx.$ext")
            idx++
        }
        return candidate
    }
}
