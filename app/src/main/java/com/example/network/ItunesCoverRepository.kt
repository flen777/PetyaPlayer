package com.example.network

import com.example.model.CoverArtResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/**
 * Клиент бесплатного официального API **iTunes Search API** для поиска обложек альбомов и синглов.
 * Ключ API не требуется.
 *
 * Запрос: https://itunes.apple.com/search?term=<запрос>&entity=song&limit=15
 */
class ItunesCoverRepository(private val okHttpClient: OkHttpClient) {

    suspend fun searchCovers(query: String): Result<List<CoverArtResult>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext Result.success(emptyList())

        runCatching {
            val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
                .addQueryParameter("term", cleanQuery)
                .addQueryParameter("entity", "song")
                .addQueryParameter("limit", "15")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "DotDeck-Android/1.0")
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Ошибка iTunes API: HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val items = json.optJSONArray("results") ?: return@use emptyList()

                val results = mutableListOf<CoverArtResult>()
                val seenArtwork = mutableSetOf<String>()

                for (i in 0 until items.length()) {
                    val obj = items.optJSONObject(i) ?: continue
                    val artwork100 = obj.optString("artworkUrl100")
                    if (artwork100.isBlank()) continue

                    // Увеличиваем разрешение обложки со 100x100 до 300x300 (сетка) и 600x600 (ID3 теги)
                    val previewUrl = artwork100.replace("100x100bb", "300x300bb")
                    val highResUrl = artwork100.replace("100x100bb", "600x600bb")

                    if (!seenArtwork.add(highResUrl)) continue

                    results.add(
                        CoverArtResult(
                            id = obj.optLong("trackId", i.toLong()).toString(),
                            trackName = obj.optString("trackName", "Unknown"),
                            artistName = obj.optString("artistName", "Unknown"),
                            collectionName = obj.optString("collectionName", ""),
                            previewUrl = previewUrl,
                            highResUrl = highResUrl
                        )
                    )
                }
                results
            }
        }
    }

    /**
     * Скачивает выбранную картинку обложки как массив байтов.
     */
    suspend fun downloadCoverBytes(imageUrl: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(imageUrl)
                .header("User-Agent", "DotDeck-Android/1.0")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Не удалось скачать обложку: HTTP ${response.code}")
                }
                response.body?.bytes() ?: throw IOException("Пустой ответ сервера")
            }
        }
    }
}
