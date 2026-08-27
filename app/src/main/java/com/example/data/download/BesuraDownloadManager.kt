package com.example.data.download

import android.content.Context
import com.example.data.local.BesuraDatabase
import com.example.data.local.DownloadEntity
import com.example.data.local.TrackEntity
import com.example.data.model.Track
import com.example.data.source.YouTubeAudioExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

data class DownloadProgress(
    val trackId: String,
    val progress: Int, // 0 - 100
    val isDownloading: Boolean,
    val isCompleted: Boolean,
    val isFailed: Boolean = false,
    val errorMessage: String? = null
)

class BesuraDownloadManager(
    private val context: Context,
    private val database: BesuraDatabase,
    private val audioExtractor: YouTubeAudioExtractor = YouTubeAudioExtractor()
) {
    private val client = OkHttpClient.Builder().build()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _downloadProgressMap = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val downloadProgressMap: StateFlow<Map<String, DownloadProgress>> = _downloadProgressMap.asStateFlow()

    private val downloadDir: File by lazy {
        File(context.filesDir, "audio_downloads").apply {
            if (!exists()) {
                mkdirs()
            }
        }
    }

    fun downloadTrack(track: Track) {
        if (activeJobs.containsKey(track.id)) return // already downloading

        val job = scope.launch {
            val trackDao = database.trackDao()
            val downloadDao = database.downloadDao()

            updateState(track.id, DownloadProgress(track.id, 0, isDownloading = true, isCompleted = false))

            // Resolve stream URL if needed
            var streamUrl = track.streamUrl
            if (streamUrl.isBlank() || streamUrl.contains("itunes.apple.com")) {
                val extractResult = audioExtractor.extractAudioStream(track.id, track.title, track.artist)
                if (extractResult.isSuccess) {
                    streamUrl = extractResult.getOrThrow().streamUrl
                }
            }

            if (streamUrl.isBlank()) {
                updateState(
                    track.id,
                    DownloadProgress(
                        track.id,
                        0,
                        isDownloading = false,
                        isCompleted = false,
                        isFailed = true,
                        errorMessage = "Could not extract audio stream for download"
                    )
                )
                return@launch
            }

            val readyTrack = track.copy(streamUrl = streamUrl)
            val existingEntity = TrackEntity.fromTrack(readyTrack)
            trackDao.insertTrack(existingEntity)

            downloadDao.insertOrUpdate(
                DownloadEntity(
                    trackId = track.id,
                    status = "DOWNLOADING",
                    progress = 0,
                    localFilePath = ""
                )
            )

            val extension = if (streamUrl.contains(".mp3")) "mp3" else "m4a"
            val tempFile = File(downloadDir, "${track.id}_temp.$extension")
            val targetFile = File(downloadDir, "${track.id}.$extension")

            try {
                val request = Request.Builder()
                    .url(streamUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                    .header("Referer", "https://www.youtube.com/")
                    .build()
                val response = client.newCall(request).execute()

                if (!response.isSuccessful) {
                    throw IllegalStateException("Download failed with HTTP ${response.code}")
                }

                val body = response.body ?: throw IllegalStateException("Empty response body")
                val contentLength = body.contentLength()

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8 * 1024)
                        var bytesRead: Int
                        var totalRead = 0L
                        var lastReportedProgress = 0

                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            totalRead += bytesRead

                            if (contentLength > 0) {
                                val progress = ((totalRead * 100) / contentLength).toInt().coerceIn(0, 100)
                                if (progress > lastReportedProgress) {
                                    lastReportedProgress = progress
                                    updateState(
                                        track.id,
                                        DownloadProgress(track.id, progress, isDownloading = true, isCompleted = false)
                                    )
                                }
                            }
                        }
                        output.flush()
                    }
                }

                // Atomic rename
                if (tempFile.exists()) {
                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                    tempFile.renameTo(targetFile)
                }

                val localUri = targetFile.absolutePath
                trackDao.updateDownloadStatus(track.id, isDownloaded = true, localPath = localUri)
                downloadDao.insertOrUpdate(
                    DownloadEntity(
                        trackId = track.id,
                        status = "COMPLETED",
                        progress = 100,
                        localFilePath = localUri,
                        totalBytes = targetFile.length(),
                        downloadedBytes = targetFile.length()
                    )
                )

                updateState(
                    track.id,
                    DownloadProgress(track.id, 100, isDownloading = false, isCompleted = true)
                )
            } catch (e: Exception) {
                if (tempFile.exists()) {
                    tempFile.delete()
                }
                downloadDao.insertOrUpdate(
                    DownloadEntity(
                        trackId = track.id,
                        status = "FAILED",
                        progress = 0,
                        errorMessage = e.message
                    )
                )
                updateState(
                    track.id,
                    DownloadProgress(
                        track.id,
                        0,
                        isDownloading = false,
                        isCompleted = false,
                        isFailed = true,
                        errorMessage = e.localizedMessage
                    )
                )
            } finally {
                activeJobs.remove(track.id)
            }
        }

        activeJobs[track.id] = job
    }

    suspend fun removeDownloadedTrack(trackId: String) = withContext(Dispatchers.IO) {
        activeJobs[trackId]?.cancel()
        activeJobs.remove(trackId)

        val file1 = File(downloadDir, "$trackId.m4a")
        val file2 = File(downloadDir, "$trackId.mp3")
        if (file1.exists()) file1.delete()
        if (file2.exists()) file2.delete()

        database.trackDao().updateDownloadStatus(trackId, isDownloaded = false, localPath = null)
        database.downloadDao().deleteDownload(trackId)

        val currentMap = _downloadProgressMap.value.toMutableMap()
        currentMap.remove(trackId)
        _downloadProgressMap.value = currentMap
    }

    private fun updateState(trackId: String, progress: DownloadProgress) {
        val currentMap = _downloadProgressMap.value.toMutableMap()
        currentMap[trackId] = progress
        _downloadProgressMap.value = currentMap
    }
}
