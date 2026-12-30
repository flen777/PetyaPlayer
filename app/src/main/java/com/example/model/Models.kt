package com.example.model

import android.net.Uri

/**
 * Основная модель аудио-трека в медиатеке и очереди DotDeck.
 */
data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val contentUri: Uri,
    val filePath: String? = null,
    val artworkUri: Uri? = null,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val mimeType: String = "audio/mpeg",
    val isBuiltInSample: Boolean = false
)

/**
 * Элемент текущей очереди воспроизведения (уникальный queueId позволяет
 * добавлять один и тот же трек в очередь несколько раз).
 */
data class QueueItem(
    val queueId: String,
    val track: Track
)

/**
 * Результат поиска на сайте-доноре (через Jsoup парсер).
 */
data class RemoteTrackResult(
    val id: String,
    val title: String,
    val artist: String,
    val durationText: String,
    val downloadUrl: String,
    val coverUrl: String? = null,
    val sourceLabel: String = "WEB"
)

/**
 * Состояние загрузки трека в реальном времени.
 */
enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED
}

data class DownloadTask(
    val id: String,
    val title: String,
    val artist: String,
    val url: String,
    val progress: Float = 0f,
    val bytesRead: Long = 0L,
    val totalBytes: Long = -1L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val savedPath: String? = null,
    val errorMessage: String? = null
)

/**
 * Обложка, найденная через iTunes Search API.
 */
data class CoverArtResult(
    val id: String,
    val trackName: String,
    val artistName: String,
    val collectionName: String,
    val previewUrl: String,     // 100x100 или 300x300 для сетки
    val highResUrl: String      // 600x600 для вшивания в ID3 теги
)

/**
 * Вкладки приложения.
 */
enum class AppTab(val route: String) {
    LIBRARY("library"),
    PLAYER("player"),
    DOWNLOAD("download"),
    SETTINGS("settings")
}

/**
 * Режим повтора в плеере.
 */
enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

/**
 * Событие/уведомление (Snackbar) для отображения пользователю.
 */
data class UiMessage(
    val text: String,
    val isError: Boolean = false
)

/**
 * Локальный плейлист PetyaPlayer.
 * Специальный `id = FAVORITES_ID` всегда закреплён как встроенный список «Избранное».
 */
data class Playlist(
    val id: String,
    val name: String,
    val trackIds: List<Long> = emptyList(),
    val isBuiltInFavorites: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    companion object {
        const val FAVORITES_ID = "favorites"
        const val ALL_TRACKS_FILTER = "all"
    }
}

/**
 * Режим сортировки и распределения треков в медиатеке.
 */
enum class TrackSortMode(val label: String, val shortLabel: String) {
    DATE_ADDED("По дате добавления", "ДАТА"),
    TITLE_ASC("По названию (А → Я)", "А–Я"),
    TITLE_DESC("По названию (Я → А)", "Я–А"),
    ARTIST_ASC("По исполнителю (А → Я)", "АРТ")
}

fun sortTracks(tracks: List<Track>, sortMode: TrackSortMode): List<Track> {
    return when (sortMode) {
        TrackSortMode.DATE_ADDED -> tracks
        TrackSortMode.TITLE_ASC -> tracks.sortedWith(
            compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.title.trim() }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.artist.trim() }
        )
        TrackSortMode.TITLE_DESC -> tracks.sortedWith(
            compareByDescending<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.title.trim() }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.artist.trim() }
        )
        TrackSortMode.ARTIST_ASC -> tracks.sortedWith(
            compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.artist.trim() }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title.trim() }
        )
    }
}

fun trackGroupLetter(track: Track, sortMode: TrackSortMode): String {
    val source = if (sortMode == TrackSortMode.ARTIST_ASC) track.artist else track.title
    val first = source.trim().firstOrNull() ?: return "#"
    return if (first.isLetter()) first.uppercase() else "#"
}


