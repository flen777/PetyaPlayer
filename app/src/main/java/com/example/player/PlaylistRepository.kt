package com.example.player

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.Playlist
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

private val Context.playlistsDataStore: DataStore<Preferences> by preferencesDataStore(name = "petyaplayer_playlists")

/**
 * Локальное хранилище плейлистов PetyaPlayer на базе Jetpack DataStore.
 * Сохраняет все пользовательские плейлисты и список «Избранное» между перезапусками.
 */
class PlaylistRepository(private val context: Context) {

    private val KEY_PLAYLISTS_JSON = stringPreferencesKey("playlists_json")

    val playlistsFlow: Flow<List<Playlist>> = context.playlistsDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            decodePlaylists(prefs[KEY_PLAYLISTS_JSON])
        }

    suspend fun createPlaylist(name: String, initialTrackId: Long? = null): Playlist? {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return null

        val created = Playlist(
            id = UUID.randomUUID().toString(),
            name = cleanName.take(40),
            trackIds = if (initialTrackId != null) listOf(initialTrackId) else emptyList(),
            isBuiltInFavorites = false
        )
        mutate { list -> list + created }
        return created
    }

    suspend fun renamePlaylist(playlistId: String, newName: String) {
        val cleanName = newName.trim().take(40)
        if (cleanName.isBlank() || playlistId == Playlist.FAVORITES_ID) return
        mutate { list ->
            list.map { if (it.id == playlistId) it.copy(name = cleanName) else it }
        }
    }

    suspend fun deletePlaylist(playlistId: String) {
        if (playlistId == Playlist.FAVORITES_ID) return
        mutate { list -> list.filterNot { it.id == playlistId } }
    }

    suspend fun toggleTrackInPlaylist(playlistId: String, trackId: Long): Boolean {
        var added = false
        mutate { list ->
            list.map { playlist ->
                if (playlist.id != playlistId) {
                    playlist
                } else if (trackId in playlist.trackIds) {
                    added = false
                    playlist.copy(trackIds = playlist.trackIds.filterNot { it == trackId })
                } else {
                    added = true
                    playlist.copy(trackIds = playlist.trackIds + trackId)
                }
            }
        }
        return added
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: Long) {
        mutate { list ->
            list.map { playlist ->
                if (playlist.id == playlistId) {
                    playlist.copy(trackIds = playlist.trackIds.filterNot { it == trackId })
                } else playlist
            }
        }
    }

    suspend fun removeTrackFromAllPlaylists(trackId: Long) {
        mutate { list ->
            list.map { playlist ->
                if (trackId in playlist.trackIds) {
                    playlist.copy(trackIds = playlist.trackIds.filterNot { it == trackId })
                } else playlist
            }
        }
    }

    suspend fun toggleFavorite(trackId: Long): Boolean {
        return toggleTrackInPlaylist(Playlist.FAVORITES_ID, trackId)
    }

    private suspend fun mutate(transform: (List<Playlist>) -> List<Playlist>) {
        context.playlistsDataStore.edit { prefs ->
            val current = decodePlaylists(prefs[KEY_PLAYLISTS_JSON])
            val updated = ensureFavoritesFirst(transform(current))
            prefs[KEY_PLAYLISTS_JSON] = encodePlaylists(updated)
        }
    }

    private fun ensureFavoritesFirst(list: List<Playlist>): List<Playlist> {
        val fav = list.find { it.id == Playlist.FAVORITES_ID }
            ?: Playlist(
                id = Playlist.FAVORITES_ID,
                name = "Избранное",
                isBuiltInFavorites = true,
                createdAtMs = 0L
            )
        val others = list.filterNot { it.id == Playlist.FAVORITES_ID }
        return listOf(fav.copy(name = "Избранное", isBuiltInFavorites = true)) + others
    }

    private fun decodePlaylists(raw: String?): List<Playlist> {
        if (raw.isNullOrBlank()) return ensureFavoritesFirst(emptyList())
        val parsed = runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<Playlist>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                if (id.isBlank()) continue
                val name = obj.optString("name", "Плейлист")
                val idsArr = obj.optJSONArray("trackIds") ?: JSONArray()
                val ids = mutableListOf<Long>()
                for (j in 0 until idsArr.length()) {
                    ids.add(idsArr.optLong(j))
                }
                out.add(
                    Playlist(
                        id = id,
                        name = name,
                        trackIds = ids,
                        isBuiltInFavorites = id == Playlist.FAVORITES_ID,
                        createdAtMs = obj.optLong("createdAtMs", 0L)
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
        return ensureFavoritesFirst(parsed)
    }

    private fun encodePlaylists(list: List<Playlist>): String {
        val arr = JSONArray()
        list.forEach { p ->
            val ids = JSONArray()
            p.trackIds.forEach { ids.put(it) }
            val obj = JSONObject()
                .put("id", p.id)
                .put("name", p.name)
                .put("trackIds", ids)
                .put("createdAtMs", p.createdAtMs)
            arr.put(obj)
        }
        return arr.toString()
    }
}
