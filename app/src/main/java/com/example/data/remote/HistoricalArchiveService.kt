package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class HistoricalMapItem(
    val title: String,
    val imageUrl: String,
    val descriptionUrl: String,
    val licenseName: String,
    val attribution: String,
    val mimeType: String
)

data class EncyclopediaSummary(
    val title: String,
    val extract: String,
    val sourceUrl: String,
    val thumbnailUrl: String?
)

/**
 * Fetches verified Public Domain / Creative Commons historical maps from Wikimedia Commons
 * and factual encyclopedia context from Wikipedia REST API with explicit attribution.
 */
class HistoricalArchiveService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val userAgent = "NoorStudioAndroid/1.0 (https://noorstudio.app; educational-documentary)"

    suspend fun searchHistoricalMaps(query: String, limit: Int = 8): List<HistoricalMapItem> =
        withContext(Dispatchers.IO) {
            val clean = query.trim().ifBlank { "Islamic Golden Age" }
            val encoded = URLEncoder.encode("$clean historical map", "UTF-8")
            val url = "https://commons.wikimedia.org/w/api.php" +
                "?action=query&generator=search" +
                "&gsrsearch=filetype:bitmap+$encoded" +
                "&gsrnamespace=6&gsrlimit=${limit.coerceIn(1, 15)}" +
                "&prop=imageinfo&iiprop=url|extmetadata|mime&format=json"

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Wikimedia Commons HTTP ${resp.code}")
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return@withContext emptyList()
                val items = ArrayList<HistoricalMapItem>()
                val keys = pages.keys()
                while (keys.hasNext()) {
                    val page = pages.optJSONObject(keys.next()) ?: continue
                    val rawTitle = page.optString("title").removePrefix("File:")
                    val infoArr = page.optJSONArray("imageinfo") ?: continue
                    val info = infoArr.optJSONObject(0) ?: continue
                    val imgUrl = info.optString("url")
                    val mime = info.optString("mime")
                    if (imgUrl.isBlank() || (!mime.startsWith("image/jpeg") && !mime.startsWith("image/png"))) continue

                    val meta = info.optJSONObject("extmetadata")
                    val license = meta?.optJSONObject("LicenseShortName")?.optString("value")
                        ?.replace(Regex("<[^>]*>"), "")?.trim().orEmpty()
                        .ifBlank { "Check Commons license page" }
                    val artist = meta?.optJSONObject("Artist")?.optString("value")
                        ?.replace(Regex("<[^>]*>"), "")?.trim()?.take(80).orEmpty()
                        .ifBlank { "Wikimedia Commons archive" }
                    val descUrl = info.optString("descriptionurl")

                    items.add(
                        HistoricalMapItem(
                            title = rawTitle.substringBeforeLast('.').replace('_', ' '),
                            imageUrl = imgUrl,
                            descriptionUrl = descUrl,
                            licenseName = license,
                            attribution = artist,
                            mimeType = mime
                        )
                    )
                }
                items
            }
        }

    suspend fun fetchEncyclopediaSummary(topic: String): EncyclopediaSummary? =
        withContext(Dispatchers.IO) {
            val clean = topic.trim().replace(' ', '_')
            if (clean.isBlank()) return@withContext null
            val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            val req = Request.Builder()
                .url("https://en.wikipedia.org/api/rest_v1/page/summary/$encoded")
                .header("User-Agent", userAgent)
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val json = JSONObject(resp.body?.string().orEmpty())
                val extract = json.optString("extract").trim()
                if (extract.isBlank()) return@withContext null
                val title = json.optString("title", topic)
                val pageUrl = json.optJSONObject("content_urls")
                    ?.optJSONObject("desktop")
                    ?.optString("page")
                    .orEmpty()
                val thumb = json.optJSONObject("thumbnail")?.optString("source")
                EncyclopediaSummary(
                    title = title,
                    extract = extract,
                    sourceUrl = pageUrl,
                    thumbnailUrl = thumb
                )
            }
        }

    suspend fun downloadMapImage(imageUrl: String, destFile: File): Boolean =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(imageUrl)
                .header("User-Agent", userAgent)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext false
                resp.body?.byteStream()?.use { input ->
                    destFile.outputStream().use { out -> input.copyTo(out) }
                }
                destFile.exists() && destFile.length() > 0L
            }
        }
}
