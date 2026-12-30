package com.example.player

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private val Context.statsDataStore: DataStore<Preferences> by preferencesDataStore(name = "petyaplayer_stats")

data class TrackListeningStat(
    val trackId: Long,
    val title: String,
    val artist: String,
    val playCount: Int,
    val listeningMs: Long,
    val lastPlayedMs: Long
)

data class ArtistListeningStat(
    val artist: String,
    val playCount: Int,
    val listeningMs: Long
)

data class ListeningStatsSnapshot(
    val totalListeningMs: Long = 0L,
    val totalPlays: Int = 0,
    val streakDays: Int = 0,
    val lastSessionDate: String = "",
    val topTracks: List<TrackListeningStat> = emptyList(),
    val topArtists: List<ArtistListeningStat> = emptyList(),
    val uniqueTracksCount: Int = 0
)

/**
 * Локальное хранилище статистики прослушиваний PetyaPlayer (100% на устройстве, без интернета).
 * Сохраняет общее время, количество запусков, серию дней подряд, топ треков и топ артистов.
 */
class ListeningStatsRepository(private val context: Context) {

    private val KEY_STATS_JSON = stringPreferencesKey("stats_json")
    private val MAX_STORED_TRACKS = 150

    val statsFlow: Flow<ListeningStatsSnapshot> = context.statsDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            decodeStats(prefs[KEY_STATS_JSON]).toSnapshot()
        }

    suspend fun recordTrackStarted(trackId: Long, title: String, artist: String) {
        if (title.isBlank()) return
        val now = System.currentTimeMillis()
        val today = formatDateKey(now)

        mutate { raw ->
            val updatedStreak = computeNextStreak(raw.lastSessionDate, raw.streakDays, today)
            val cleanArtist = artist.trim().ifBlank { "Неизвестный" }
            val existing = raw.tracks[trackId]
            val nextTrack = if (existing != null) {
                existing.copy(
                    title = title,
                    artist = cleanArtist,
                    playCount = existing.playCount + 1,
                    lastPlayedMs = now
                )
            } else {
                TrackListeningStat(
                    trackId = trackId,
                    title = title,
                    artist = cleanArtist,
                    playCount = 1,
                    listeningMs = 0L,
                    lastPlayedMs = now
                )
            }
            val map = raw.tracks.toMutableMap().apply { put(trackId, nextTrack) }
            trimTrackMap(map)
            raw.copy(
                totalPlays = raw.totalPlays + 1,
                streakDays = updatedStreak,
                lastSessionDate = today,
                tracks = map
            )
        }
    }

    suspend fun recordListeningDelta(trackId: Long, title: String, artist: String, deltaMs: Long) {
        if (deltaMs <= 0L || title.isBlank()) return
        val safeDelta = deltaMs.coerceAtMost(30_000L)
        val now = System.currentTimeMillis()
        val today = formatDateKey(now)

        mutate { raw ->
            val updatedStreak = computeNextStreak(raw.lastSessionDate, raw.streakDays, today)
            val cleanArtist = artist.trim().ifBlank { "Неизвестный" }
            val existing = raw.tracks[trackId]
            val nextTrack = if (existing != null) {
                existing.copy(
                    title = title,
                    artist = cleanArtist,
                    listeningMs = existing.listeningMs + safeDelta,
                    lastPlayedMs = now
                )
            } else {
                TrackListeningStat(
                    trackId = trackId,
                    title = title,
                    artist = cleanArtist,
                    playCount = 1,
                    listeningMs = safeDelta,
                    lastPlayedMs = now
                )
            }
            val map = raw.tracks.toMutableMap().apply { put(trackId, nextTrack) }
            trimTrackMap(map)
            raw.copy(
                totalListeningMs = raw.totalListeningMs + safeDelta,
                streakDays = updatedStreak,
                lastSessionDate = today,
                tracks = map
            )
        }
    }

    suspend fun clearStats() {
        context.statsDataStore.edit { prefs ->
            prefs.remove(KEY_STATS_JSON)
        }
    }

    private data class RawStats(
        val totalListeningMs: Long = 0L,
        val totalPlays: Int = 0,
        val streakDays: Int = 0,
        val lastSessionDate: String = "",
        val tracks: Map<Long, TrackListeningStat> = emptyMap()
    ) {
        fun toSnapshot(): ListeningStatsSnapshot {
            val allTracks = tracks.values.toList()
            val topTracks = allTracks
                .sortedWith(compareByDescending<TrackListeningStat> { it.playCount }.thenByDescending { it.listeningMs })
                .take(15)

            val artistAgg = mutableMapOf<String, Pair<Int, Long>>()
            allTracks.forEach { t ->
                val cur = artistAgg[t.artist] ?: (0 to 0L)
                artistAgg[t.artist] = (cur.first + t.playCount) to (cur.second + t.listeningMs)
            }
            val topArtists = artistAgg.entries
                .map { (name, pair) -> ArtistListeningStat(name, pair.first, pair.second) }
                .sortedWith(compareByDescending<ArtistListeningStat> { it.listeningMs }.thenByDescending { it.playCount })
                .take(8)

            return ListeningStatsSnapshot(
                totalListeningMs = totalListeningMs,
                totalPlays = totalPlays,
                streakDays = streakDays,
                lastSessionDate = lastSessionDate,
                topTracks = topTracks,
                topArtists = topArtists,
                uniqueTracksCount = allTracks.size
            )
        }
    }

    private suspend fun mutate(transform: (RawStats) -> RawStats) {
        context.statsDataStore.edit { prefs ->
            val current = decodeStats(prefs[KEY_STATS_JSON])
            val updated = transform(current)
            prefs[KEY_STATS_JSON] = encodeStats(updated)
        }
    }

    private fun trimTrackMap(map: MutableMap<Long, TrackListeningStat>) {
        if (map.size <= MAX_STORED_TRACKS) return
        val toRemove = map.values
            .sortedWith(compareBy<TrackListeningStat> { it.playCount }.thenBy { it.lastPlayedMs })
            .take(map.size - MAX_STORED_TRACKS)
        toRemove.forEach { map.remove(it.trackId) }
    }

    private fun computeNextStreak(lastDate: String, currentStreak: Int, today: String): Int {
        if (lastDate == today) return currentStreak.coerceAtLeast(1)
        if (lastDate.isBlank()) return 1
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val prevMs = runCatching { fmt.parse(lastDate)?.time }.getOrNull() ?: return 1
        val todayMs = runCatching { fmt.parse(today)?.time }.getOrNull() ?: return 1
        val diffDays = TimeUnit.MILLISECONDS.toDays(todayMs - prevMs)
        return when {
            diffDays == 1L -> (currentStreak.coerceAtLeast(1)) + 1
            diffDays == 0L -> currentStreak.coerceAtLeast(1)
            else -> 1
        }
    }

    private fun formatDateKey(timeMs: Long): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timeMs))
    }

    private fun decodeStats(raw: String?): RawStats {
        if (raw.isNullOrBlank()) return RawStats()
        return runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("tracks") ?: JSONArray()
            val map = mutableMapOf<Long, TrackListeningStat>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optLong("id")
                map[id] = TrackListeningStat(
                    trackId = id,
                    title = o.optString("title", "Без названия"),
                    artist = o.optString("artist", "Неизвестный"),
                    playCount = o.optInt("plays", 0),
                    listeningMs = o.optLong("ms", 0L),
                    lastPlayedMs = o.optLong("last", 0L)
                )
            }
            RawStats(
                totalListeningMs = root.optLong("totalMs", 0L),
                totalPlays = root.optInt("totalPlays", 0),
                streakDays = root.optInt("streak", 0),
                lastSessionDate = root.optString("lastDate", ""),
                tracks = map
            )
        }.getOrDefault(RawStats())
    }

    private fun encodeStats(s: RawStats): String {
        val arr = JSONArray()
        s.tracks.values.forEach { t ->
            arr.put(
                JSONObject()
                    .put("id", t.trackId)
                    .put("title", t.title)
                    .put("artist", t.artist)
                    .put("plays", t.playCount)
                    .put("ms", t.listeningMs)
                    .put("last", t.lastPlayedMs)
            )
        }
        return JSONObject()
            .put("totalMs", s.totalListeningMs)
            .put("totalPlays", s.totalPlays)
            .put("streak", s.streakDays)
            .put("lastDate", s.lastSessionDate)
            .put("tracks", arr)
            .toString()
    }
}
