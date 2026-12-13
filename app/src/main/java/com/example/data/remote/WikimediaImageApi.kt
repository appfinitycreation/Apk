package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

data class WebImageResult(
    val pageId: Long,
    val title: String,
    val thumbUrl: String,
    val fullUrl: String,
    val artist: String,
    val licenseName: String
)

@Serializable
data class WikimediaResponse(
    val query: WikimediaQuery? = null
)

@Serializable
data class WikimediaQuery(
    val pages: Map<String, WikimediaPage>? = null
)

@Serializable
data class WikimediaPage(
    val pageid: Long = 0,
    val title: String = "",
    val imageinfo: List<WikimediaImageInfo>? = null
)

@Serializable
data class WikimediaImageInfo(
    val url: String? = null,
    val thumburl: String? = null,
    val mime: String? = null,
    val extmetadata: Map<String, WikimediaMetaValue>? = null
)

@Serializable
data class WikimediaMetaValue(
    val value: String? = null
)

class WebImageRepository {
    private val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "SmartWhiteboardAndroid/1.0 (https://smartwhiteboard.app)")
                .build()
            chain.proceed(req)
        }
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun search(query: String): Result<List<WebImageResult>> = withContext(Dispatchers.IO) {
        try {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
            val url = "https://commons.wikimedia.org/w/api.php".toHttpUrl().newBuilder()
                .addQueryParameter("action", "query")
                .addQueryParameter("generator", "search")
                .addQueryParameter("gsrsearch", "$trimmed filetype:bitmap")
                .addQueryParameter("gsrnamespace", "6")
                .addQueryParameter("gsrlimit", "20")
                .addQueryParameter("prop", "imageinfo")
                .addQueryParameter("iiprop", "url|mime|extmetadata")
                .addQueryParameter("iiurlwidth", "480")
                .addQueryParameter("format", "json")
                .build()

            val req = Request.Builder().url(url).build()
            val bodyStr = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${resp.code}"))
                }
                resp.body?.string() ?: return@withContext Result.failure(Exception("Empty response"))
            }
            val response = json.decodeFromString<WikimediaResponse>(bodyStr)
            val pages = response.query?.pages?.values.orEmpty()
            val results = pages.mapNotNull { page ->
                val info = page.imageinfo?.firstOrNull() ?: return@mapNotNull null
                val mime = info.mime.orEmpty()
                if (!mime.startsWith("image/jpeg") && !mime.startsWith("image/png") && !mime.startsWith("image/webp")) {
                    return@mapNotNull null
                }
                val thumb = info.thumburl ?: info.url ?: return@mapNotNull null
                val full = info.url ?: thumb
                val rawArtist = info.extmetadata?.get("Artist")?.value.orEmpty()
                    .replace(Regex("<[^>]*>"), "").trim().ifBlank { "Wikimedia Commons Contributor" }
                val license = info.extmetadata?.get("LicenseShortName")?.value.orEmpty()
                    .replace(Regex("<[^>]*>"), "").trim().ifBlank { "Creative Commons" }
                WebImageResult(
                    pageId = page.pageid,
                    title = page.title.removePrefix("File:").substringBeforeLast("."),
                    thumbUrl = thumb,
                    fullUrl = full,
                    artist = rawArtist.take(60),
                    licenseName = license
                )
            }
            Result.success(results)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadImageBytes(url: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "SmartWhiteboardAndroid/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${resp.code}"))
                }
                val bytes = resp.body?.bytes() ?: return@withContext Result.failure(Exception("Empty image body"))
                Result.success(bytes)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
