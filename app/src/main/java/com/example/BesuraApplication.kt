package com.example

import android.app.Application
import com.example.data.download.BesuraDownloadManager
import com.example.data.local.BesuraDatabase
import com.example.data.repository.BesuraMusicRepository
import com.example.data.source.BesuraBackendSourceProvider
import com.example.data.source.YouTubeAudioExtractor
import com.example.player.BesuraPlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BesuraApplication : Application() {

    lateinit var database: BesuraDatabase
        private set

    lateinit var audioExtractor: YouTubeAudioExtractor
        private set

    lateinit var sourceProvider: BesuraBackendSourceProvider
        private set

    lateinit var downloadManager: BesuraDownloadManager
        private set

    lateinit var repository: BesuraMusicRepository
        private set

    private val applicationScope = CoroutineScope(Dispatchers.IO)

    val playerController: BesuraPlayerController by lazy {
        BesuraPlayerController(this, audioExtractor).apply {
            setOnTrackPlayedListener { track ->
                applicationScope.launch {
                    repository.recordPlayedTrack(track)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        database = BesuraDatabase.getInstance(this)
        audioExtractor = YouTubeAudioExtractor()
        sourceProvider = BesuraBackendSourceProvider(audioExtractor)
        downloadManager = BesuraDownloadManager(this, database, audioExtractor)
        repository = BesuraMusicRepository(database, sourceProvider, downloadManager)
    }
}

