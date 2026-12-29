package com.example.player

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Репозиторий локальной медиатеки устройства.
 * 1) Сканирует реальные MP3 / FLAC / M4A / OGG / WAV файлы через `MediaStore.Audio.Media`.
 * 2) Также видит локально сохраненные треки в папке `filesDir/downloads` и кэшированные обложки.
 * 3) Для первого запуска на «пустом» устройстве (или эмуляторе без MP3) умеет синтезировать
 *    настоящие проигрываемые WAV-семплы (ambient synth loops), чтобы плеер, прогресс,
 *    очередь и Halftone Dot Matrix можно было сразу проверить со звуком.
 */
class LocalAudioRepository(private val context: Context) {

    private val coversDir: File by lazy {
        File(context.filesDir, "covers").apply { mkdirs() }
    }

    private val demoDir: File by lazy {
        File(context.filesDir, "demo_samples").apply { mkdirs() }
    }

    suspend fun loadDeviceTracks(): List<Track> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Track>()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.MIME_TYPE
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 2000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        val albumArtCache = mutableMapOf<Long, Boolean>()

        runCatching {
            context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol).orEmpty().ifBlank { "Без названия" }
                    val rawArtist = cursor.getString(artistCol).orEmpty()
                    val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") "Неизвестный" else rawArtist
                    val album = cursor.getString(albumCol).orEmpty().ifBlank { "Local" }
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val albumId = cursor.getLong(albumIdCol)
                    val mime = cursor.getString(mimeCol).orEmpty().ifBlank { "audio/mpeg" }

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val customCover = getCachedCoverFile(id)
                    val artworkUri = if (customCover.exists() && customCover.length() > 100L) {
                        Uri.parse(Uri.fromFile(customCover).toString() + "?v=${customCover.lastModified()}")
                    } else {
                        val guessedAlbumArt = ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        )
                        val exists = albumArtCache.getOrPut(albumId) {
                            canOpenNonEmptyArt(guessedAlbumArt)
                        }
                        if (exists) guessedAlbumArt else null
                    }

                    result.add(
                        Track(
                            id = id,
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = durationMs,
                            contentUri = contentUri,
                            filePath = path,
                            artworkUri = artworkUri,
                            mimeType = mime,
                            isBuiltInSample = false
                        )
                    )
                }
            }
        }

        // Добавляем также файлы, сохраненные внутри app-хранилища (если MediaStore еще не успел проиндексировать)
        val appDownloads = File(context.filesDir, "downloads")
        if (appDownloads.exists()) {
            appDownloads.listFiles()?.filter { it.isFile && it.extension.lowercase() in setOf("mp3", "m4a", "wav", "ogg", "flac") }
                ?.forEach { file ->
                    val stableId = -10_000L - kotlin.math.abs(file.absolutePath.hashCode().toLong() % 1_000_000L)
                    val coverFile = getCachedCoverFile(stableId)
                    val parts = file.nameWithoutExtension.split(" - ", limit = 2)
                    val artist = if (parts.size == 2) parts[0].trim() else "Загружено"
                    val title = if (parts.size == 2) parts[1].trim() else file.nameWithoutExtension
                    result.add(
                        Track(
                            id = stableId,
                            title = title,
                            artist = artist,
                            album = "DotDeck Downloads",
                            durationMs = 0L,
                            contentUri = Uri.fromFile(file),
                            filePath = file.absolutePath,
                            artworkUri = if (coverFile.exists()) {
                                Uri.parse(Uri.fromFile(coverFile).toString() + "?v=${coverFile.lastModified()}")
                            } else null,
                            mimeType = "audio/mpeg",
                            isBuiltInSample = false
                        )
                    )
                }
        }

        result
    }

    /**
     * Создает 3 коротких настоящих WAV-файла (синтезированные lo-fi/ambient петли),
     * чтобы пользователь мог проверить работу плеера, уведомлений, очереди и Dot Matrix
     * анимации даже до загрузки своих MP3 на телефон.
     */
    suspend fun ensureBuiltInSynthSamples(): List<Track> = withContext(Dispatchers.IO) {
        val specs = listOf(
            DemoSpec(-101L, "Pulse Matrix 01", "DotDeck Synth", "DEMO_01", 110.0, 120, 12),
            DemoSpec(-102L, "Sub Zero Drift", "DotDeck Synth", "DEMO_02", 92.5, 95, 12),
            DemoSpec(-103L, "Obsidian Signal", "DotDeck Synth", "DEMO_03", 130.8, 128, 12)
        )
        specs.map { spec ->
            val file = File(demoDir, "sample_${kotlin.math.abs(spec.id)}.wav")
            if (!file.exists() || file.length() < 1000L) {
                writeAmbientWav(file, baseFreq = spec.baseFreq, bpm = spec.bpm, durationSec = spec.durationSec)
            }
            val customCover = getCachedCoverFile(spec.id)
            Track(
                id = spec.id,
                title = spec.title,
                artist = spec.artist,
                album = spec.album,
                durationMs = spec.durationSec * 1000L,
                contentUri = Uri.fromFile(file),
                filePath = file.absolutePath,
                artworkUri = if (customCover.exists()) {
                    Uri.parse(Uri.fromFile(customCover).toString() + "?v=${customCover.lastModified()}")
                } else null,
                bitrateKbps = 352,
                sampleRateHz = 22050,
                mimeType = "audio/wav",
                isBuiltInSample = true
            )
        }
    }

    fun getCachedCoverFile(trackId: Long): File = File(coversDir, "cover_$trackId.jpg")

    fun deleteCachedCover(trackId: Long) {
        runCatching {
            val f = getCachedCoverFile(trackId)
            if (f.exists()) f.delete()
        }
    }

    sealed interface DeleteTrackResult {
        data object Deleted : DeleteTrackResult
        data class NeedsConfirmation(val intentSender: IntentSender) : DeleteTrackResult
        data class Failed(val reason: String) : DeleteTrackResult
    }

    /**
     * Удаляет аудиофайл трека с устройства без запроса лишних разрешений.
     * - Для собственных файлов приложения (`file://` или загруженных через MediaStore) удаляет сразу.
     * - На Android 11+ для чужих файлов возвращает системное подтверждение `MediaStore.createDeleteRequest`.
     * - На Android 10 обрабатывает `RecoverableSecurityException`.
     */
    suspend fun deleteTrack(track: Track): DeleteTrackResult = withContext(Dispatchers.IO) {
        if (track.contentUri.scheme == "file") {
            val path = track.contentUri.path ?: track.filePath
                ?: return@withContext DeleteTrackResult.Failed("Не найден путь к файлу")
            val file = File(path)
            val deleted = !file.exists() || runCatching { file.delete() }.getOrDefault(false)
            return@withContext if (deleted) {
                if (!track.isBuiltInSample) {
                    runCatching {
                        MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
                    }
                }
                DeleteTrackResult.Deleted
            } else {
                DeleteTrackResult.Failed("Не удалось удалить файл с устройства")
            }
        }

        // MediaStore content:// URI
        try {
            val rows = context.contentResolver.delete(track.contentUri, null, null)
            if (rows > 0) {
                DeleteTrackResult.Deleted
            } else {
                // Файл мог уже отсутствовать на диске или не удалиться напрямую
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val sender = runCatching {
                        MediaStore.createDeleteRequest(
                            context.contentResolver,
                            listOf(track.contentUri)
                        ).intentSender
                    }.getOrNull()
                    if (sender != null) {
                        DeleteTrackResult.NeedsConfirmation(sender)
                    } else {
                        DeleteTrackResult.Failed("Не удалось найти файл в медиатеке")
                    }
                } else {
                    val fallbackDeleted = track.filePath?.let { p ->
                        val f = File(p)
                        !f.exists() || runCatching { f.delete() }.getOrDefault(false)
                    } ?: false
                    if (fallbackDeleted) DeleteTrackResult.Deleted
                    else DeleteTrackResult.Failed("Не удалось удалить файл")
                }
            }
        } catch (sec: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sender = runCatching {
                    MediaStore.createDeleteRequest(
                        context.contentResolver,
                        listOf(track.contentUri)
                    ).intentSender
                }.getOrNull()
                if (sender != null) {
                    DeleteTrackResult.NeedsConfirmation(sender)
                } else {
                    DeleteTrackResult.Failed("Нет прав на удаление этого файла")
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                DeleteTrackResult.NeedsConfirmation(sec.userAction.actionIntent.intentSender)
            } else {
                DeleteTrackResult.Failed("Нет прав на удаление этого файла")
            }
        } catch (e: Exception) {
            DeleteTrackResult.Failed(e.localizedMessage ?: "Ошибка удаления трека")
        }
    }

    /**
     * Проверяет, действительно ли у трека существует настоящая обложка
     * (кэш приложения, реальная картинка MediaStore или встроенный ID3-картинка-тег).
     */
    fun hasRealArtwork(track: Track): Boolean {
        val cached = getCachedCoverFile(track.id)
        if (cached.exists() && cached.length() > 100L) return true
        if (track.isBuiltInSample) return false

        val uri = track.artworkUri
        if (uri != null && canOpenNonEmptyArt(uri)) return true

        // Дополнительная проверка встроенной обложки прямо внутри аудиофайла
        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, track.contentUri)
                val pic = retriever.embeddedPicture
                pic != null && pic.size > 100
            } finally {
                retriever.release()
            }
        }.getOrDefault(false)
    }

    private fun canOpenNonEmptyArt(uri: Uri): Boolean {
        return runCatching {
            if (uri.scheme == "file") {
                val f = uri.path?.let { File(it) } ?: return false
                f.exists() && f.length() > 100L
            } else {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    // Проверяем реальное наличие байтов, если длина неизвестна читаем 1 байт
                    if (afd.length > 100L) true
                    else {
                        afd.createInputStream().use { input ->
                            val buf = ByteArray(16)
                            input.read(buf) > 0
                        }
                    }
                } ?: false
            }
        }.getOrDefault(false)
    }

    fun notifyMediaScanner(path: String) {
        MediaScannerConnection.scanFile(context, arrayOf(path), arrayOf("audio/mpeg"), null)
    }

    private data class DemoSpec(
        val id: Long,
        val title: String,
        val artist: String,
        val album: String,
        val baseFreq: Double,
        val bpm: Int,
        val durationSec: Int
    )

    private fun writeAmbientWav(file: File, baseFreq: Double, bpm: Int, durationSec: Int) {
        val sampleRate = 22050
        val totalSamples = sampleRate * durationSec
        val dataSize = totalSamples * 2
        val byteBuffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)

        // Заголовок RIFF/WAVE PCM 16-bit mono
        byteBuffer.put("RIFF".toByteArray())
        byteBuffer.putInt(36 + dataSize)
        byteBuffer.put("WAVE".toByteArray())
        byteBuffer.put("fmt ".toByteArray())
        byteBuffer.putInt(16)
        byteBuffer.putShort(1) // PCM
        byteBuffer.putShort(1) // Mono
        byteBuffer.putInt(sampleRate)
        byteBuffer.putInt(sampleRate * 2)
        byteBuffer.putShort(2)
        byteBuffer.putShort(16)
        byteBuffer.put("data".toByteArray())
        byteBuffer.putInt(dataSize)

        val beatLen = 60.0 / bpm
        val ratios = doubleArrayOf(1.0, 1.2, 1.5, 1.8)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val beatIdx = (t / beatLen).toInt()
            val beatPos = t - beatIdx * beatLen

            // Мягкий kick-импульс на каждую долю (красиво пульсирует Halftone Dot Matrix!)
            val kickEnv = exp(-beatPos * 14.0)
            val kickFreq = 48.0 + 75.0 * exp(-beatPos * 28.0)
            val kick = sin(2.0 * PI * kickFreq * beatPos) * kickEnv * 0.42

            // Минималистичный арпеджио-тон в стиле Teenage Engineering
            val step = (t / (beatLen / 2.0)).toInt() % ratios.size
            val stepPos = t % (beatLen / 2.0)
            val noteEnv = exp(-stepPos * 6.5) * 0.24
            val noteFreq = baseFreq * 2.0 * ratios[step]
            val note = (sin(2.0 * PI * noteFreq * t) + 0.3 * sin(4.0 * PI * noteFreq * t)) * noteEnv

            // Плавный fade in / fade out на краях файла
            val fadeIn = (t / 0.4).coerceIn(0.0, 1.0)
            val fadeOut = ((durationSec - t) / 0.6).coerceIn(0.0, 1.0)
            val sample = ((kick + note) * fadeIn * fadeOut).coerceIn(-0.98, 0.98)
            byteBuffer.putShort((sample * 32767.0).toInt().toShort())
        }

        FileOutputStream(file).use { out ->
            out.write(byteBuffer.array())
        }
    }
}
