package dev.velo.downloader

import android.app.Application
import dev.velo.downloader.data.db.BrowserDao
import dev.velo.downloader.data.db.VeloDatabase
import dev.velo.downloader.data.prefs.VeloPreferences
import dev.velo.downloader.data.repo.DownloadRepository
import dev.velo.downloader.engine.DownloadEngineCoordinator
import dev.velo.downloader.extensions.ExtensionRegistry
import dev.velo.downloader.service.ScheduledDownloadWorker
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class VeloApp : Application() {
    lateinit var okHttpClient: OkHttpClient
        private set
    lateinit var repository: DownloadRepository
        private set
    lateinit var extensions: ExtensionRegistry
        private set
    lateinit var coordinator: DownloadEngineCoordinator
        private set
    lateinit var browserDao: BrowserDao
        private set

    override fun onCreate() {
        super.onCreate()
        okHttpClient = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        val db = VeloDatabase.getInstance(this)
        val prefs = VeloPreferences(this)
        browserDao = db.browserDao()
        repository = DownloadRepository(db.downloadDao(), prefs)
        extensions = ExtensionRegistry(this, repository, okHttpClient)
        coordinator = DownloadEngineCoordinator(this, repository, extensions, okHttpClient)

        ScheduledDownloadWorker.schedulePeriodicExtensionUpdates(this)
    }
}
