package com.example.network

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import com.example.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.io.FileOutputStream

data class EmbedArtworkResult(
    val newArtworkUri: Uri,
    val embeddedIntoId3: Boolean,
    val statusMessage: String
)

/**
 * Утилита для сохранения и постоянного вшивания обложек прямо в ID3v2-теги MP3-файлов
 * с помощью библиотеки **jaudiotagger**.
 *
 * Как работает защита Android Scoped Storage:
 * - Если файл находится в доступной для записи папке (например, загружен самим DotDeck или
 *   разрешена прямая запись), `jaudiotagger` перезаписывает тег APIC внутри MP3-файла навсегда.
 * - В любом случае картинка сохраняется в локальный кэш `filesDir/covers/cover_{id}.jpg`,
 *   чтобы сразу отображаться в плеере и уведомлении Media3.
 */
class Id3ArtworkEmbedder(private val context: Context) {

    private val coversDir: File by lazy {
        File(context.filesDir, "covers").apply { mkdirs() }
    }

    suspend fun saveAndEmbedArtwork(
        track: Track,
        imageBytes: ByteArray
    ): Result<EmbedArtworkResult> = withContext(Dispatchers.IO) {
        runCatching {
            // 1. Сначала сохраняем обложку в кэш приложения для мгновенного обновления UI
            val cachedCover = File(coversDir, "cover_${track.id}.jpg")
            FileOutputStream(cachedCover).use { out ->
                out.write(imageBytes)
            }
            val uiUri = Uri.parse(Uri.fromFile(cachedCover).toString() + "?v=${System.currentTimeMillis()}")

            // 2. Пробуем вшить обложку прямо внутрь MP3-файла (ID3v2 APIC tag через jaudiotagger)
            val rawPath = track.filePath
            val isMp3 = rawPath?.lowercase()?.endsWith(".mp3") == true ||
                track.mimeType.equals("audio/mpeg", ignoreCase = true)

            if (rawPath.isNullOrBlank() || !isMp3) {
                return@runCatching EmbedArtworkResult(
                    newArtworkUri = uiUri,
                    embeddedIntoId3 = false,
                    statusMessage = if (track.isBuiltInSample) {
                        "Обложка применена к демо-треку (для MP3 вшивается в ID3)"
                    } else {
                        "Обложка сохранена в PetyaPlayer (ID3-вшивание доступно для MP3)"
                    }
                )
            }

            val audioFileOnDisk = File(rawPath)
            if (!audioFileOnDisk.exists() || !audioFileOnDisk.canWrite()) {
                return@runCatching EmbedArtworkResult(
                    newArtworkUri = uiUri,
                    embeddedIntoId3 = false,
                    statusMessage = "Обложка применена в приложении (Android ограничил прямую запись в чужой файл)"
                )
            }

            // 3. Читаем MP3 через jaudiotagger, заменяем обложку и сохраняем обратно
            val embeddedOk = runCatching {
                val audioFile = AudioFileIO.read(audioFileOnDisk)
                val tag = audioFile.tagOrCreateAndSetDefault
                val artwork = ArtworkFactory.createArtworkFromFile(cachedCover)
                tag.deleteArtworkField()
                tag.setField(artwork)
                audioFile.commit()

                // Обновляем системную медиатеку Android
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(audioFileOnDisk.absolutePath),
                    arrayOf("audio/mpeg"),
                    null
                )
                true
            }.getOrDefault(false)

            EmbedArtworkResult(
                newArtworkUri = uiUri,
                embeddedIntoId3 = embeddedOk,
                statusMessage = if (embeddedOk) {
                    "Обложка вшита прямо в ID3-теги MP3!"
                } else {
                    "Обложка сохранена в PetyaPlayer (ошибка записи ID3-тега)"
                }
            )
        }
    }
}
