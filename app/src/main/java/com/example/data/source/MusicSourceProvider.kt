package com.example.data.source

import com.example.data.model.Track
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

interface MusicSourceProvider {
    val providerName: String
    suspend fun search(query: String, limit: Int = 40): Result<List<Track>>
    suspend fun getTrending(): Result<List<Track>>
    suspend fun getByGenre(genre: String, limit: Int = 30): Result<List<Track>>
    suspend fun resolveStreamUrl(track: Track): Result<String>
}

class ItunesMusicSourceProvider : MusicSourceProvider {
    override val providerName: String = "iTunes Public API"

    private val api: ItunesApiService by lazy {
        val moshi = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()

        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        Retrofit.Builder()
            .baseUrl("https://itunes.apple.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ItunesApiService::class.java)
    }

    override suspend fun search(query: String, limit: Int): Result<List<Track>> = withContext(Dispatchers.IO) {
        try {
            val response = api.searchSongs(term = query, limit = limit)
            val tracks = (response.results ?: emptyList())
                .filter { !it.previewUrl.isNullOrBlank() && !it.trackName.isNullOrBlank() }
                .map { dto -> mapDtoToTrack(dto) }
            Result.success(tracks)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getTrending(): Result<List<Track>> = withContext(Dispatchers.IO) {
        try {
            // Curated trending queries
            val trendingQueries = listOf("Top Hits 2024", "Pop Hits", "Billboards", "Global Top")
            val selectedQuery = trendingQueries.random()
            val response = api.searchSongs(term = selectedQuery, limit = 35)
            val tracks = (response.results ?: emptyList())
                .filter { !it.previewUrl.isNullOrBlank() && !it.trackName.isNullOrBlank() }
                .map { dto -> mapDtoToTrack(dto) }
            Result.success(tracks)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getByGenre(genre: String, limit: Int): Result<List<Track>> = withContext(Dispatchers.IO) {
        try {
            val response = api.searchSongs(term = genre, limit = limit)
            val tracks = (response.results ?: emptyList())
                .filter { !it.previewUrl.isNullOrBlank() && !it.trackName.isNullOrBlank() }
                .map { dto -> mapDtoToTrack(dto) }
            Result.success(tracks)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun resolveStreamUrl(track: Track): Result<String> = withContext(Dispatchers.IO) {
        if (!track.localFilePath.isNullOrBlank()) {
            return@withContext Result.success(track.localFilePath)
        }
        if (track.streamUrl.isNotBlank()) {
            return@withContext Result.success(track.streamUrl)
        }
        // Fallback search to resolve if missing
        try {
            val res = api.searchSongs(term = "${track.title} ${track.artist}", limit = 5)
            val found = res.results?.firstOrNull { !it.previewUrl.isNullOrBlank() }
            if (found != null && !found.previewUrl.isNullOrBlank()) {
                Result.success(found.previewUrl)
            } else {
                Result.failure(IllegalStateException("No stream URL available for ${track.title}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapDtoToTrack(dto: ItunesTrackDto): Track {
        val rawArtwork = dto.artworkUrl100 ?: dto.artworkUrl600 ?: ""
        // Upgrade iTunes 100x100 resolution to 600x600 for crystal-clear artwork
        val highResArtwork = if (rawArtwork.isNotBlank()) {
            rawArtwork.replace("100x100bb.jpg", "600x600bb.jpg")
                .replace("60x60bb.jpg", "600x600bb.jpg")
        } else ""

        return Track(
            id = (dto.trackId ?: dto.previewUrl.hashCode()).toString(),
            title = dto.trackName ?: "Unknown Track",
            artist = dto.artistName ?: "Unknown Artist",
            album = dto.collectionName ?: "Single",
            durationMs = dto.trackTimeMillis ?: 30000L,
            artworkUrl = highResArtwork,
            streamUrl = dto.previewUrl ?: "",
            isDownloaded = false,
            isFavorite = false,
            genre = dto.primaryGenreName ?: "Music",
            releaseDate = dto.releaseDate ?: "",
            sourceProvider = providerName
        )
    }
}
