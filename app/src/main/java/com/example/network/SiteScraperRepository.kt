package com.example.network

import com.example.model.RemoteTrackResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException
import java.net.URLEncoder

/**
 * =========================================================================
 * МОДУЛЬНАЯ КОНФИГУРАЦИЯ ПАРСЕРА (Jsoup + OkHttp)
 * =========================================================================
 *
 * Чтобы подключить свой музыкальный сайт-донор, просто поменяйте значения ниже
 * (или вставьте URL сайта прямо в настройках вкладки «Поиск»):
 *
 * 1) `baseUrl` — главный адрес сайта (например: "https://example-music.site").
 * 2) `searchUrlTemplate` — шаблон URL поиска, где `{query}` заменится на текст запроса.
 *    Пример: "https://example-music.site/search?q={query}"
 * 3) CSS-селекторы (можно легко узнать в Chrome на ПК -> F12 -> Инспектор):
 *    - `itemSelector`         — контейнер одного трека в списке результатов
 *    - `titleSelector`        — элемент с названием трека
 *    - `artistSelector`       — элемент с именем исполнителя
 *    - `durationSelector`     — элемент с длительностью (например, "03:42")
 *    - `downloadLinkSelector` — тег `<a>` со ссылкой на `.mp3` в атрибуте `href` (или `data-url`)
 *    - `coverSelector`        — необязательный тег `<img>` с обложкой
 */
data class SiteScraperConfig(
    val sourceName: String = "DONOR_SITE",
    val baseUrl: String = "",
    val searchUrlTemplate: String = "{base}/search?q={query}",
    val itemSelector: String = ".track-item, article.track, li.song",
    val titleSelector: String = ".track-title, .title, h3",
    val artistSelector: String = ".track-artist, .artist, .author",
    val durationSelector: String = ".duration, .time",
    val downloadLinkSelector: String = "a[href$=.mp3], a.download, [data-url]",
    val coverSelector: String = "img"
)

/**
 * Модульный репозиторий для поиска треков на веб-страницах с помощью **OkHttp + Jsoup**.
 *
 * По умолчанию, пока пользователь не указал свой `baseUrl`, также поддерживает
 * прямой поиск 30-секундных превью через iTunes Search API (абсолютно легально и работает
 * «из коробки» для проверки загрузчика, прогресс-бара и сохранения в папку Music!).
 */
class SiteScraperRepository(
    private val okHttpClient: OkHttpClient
) {

    /**
     * Парсинг произвольного сайта-донора по конфигурации `SiteScraperConfig`.
     */
    suspend fun searchOnDonorSite(
        query: String,
        config: SiteScraperConfig
    ): Result<List<RemoteTrackResult>> = withContext(Dispatchers.IO) {
        val cleanBase = config.baseUrl.trim().trimEnd('/')
        if (cleanBase.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Укажите URL сайта-донора в поле выше или в SiteScraperConfig.kt")
            )
        }
        val safeBase = if (cleanBase.startsWith("https://")) cleanBase
        else if (cleanBase.startsWith("http://")) cleanBase.replaceFirst("http://", "https://")
        else "https://$cleanBase"

        runCatching {
            val encodedQuery = URLEncoder.encode(query.trim(), "UTF-8")
            val targetUrl = config.searchUrlTemplate
                .replace("{base}", safeBase)
                .replace("{query}", encodedQuery)

            val request = Request.Builder()
                .url(targetUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
                )
                .build()

            val html = okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Сайт вернул ошибку HTTP ${response.code}")
                }
                response.body?.string().orEmpty()
            }

            // Разбираем HTML-документ через Jsoup с базовым URL для автодополнения относительных ссылок
            val doc = Jsoup.parse(html, safeBase)
            val elements = doc.select(config.itemSelector)

            elements.mapIndexedNotNull { idx, element ->
                val linkEl = element.selectFirst(config.downloadLinkSelector) ?: return@mapIndexedNotNull null
                val rawHref = linkEl.attr("abs:href")
                    .ifBlank { linkEl.attr("abs:data-url") }
                    .ifBlank { linkEl.attr("data-url") }
                if (rawHref.isBlank()) return@mapIndexedNotNull null

                val title = element.selectFirst(config.titleSelector)?.text()?.trim()
                    .orEmpty().ifBlank { "Track ${idx + 1}" }
                val artist = element.selectFirst(config.artistSelector)?.text()?.trim()
                    .orEmpty().ifBlank { config.sourceName }
                val duration = element.selectFirst(config.durationSelector)?.text()?.trim()
                    .orEmpty().ifBlank { "--:--" }
                val cover = element.selectFirst(config.coverSelector)?.attr("abs:src")
                    ?.takeIf { it.isNotBlank() }

                RemoteTrackResult(
                    id = "donor_${idx}_${rawHref.hashCode()}",
                    title = title,
                    artist = artist,
                    durationText = duration,
                    downloadUrl = rawHref,
                    coverUrl = cover,
                    sourceLabel = "JSOUP"
                )
            }
        }
    }

    /**
     * Встроенный тестовый источник (iTunes Search API -> аудио-превью M4A).
     * Позволяет новичку сразу проверить поиск, прогресс-бар скачивания,
     * сохранение файла и добавление в плеер, еще до настройки своего сайта.
     */
    suspend fun searchBuiltInPreviews(query: String): Result<List<RemoteTrackResult>> =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            if (cleanQuery.isBlank()) return@withContext Result.success(emptyList())

            runCatching {
                val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
                val url = "https://itunes.apple.com/search?term=$encoded&entity=song&limit=10"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "DotDeck-Android/1.0")
                    .build()

                val jsonText = okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Ошибка поиска: HTTP ${response.code}")
                    }
                    response.body?.string().orEmpty()
                }

                val root = org.json.JSONObject(jsonText)
                val arr = root.optJSONArray("results") ?: return@runCatching emptyList()
                val out = mutableListOf<RemoteTrackResult>()

                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val previewUrl = obj.optString("previewUrl")
                    if (previewUrl.isBlank()) continue
                    val art = obj.optString("artworkUrl100").replace("100x100bb", "300x300bb")
                    out.add(
                        RemoteTrackResult(
                            id = "preview_${obj.optLong("trackId", i.toLong())}",
                            title = obj.optString("trackName", "Unknown"),
                            artist = obj.optString("artistName", "Unknown"),
                            durationText = "0:30 PREVIEW",
                            downloadUrl = previewUrl,
                            coverUrl = art.takeIf { it.isNotBlank() },
                            sourceLabel = "PREVIEW"
                        )
                    )
                }
                out
            }
        }
}
