package com.example.network

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.model.DownloadStatus
import com.example.model.DownloadTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

/**
 * Менеджер загрузок с отображением прогресса в реальном времени.
 * Сохраняет файлы в системную папку `Music/DotDeck/` (через Scoped Storage `MediaStore`
 * на Android 10+ — без необходимости запрашивать широкие разрешения на память!),
 * а если система не даёт записать туда, сохраняет в личную папку приложения `filesDir/downloads`.
 */
class TrackDownloadManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val onDownloadCompleted: () -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    fun enqueueDownload(title: String, artist: String, url: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return

        val taskId = UUID.randomUUID().toString()
        val task = DownloadTask(
            id = taskId,
            title = title.ifBlank { "Track" },
            artist = artist.ifBlank { "DotDeck" },
            url = cleanUrl,
            status = DownloadStatus.QUEUED
        )
        _tasks.update { listOf(task) + it }

        scope.launch {
            runDownload(task)
        }
    }

    fun removeTask(id: String) {
        _tasks.update { list -> list.filterNot { it.id == id } }
    }

    private fun runDownload(task: DownloadTask) {
        updateTask(task.id) { it.copy(status = DownloadStatus.DOWNLOADING, progress = 0f, errorMessage = null) }

        val tempFile = File(context.cacheDir, "dl_${task.id}.tmp")
        try {
            val request = Request.Builder()
                .url(task.url)
                .header("User-Agent", "DotDeck-Android/1.0")
                .build()

            val ext = guessExtension(task.url)
            val mimeType = if (ext == "m4a") "audio/mp4" else "audio/mpeg"
            val safeName = sanitizeFilename("${task.artist} - ${task.title}") + ".$ext"

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Пустой ответ сервера")
                val totalBytes = body.contentLength()
                var readTotal = 0L
                var lastEmitTime = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8192)
                        var n: Int
                        while (input.read(buffer).also { n = it } != -1) {
                            output.write(buffer, 0, n)
                            readTotal += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime > 120L || readTotal == totalBytes) {
                                lastEmitTime = now
                                val progress = if (totalBytes > 0) {
                                    (readTotal.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else 0.35f
                                updateTask(task.id) {
                                    it.copy(
                                        progress = progress,
                                        bytesRead = readTotal,
                                        totalBytes = totalBytes
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Перемещаем файл в постоянную папку Music/DotDeck (MediaStore) или fallback app storage
            val savedPath = saveToMusicLibrary(tempFile, safeName, mimeType, task.title, task.artist)
            tempFile.delete()

            updateTask(task.id) {
                it.copy(
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    savedPath = savedPath
                )
            }
            onDownloadCompleted()
        } catch (e: Exception) {
            tempFile.delete()
            updateTask(task.id) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    errorMessage = e.localizedMessage ?: "Ошибка загрузки"
                )
            }
        }
    }

    private fun saveToMusicLibrary(
        source: File,
        displayName: String,
        mimeType: String,
        title: String,
        artist: String
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val savedUri = runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Audio.Media.TITLE, title)
                    put(MediaStore.Audio.Media.ARTIST, artist)
                    put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/DotDeck")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("MediaStore insert failed")
                resolver.openOutputStream(uri)?.use { out ->
                    source.inputStream().use { inp -> inp.copyTo(out) }
                } ?: error("OutputStream null")
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Music/DotDeck/$displayName"
            }.getOrNull()
            if (savedUri != null) return savedUri
        }

        // Резервный вариант (гарантированно работает на всех версиях Android без разрешений)
        val appDir = File(context.filesDir, "downloads").apply { mkdirs() }
        val dest = File(appDir, displayName)
        source.copyTo(dest, overwrite = true)
        MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mimeType), null)
        return dest.absolutePath
    }

    private fun updateTask(id: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
    }

    private fun guessExtension(url: String): String {
        val clean = url.substringBefore('?').lowercase()
        return when {
            clean.endsWith(".m4a") -> "m4a"
            clean.endsWith(".flac") -> "flac"
            clean.endsWith(".wav") -> "wav"
            clean.endsWith(".ogg") -> "ogg"
            else -> "mp3"
        }
    }

    private fun sanitizeFilename(raw: String): String {
        return raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(72).ifBlank { "track" }
    }
}
