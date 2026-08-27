package com.example.data.source

import android.util.Log
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class BesuraBackendSourceProvider(
    private val extractor: YouTubeAudioExtractor = YouTubeAudioExtractor(),
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) : MusicSourceProvider {

    override val providerName: String = "Besura Server"

    companion object {
        private const val TAG = "BesuraBackend"
        const val BACKEND_BASE_URL = "https://besura-backend-hsp3j19m9-abirhasan2257001-svgs-projects.vercel.app"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private val searchCache = ConcurrentHashMap<String, Pair<List<Track>, Long>>()
    private val SEARCH_CACHE_TTL = 15 * 60 * 1000L

    override suspend fun search(query: String, limit: Int): Result<List<Track>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext Result.success(emptyList())

        val cacheKey = "${trimmed.lowercase()}_$limit"
        val cached = searchCache[cacheKey]
        if (cached != null && (System.currentTimeMillis() - cached.second) < SEARCH_CACHE_TTL) {
            return@withContext Result.success(cached.first)
        }

        // 1. First priority: Try dedicated Besura backend search endpoints
        val backendTracks = searchBackend(trimmed, limit)
        if (backendTracks.isNotEmpty()) {
            searchCache[cacheKey] = Pair(backendTracks, System.currentTimeMillis())
            Log.d(TAG, "Successfully retrieved ${backendTracks.size} tracks from Besura Backend for '$trimmed'")
            return@withContext Result.success(backendTracks)
        }

        // 2. Fallback to direct YouTube InnerTube / Web / CDN search
        Log.d(TAG, "Backend search empty or failed, falling back to YouTube InnerTube search")
        try {
            val fallbackProvider = YouTubeMusicSourceProvider(extractor, okHttpClient)
            val fallbackResult = fallbackProvider.search(trimmed, limit)
            if (fallbackResult.isSuccess && fallbackResult.getOrThrow().isNotEmpty()) {
                val tracks = fallbackResult.getOrThrow()
                searchCache[cacheKey] = Pair(tracks, System.currentTimeMillis())
                return@withContext Result.success(tracks)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Fallback search failed: ${e.message}")
        }

        Result.failure(IllegalStateException("No songs found for '$query'"))
    }

    override suspend fun getTrending(): Result<List<Track>> = withContext(Dispatchers.IO) {
        // Try backend trending endpoint first
        val trendingEndpoints = listOf(
            "$BACKEND_BASE_URL/api/trending",
            "$BACKEND_BASE_URL/trending",
            "$BACKEND_BASE_URL/api/top",
            "$BACKEND_BASE_URL/api/search?q=trending+songs",
            "$BACKEND_BASE_URL/search?q=trending+songs"
        )

        for (endpoint in trendingEndpoints) {
            try {
                val req = Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .header("Accept", "application/json, text/plain, */*")
                    .build()

                val res = okHttpClient.newCall(req).execute()
                if (res.isSuccessful) {
                    val body = res.body?.string() ?: ""
                    val tracks = parseTracksFromJson(body)
                    if (tracks.isNotEmpty()) {
                        return@withContext Result.success(tracks)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Trending endpoint failed ($endpoint): ${e.message}")
            }
        }

        // Fallback
        val fallbackProvider = YouTubeMusicSourceProvider(extractor, okHttpClient)
        fallbackProvider.getTrending()
    }

    override suspend fun getByGenre(genre: String, limit: Int): Result<List<Track>> = withContext(Dispatchers.IO) {
        search("$genre music", limit)
    }

    override suspend fun resolveStreamUrl(track: Track): Result<String> = withContext(Dispatchers.IO) {
        if (!track.localFilePath.isNullOrBlank()) {
            return@withContext Result.success(track.localFilePath)
        }

        // 1. If track already has a valid direct streaming URL, return it
        if (isDirectAudioStreamUrl(track.streamUrl)) {
            return@withContext Result.success(track.streamUrl)
        }

        // 2. Query audio extractor for high quality stream
        val extractResult = extractor.extractAudioStream(track.id, track.title, track.artist)
        if (extractResult.isSuccess) {
            val stream = extractResult.getOrThrow()
            if (isDirectAudioStreamUrl(stream.streamUrl)) {
                return@withContext Result.success(stream.streamUrl)
            }
        }

        // 3. Query Besura backend streaming endpoint as fallback
        val backendStream = resolveStreamFromBackend(track.id, track.title, track.artist)
        if (backendStream != null && isDirectAudioStreamUrl(backendStream)) {
            Log.d(TAG, "Stream resolved from Besura backend for ${track.title}: $backendStream")
            return@withContext Result.success(backendStream)
        }

        Result.failure(IllegalStateException("Could not resolve stream URL for track: ${track.title}"))
    }

    private fun isDirectAudioStreamUrl(url: String): Boolean {
        val u = url.trim().lowercase()
        if (u.isBlank()) return false
        if (!u.startsWith("http://") && !u.startsWith("https://")) return false
        if (u.contains("youtube.com/watch") || u.contains("youtu.be/") || u.contains("music.youtube.com")) return false
        if (u.contains("itunes.apple.com") || u.contains("spotify.com") || u.contains("soundcloud.com")) return false
        return true
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val suggestionEndpoints = listOf(
            "$BACKEND_BASE_URL/api/suggestions?q=$encoded",
            "$BACKEND_BASE_URL/api/suggest?q=$encoded",
            "$BACKEND_BASE_URL/api/search/suggestions?q=$encoded",
            "$BACKEND_BASE_URL/suggestions?q=$encoded"
        )

        for (url in suggestionEndpoints) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                val res = okHttpClient.newCall(req).execute()
                if (res.isSuccessful) {
                    val body = res.body?.string() ?: ""
                    val suggestions = parseSuggestions(body)
                    if (suggestions.isNotEmpty()) return@withContext suggestions
                }
            } catch (_: Exception) {}
        }

        // Fallback to Google / YouTube suggest
        try {
            val fallbackProvider = YouTubeMusicSourceProvider(extractor, okHttpClient)
            return@withContext fallbackProvider.getSearchSuggestions(trimmed)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun searchBackend(query: String, limit: Int): List<Track> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val candidateUrls = listOf(
            "$BACKEND_BASE_URL/api/search?q=$encoded",
            "$BACKEND_BASE_URL/search?q=$encoded",
            "$BACKEND_BASE_URL/api/search?query=$encoded",
            "$BACKEND_BASE_URL/search?query=$encoded",
            "$BACKEND_BASE_URL/api/songs?q=$encoded",
            "$BACKEND_BASE_URL/api/songs?query=$encoded",
            "$BACKEND_BASE_URL/api/yt/search?q=$encoded",
            "$BACKEND_BASE_URL/api/tracks?q=$encoded"
        )

        for (url in candidateUrls) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .header("Accept", "application/json, text/plain, */*")
                    .build()

                val response = okHttpClient.newCall(request).execute()
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: continue
                    val tracks = parseTracksFromJson(body)
                    if (tracks.isNotEmpty()) {
                        Log.d(TAG, "Backend search succeeded on $url (${tracks.size} tracks)")
                        return tracks.take(limit)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Backend search attempt failed ($url): ${e.message}")
            }
        }
        return emptyList()
    }

    private fun resolveStreamFromBackend(videoId: String, title: String, artist: String): String? {
        val cleanId = videoId.replace("https://www.youtube.com/watch?v=", "")
            .replace("https://youtu.be/", "")
            .substringBefore("&")
            .substringBefore("?")
            .trim()

        val encodedId = URLEncoder.encode(cleanId, "UTF-8")
        val encodedTitle = URLEncoder.encode("$title $artist".trim(), "UTF-8")

        val candidateUrls = listOf(
            "$BACKEND_BASE_URL/api/stream?id=$encodedId",
            "$BACKEND_BASE_URL/api/stream?videoId=$encodedId",
            "$BACKEND_BASE_URL/api/stream/$encodedId",
            "$BACKEND_BASE_URL/stream?id=$encodedId",
            "$BACKEND_BASE_URL/api/play?id=$encodedId",
            "$BACKEND_BASE_URL/api/play/$encodedId",
            "$BACKEND_BASE_URL/api/song?id=$encodedId",
            "$BACKEND_BASE_URL/api/song/$encodedId",
            "$BACKEND_BASE_URL/api/stream?q=$encodedTitle",
            "$BACKEND_BASE_URL/api/download?id=$encodedId"
        )

        for (url in candidateUrls) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                    .header("Accept", "*/*")
                    .build()

                val response = okHttpClient.newCall(request).execute()
                if (response.isSuccessful) {
                    val contentType = response.header("Content-Type", "")?.lowercase() ?: ""

                    // If backend directly streams audio/video or returns audio octet-stream
                    if (contentType.startsWith("audio/") || contentType.startsWith("video/") || contentType.contains("octet-stream")) {
                        return url
                    }

                    val body = response.body?.string() ?: continue
                    val streamUrl = parseStreamUrlFromJson(body)
                    if (!streamUrl.isNullOrBlank()) {
                        return streamUrl
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Backend stream attempt failed ($url): ${e.message}")
            }
        }
        return null
    }

    private fun parseTracksFromJson(jsonString: String): List<Track> {
        val tracks = mutableListOf<Track>()
        try {
            val trimmed = jsonString.trim()
            if (trimmed.startsWith("[")) {
                val array = JSONArray(trimmed)
                parseJsonArrayToTracks(array, tracks)
            } else if (trimmed.startsWith("{")) {
                val root = JSONObject(trimmed)

                // Check common container properties: data, results, songs, items, tracks, payload
                val candidateArrays = listOf(
                    root.optJSONArray("data"),
                    root.optJSONObject("data")?.optJSONArray("results"),
                    root.optJSONObject("data")?.optJSONArray("songs"),
                    root.optJSONObject("data")?.optJSONArray("tracks"),
                    root.optJSONObject("data")?.optJSONArray("items"),
                    root.optJSONArray("results"),
                    root.optJSONArray("songs"),
                    root.optJSONArray("items"),
                    root.optJSONArray("tracks"),
                    root.optJSONArray("content")
                )

                for (arr in candidateArrays) {
                    if (arr != null && arr.length() > 0) {
                        parseJsonArrayToTracks(arr, tracks)
                        if (tracks.isNotEmpty()) break
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse JSON response: ${e.message}")
        }
        return tracks
    }

    private fun parseJsonArrayToTracks(array: JSONArray, list: MutableList<Track>) {
        for (i in 0 until array.length()) {
            try {
                val obj = array.optJSONObject(i) ?: continue
                val track = parseTrackObject(obj)
                if (track != null) {
                    list.add(track)
                }
            } catch (_: Exception) {}
        }
    }

    private fun parseTrackObject(obj: JSONObject): Track? {
        val id = obj.optString("id").ifBlank {
            obj.optString("videoId").ifBlank {
                obj.optString("songId").ifBlank {
                    obj.optString("trackId").ifBlank {
                        obj.optString("key", "")
                    }
                }
            }
        }

        val title = obj.optString("title").ifBlank {
            obj.optString("name").ifBlank {
                obj.optString("song").ifBlank {
                    obj.optString("trackName", "")
                }
            }
        }

        if (title.isBlank()) return null

        var artist = obj.optString("artist").ifBlank {
            obj.optString("artists").ifBlank {
                obj.optString("artistName").ifBlank {
                    obj.optString("author").ifBlank {
                        obj.optString("channelName").ifBlank {
                            obj.optString("uploaderName", "Unknown Artist")
                        }
                    }
                }
            }
        }

        // If artist is an array of objects or strings
        if (artist.startsWith("[") || obj.has("artists")) {
            val artistsArr = obj.optJSONArray("artists") ?: obj.optJSONArray("primaryArtists")
            if (artistsArr != null && artistsArr.length() > 0) {
                val names = mutableListOf<String>()
                for (a in 0 until artistsArr.length()) {
                    val aObj = artistsArr.optJSONObject(a)
                    if (aObj != null) {
                        val n = aObj.optString("name").ifBlank { aObj.optString("text") }
                        if (n.isNotBlank()) names.add(n)
                    } else {
                        val n = artistsArr.optString(a)
                        if (n.isNotBlank()) names.add(n)
                    }
                }
                if (names.isNotEmpty()) {
                    artist = names.joinToString(", ")
                }
            }
        }

        val album = obj.optString("album").ifBlank {
            obj.optJSONObject("album")?.optString("name") ?: "Single"
        }

        var artworkUrl = obj.optString("artworkUrl").ifBlank {
            obj.optString("thumbnail").ifBlank {
                obj.optString("image").ifBlank {
                    obj.optString("artwork").ifBlank {
                        obj.optString("poster", "")
                    }
                }
            }
        }

        // If artwork is in an array (like images array)
        if (artworkUrl.isBlank()) {
            val imagesArr = obj.optJSONArray("image") ?: obj.optJSONArray("thumbnails")
            if (imagesArr != null && imagesArr.length() > 0) {
                val lastImg = imagesArr.optJSONObject(imagesArr.length() - 1)
                artworkUrl = lastImg?.optString("url") ?: imagesArr.optString(0)
            }
        }

        val durationRaw = obj.opt("duration")
        val durationMs: Long = when (durationRaw) {
            is Number -> {
                val num = durationRaw.toLong()
                if (num < 3600) num * 1000L else num
            }
            is String -> {
                parseDurationStringToMs(durationRaw)
            }
            else -> {
                val durationSec = obj.optLong("durationInSeconds", 0L)
                if (durationSec > 0) durationSec * 1000L else 210000L
            }
        }

        var streamUrl = obj.optString("streamUrl").ifBlank {
            obj.optString("url").ifBlank {
                obj.optString("audioUrl").ifBlank {
                    obj.optString("audio_url").ifBlank {
                        obj.optString("downloadUrl", "")
                    }
                }
            }
        }

        // If downloadUrl is an array
        val downloadUrlArr = obj.optJSONArray("downloadUrl")
        if (downloadUrlArr != null && downloadUrlArr.length() > 0) {
            val best = downloadUrlArr.getJSONObject(downloadUrlArr.length() - 1)
            val l = best.optString("url").ifBlank { best.optString("link") }
            if (l.isNotBlank()) streamUrl = l
        }

        if (!isDirectAudioStreamUrl(streamUrl)) {
            streamUrl = ""
        }

        val finalId = if (id.isNotBlank()) id else (title + artist).hashCode().toString()
        val finalArtwork = if (artworkUrl.isNotBlank()) {
            artworkUrl
        } else {
            "https://i.ytimg.com/vi/$finalId/hqdefault.jpg"
        }

        return Track(
            id = finalId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = finalArtwork,
            streamUrl = streamUrl,
            isDownloaded = false,
            isFavorite = false,
            genre = obj.optString("genre", "Music"),
            releaseDate = obj.optString("year", ""),
            sourceProvider = "Besura Server"
        )
    }

    private fun parseStreamUrlFromJson(jsonString: String): String? {
        try {
            val trimmed = jsonString.trim()
            if (trimmed.startsWith("{")) {
                val root = JSONObject(trimmed)

                // Direct URL fields
                val candidateFields = listOf(
                    "url", "streamUrl", "audioUrl", "link", "stream", "directUrl", "downloadUrl", "src"
                )
                for (field in candidateFields) {
                    val v = root.optString(field)
                    if (v.isNotBlank() && (v.startsWith("http://") || v.startsWith("https://"))) {
                        return v
                    }
                }

                // Nested data/result/audio
                val nestedObjs = listOf(
                    root.optJSONObject("data"),
                    root.optJSONObject("result"),
                    root.optJSONObject("audio"),
                    root.optJSONObject("stream")
                )
                for (nested in nestedObjs) {
                    if (nested != null) {
                        for (field in candidateFields) {
                            val v = nested.optString(field)
                            if (v.isNotBlank() && (v.startsWith("http://") || v.startsWith("https://"))) {
                                return v
                            }
                        }
                    }
                }

                // If streams or formats array
                val formatsArr = root.optJSONArray("formats")
                    ?: root.optJSONArray("audioStreams")
                    ?: root.optJSONArray("downloadUrl")
                    ?: root.optJSONObject("data")?.optJSONArray("downloadUrl")

                if (formatsArr != null && formatsArr.length() > 0) {
                    for (i in formatsArr.length() - 1 downTo 0) {
                        val fmt = formatsArr.optJSONObject(i)
                        val u = fmt?.optString("url") ?: fmt?.optString("link") ?: ""
                        if (u.isNotBlank()) return u
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse stream URL from JSON: ${e.message}")
        }
        return null
    }

    private fun parseSuggestions(jsonString: String): List<String> {
        val list = mutableListOf<String>()
        try {
            val trimmed = jsonString.trim()
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i)
                    if (s.isNotBlank()) list.add(s)
                }
            } else if (trimmed.startsWith("{")) {
                val root = JSONObject(trimmed)
                val arr = root.optJSONArray("suggestions") ?: root.optJSONArray("data") ?: root.optJSONArray("results")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i)
                        if (s.isNotBlank()) list.add(s)
                    }
                }
            }
        } catch (_: Exception) {}
        return list
    }

    private fun parseDurationStringToMs(str: String): Long {
        return try {
            val parts = str.split(":")
            if (parts.size == 2) {
                val min = parts[0].toLong()
                val sec = parts[1].toLong()
                (min * 60 + sec) * 1000L
            } else if (parts.size == 3) {
                val hr = parts[0].toLong()
                val min = parts[1].toLong()
                val sec = parts[2].toLong()
                (hr * 3600 + min * 60 + sec) * 1000L
            } else {
                str.toLongOrNull()?.let { if (it < 3600) it * 1000L else it } ?: 210000L
            }
        } catch (_: Exception) {
            210000L
        }
    }
}
