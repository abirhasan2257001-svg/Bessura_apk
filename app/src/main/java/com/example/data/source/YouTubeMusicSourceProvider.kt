package com.example.data.source

import android.util.Log
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

class YouTubeMusicSourceProvider(
    private val extractor: YouTubeAudioExtractor = YouTubeAudioExtractor(),
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) : MusicSourceProvider {

    override val providerName: String = "YouTube"

    companion object {
        private const val TAG = "YouTubeSourceProvider"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val PIPED_SEARCH_INSTANCES = listOf(
            "https://pipedapi.kavin.rocks",
            "https://api.piped.privacydev.net",
            "https://piped-api.privacy.com.de",
            "https://api.piped.projectsegfau.lt",
            "https://pipedapi.drgns.space",
            "https://pa.il.ax"
        )

        private val INVIDIOUS_SEARCH_INSTANCES = listOf(
            "https://invidious.nerdvpn.de",
            "https://inv.tux.pizza",
            "https://invidious.drgns.space",
            "https://yewtu.be"
        )
    }

    // Cache search queries for 15 minutes for instantaneous repeat searches
    private val searchCache = ConcurrentHashMap<String, Pair<List<Track>, Long>>()
    private val SEARCH_CACHE_TTL = 15 * 60 * 1000L

    override suspend fun search(query: String, limit: Int): Result<List<Track>> = withContext(Dispatchers.IO) {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isBlank()) {
            return@withContext Result.success(emptyList())
        }

        val cacheKey = "${trimmedQuery.lowercase()}_$limit"
        val cached = searchCache[cacheKey]
        if (cached != null && (System.currentTimeMillis() - cached.second) < SEARCH_CACHE_TTL) {
            return@withContext Result.success(cached.first)
        }

        // 1. Primary: Direct YouTube InnerTube Search API (super fast, direct Google CDN, returns full song metadata)
        try {
            val innerTubeResults = searchInnerTube(trimmedQuery, limit)
            if (innerTubeResults.isNotEmpty()) {
                searchCache[cacheKey] = Pair(innerTubeResults, System.currentTimeMillis())
                Log.d(TAG, "Direct YouTube InnerTube search returned ${innerTubeResults.size} tracks for '$trimmedQuery'")
                return@withContext Result.success(innerTubeResults)
            }
        } catch (e: Exception) {
            Log.w(TAG, "InnerTube search failed for '$trimmedQuery': ${e.message}")
        }

        // 2. Secondary: Direct YouTube Web HTML Scraper (No API key needed, never rate-limited)
        try {
            val webResults = searchYouTubeWeb(trimmedQuery, limit)
            if (webResults.isNotEmpty()) {
                searchCache[cacheKey] = Pair(webResults, System.currentTimeMillis())
                Log.d(TAG, "YouTube Web search returned ${webResults.size} tracks for '$trimmedQuery'")
                return@withContext Result.success(webResults)
            }
        } catch (e: Exception) {
            Log.w(TAG, "YouTube Web search failed for '$trimmedQuery': ${e.message}")
        }

        // 3. Fallback: Concurrent race across Piped and Invidious instances
        val fallbackResults = raceSearchMirrors(trimmedQuery, limit)
        if (fallbackResults.isNotEmpty()) {
            searchCache[cacheKey] = Pair(fallbackResults, System.currentTimeMillis())
            Log.d(TAG, "Mirror search returned ${fallbackResults.size} tracks for '$trimmedQuery'")
            return@withContext Result.success(fallbackResults)
        }

        Result.failure(IllegalStateException("No songs found for '$query'"))
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.trim().isBlank()) return@withContext emptyList()
        try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&q=$encoded"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                .build()

            val response = okHttpClient.newCall(request).execute()
            if (!response.isSuccessful) return@withContext emptyList()

            val body = response.body?.string() ?: return@withContext emptyList()
            // Format: window.google.ac.h(["query",[["suggestion1",0],["suggestion2",0]]])
            val jsonStart = body.indexOf('(')
            val jsonEnd = body.lastIndexOf(')')
            if (jsonStart != -1 && jsonEnd != -1 && jsonEnd > jsonStart) {
                val jsonText = body.substring(jsonStart + 1, jsonEnd)
                val arr = JSONArray(jsonText)
                if (arr.length() >= 2) {
                    val suggestionsArr = arr.getJSONArray(1)
                    val list = mutableListOf<String>()
                    for (i in 0 until suggestionsArr.length()) {
                        val item = suggestionsArr.getJSONArray(i)
                        val text = item.getString(0)
                        if (text.isNotBlank()) list.add(text)
                    }
                    return@withContext list
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Suggestion fetch failed: ${e.message}")
        }
        emptyList()
    }

    override suspend fun getTrending(): Result<List<Track>> = withContext(Dispatchers.IO) {
        val trendingQueries = listOf(
            "Today's Top Hits 2024",
            "Billboard Hot 100",
            "Global Top 50 Songs",
            "Pop Music Hits 2024",
            "Trending Music Official Audio"
        )
        val selected = trendingQueries.random()
        search(selected, limit = 30)
    }

    override suspend fun getByGenre(genre: String, limit: Int): Result<List<Track>> = withContext(Dispatchers.IO) {
        val query = if (genre.lowercase().contains("song") || genre.lowercase().contains("music")) {
            genre
        } else {
            "$genre music top hits"
        }
        search(query, limit = limit)
    }

    override suspend fun resolveStreamUrl(track: Track): Result<String> = withContext(Dispatchers.IO) {
        if (!track.localFilePath.isNullOrBlank()) {
            return@withContext Result.success(track.localFilePath)
        }
        if (track.streamUrl.isNotBlank() && (track.streamUrl.startsWith("http://") || track.streamUrl.startsWith("https://")) && !track.streamUrl.contains("itunes.apple.com")) {
            return@withContext Result.success(track.streamUrl)
        }

        val extractResult = extractor.extractAudioStream(track.id, track.title, track.artist)
        extractResult.map { it.streamUrl }
    }

    suspend fun extractFullStream(videoId: String, title: String = "", artist: String = ""): Result<ExtractedAudioStream> {
        return extractor.extractAudioStream(videoId, title, artist)
    }

    // ----------------------------------------------------
    // Method 1: YouTube InnerTube Android/iOS Client Search
    // ----------------------------------------------------
    private fun searchInnerTube(query: String, limit: Int): List<Track> {
        val payload = JSONObject().apply {
            val clientJson = JSONObject().apply {
                put("clientName", "ANDROID")
                put("clientVersion", "19.09.37")
                put("hl", "en")
                put("gl", "US")
                put("androidSdkVersion", 34)
            }
            put("context", JSONObject().apply { put("client", clientJson) })
            put("query", query)
        }

        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("User-Agent", "com.google.android.youtube/19.09.37 (Linux; U; Android 14; en_US; Pixel 7 Pro)")
            .header("Content-Type", "application/json")
            .header("Origin", "https://www.youtube.com")
            .build()

        val response = okHttpClient.newCall(request).execute()
        if (!response.isSuccessful) return emptyList()

        val bodyStr = response.body?.string() ?: return emptyList()
        val root = JSONObject(bodyStr)

        val tracks = mutableListOf<Track>()
        parseInnerTubeSearchResults(root, tracks, limit)
        return tracks
    }

    private fun parseInnerTubeSearchResults(root: JSONObject, outList: MutableList<Track>, limit: Int) {
        try {
            val contents = root.optJSONObject("contents")
                ?.optJSONObject("twoColumnSearchResultsRenderer")
                ?.optJSONObject("primaryContents")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents")

            val sectionItems = if (contents != null) {
                contents
            } else {
                root.optJSONObject("contents")
                    ?.optJSONObject("sectionListRenderer")
                    ?.optJSONArray("contents")
            } ?: return

            for (i in 0 until sectionItems.length()) {
                val section = sectionItems.getJSONObject(i)
                val itemSection = section.optJSONObject("itemSectionRenderer") ?: continue
                val items = itemSection.optJSONArray("contents") ?: continue

                for (j in 0 until items.length()) {
                    if (outList.size >= limit) return
                    val renderItem = items.getJSONObject(j)
                    val videoRenderer = renderItem.optJSONObject("videoRenderer")
                        ?: renderItem.optJSONObject("compactVideoRenderer")
                        ?: renderItem.optJSONObject("musicResponsiveListItemRenderer")
                        ?: continue

                    val videoId = videoRenderer.optString("videoId")
                    if (videoId.isNotBlank() && videoId.length in 8..15) {
                        val titleText = extractText(videoRenderer.optJSONObject("title")) ?: "Unknown Track"
                        val ownerText = extractText(videoRenderer.optJSONObject("ownerText"))
                            ?: extractText(videoRenderer.optJSONObject("shortBylineText"))
                            ?: extractText(videoRenderer.optJSONObject("longBylineText"))
                            ?: "YouTube Artist"

                        val lengthText = extractText(videoRenderer.optJSONObject("lengthText")) ?: ""
                        val durationMs = parseDurationText(lengthText)

                        outList.add(
                            Track(
                                id = videoId,
                                title = cleanTitle(titleText),
                                artist = cleanArtist(ownerText),
                                album = "YouTube Music",
                                durationMs = durationMs,
                                artworkUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                                streamUrl = "",
                                isDownloaded = false,
                                isFavorite = false,
                                genre = "YouTube",
                                sourceProvider = providerName
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error parsing InnerTube results: ${e.message}")
        }
    }

    // ----------------------------------------------------
    // Method 2: YouTube Web HTML initialData Search
    // ----------------------------------------------------
    private fun searchYouTubeWeb(query: String, limit: Int): List<Track> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.youtube.com/results?search_query=$encoded"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val response = okHttpClient.newCall(request).execute()
        if (!response.isSuccessful) return emptyList()

        val html = response.body?.string() ?: return emptyList()

        // Extract ytInitialData json from html
        val pattern = Pattern.compile("var ytInitialData\\s*=\\s*(\\{.+?\\});<")
        val matcher = pattern.matcher(html)
        if (matcher.find()) {
            val jsonStr = matcher.group(1) ?: return emptyList()
            val root = JSONObject(jsonStr)
            val tracks = mutableListOf<Track>()
            parseInnerTubeSearchResults(root, tracks, limit)
            return tracks
        }
        return emptyList()
    }

    // ----------------------------------------------------
    // Method 3: Fallback Race Across Piped and Invidious
    // ----------------------------------------------------
    private suspend fun raceSearchMirrors(query: String, limit: Int): List<Track> = coroutineScope {
        val tasks = mutableListOf<kotlinx.coroutines.Deferred<List<Track>?>>()

        for (piped in PIPED_SEARCH_INSTANCES.take(3)) {
            tasks.add(
                async(Dispatchers.IO) {
                    withTimeoutOrNull(3000) {
                        try {
                            searchPiped(piped, query, limit)
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            )
        }

        for (invidious in INVIDIOUS_SEARCH_INSTANCES.take(2)) {
            tasks.add(
                async(Dispatchers.IO) {
                    withTimeoutOrNull(3000) {
                        try {
                            searchInvidious(invidious, query, limit)
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            )
        }

        for (task in tasks) {
            val list = task.await()
            if (!list.isNullOrEmpty()) {
                return@coroutineScope list
            }
        }
        emptyList()
    }

    private fun searchPiped(baseUrl: String, query: String, limit: Int): List<Track> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "$baseUrl/search?q=$encoded&filter=music_songs"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            .header("Accept", "application/json")
            .build()

        val response = okHttpClient.newCall(request).execute()
        if (!response.isSuccessful) return emptyList()

        val bodyStr = response.body?.string() ?: return emptyList()
        val json = JSONObject(bodyStr)
        val items = json.optJSONArray("items") ?: return emptyList()

        val tracks = mutableListOf<Track>()
        for (i in 0 until items.length()) {
            if (tracks.size >= limit) break
            val item = items.getJSONObject(i)
            val rawUrl = item.optString("url", "")
            val videoId = if (rawUrl.startsWith("/watch?v=")) {
                rawUrl.removePrefix("/watch?v=")
            } else {
                rawUrl.substringAfter("v=").substringBefore("&")
            }

            if (videoId.isNotBlank()) {
                val title = item.optString("title", "Unknown Track")
                val uploaderName = item.optString("uploaderName", "YouTube Artist")
                val durationSec = item.optLong("duration", 0L)
                val durationMs = if (durationSec > 0) durationSec * 1000L else 180000L

                tracks.add(
                    Track(
                        id = videoId,
                        title = cleanTitle(title),
                        artist = cleanArtist(uploaderName),
                        album = "YouTube Music",
                        durationMs = durationMs,
                        artworkUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                        streamUrl = "",
                        isDownloaded = false,
                        isFavorite = false,
                        genre = "YouTube",
                        sourceProvider = providerName
                    )
                )
            }
        }
        return tracks
    }

    private fun searchInvidious(baseUrl: String, query: String, limit: Int): List<Track> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "$baseUrl/api/v1/search?q=$encoded&type=video"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            .header("Accept", "application/json")
            .build()

        val response = okHttpClient.newCall(request).execute()
        if (!response.isSuccessful) return emptyList()

        val bodyStr = response.body?.string() ?: return emptyList()
        val array = JSONArray(bodyStr)

        val tracks = mutableListOf<Track>()
        for (i in 0 until array.length()) {
            if (tracks.size >= limit) break
            val item = array.getJSONObject(i)
            val videoId = item.optString("videoId")
            if (videoId.isNotBlank()) {
                val title = item.optString("title", "Unknown Track")
                val author = item.optString("author", "YouTube Artist")
                val lengthSec = item.optLong("lengthSeconds", 0L)
                val durationMs = if (lengthSec > 0) lengthSec * 1000L else 180000L

                tracks.add(
                    Track(
                        id = videoId,
                        title = cleanTitle(title),
                        artist = cleanArtist(author),
                        album = "YouTube Music",
                        durationMs = durationMs,
                        artworkUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                        streamUrl = "",
                        isDownloaded = false,
                        isFavorite = false,
                        genre = "YouTube",
                        sourceProvider = providerName
                    )
                )
            }
        }
        return tracks
    }

    private fun extractText(jsonObj: JSONObject?): String? {
        if (jsonObj == null) return null
        val simple = jsonObj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = jsonObj.optJSONArray("runs")
        if (runs != null && runs.length() > 0) {
            val sb = StringBuilder()
            for (i in 0 until runs.length()) {
                sb.append(runs.getJSONObject(i).optString("text", ""))
            }
            return sb.toString()
        }
        return null
    }

    private fun parseDurationText(text: String): Long {
        if (text.isBlank()) return 180000L
        val parts = text.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 180000L
        }
    }

    private fun cleanTitle(title: String): String {
        return title
            .replace(Regex("\\[.*?\\]"), "")
            .replace(Regex("\\(Official.*?\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\(Audio\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\(Lyric.*?\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\(Music Video\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\(Video\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\(HD\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\(HQ\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\(4K.*?\\)", RegexOption.IGNORE_CASE), "")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .trim()
    }

    private fun cleanArtist(artist: String): String {
        return artist
            .replace(" - Topic", "")
            .replace("VEVO", "")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .trim()
    }
}
