package com.mthtamim.nexusdownloader

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Application entry point.
 *
 * Hilt is initialised here. The app also supplies WorkManager's
 * configuration so @HiltWorker workers (DownloadWorker, UIDT path) can be
 * injected. yt-dlp is NOT initialised here on purpose: YtDlp.init() starts
 * the embedded CPython runtime and belongs in YtDlpAndroidAdapter, which
 * initialises it lazily on first use, off the main thread.
 */
@HiltAndroidApp
class NexusApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
