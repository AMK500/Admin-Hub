package com.alladmin.hub

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import com.alladmin.hub.data.local.AppDatabase
import com.alladmin.hub.data.local.AppPreferences
import com.alladmin.hub.data.remote.ApkDownloader
import com.alladmin.hub.data.remote.GitHubUpdateService
import com.alladmin.hub.data.remote.SiteMetadataFetcher
import com.alladmin.hub.data.repository.SiteRepository
import com.alladmin.hub.worker.UpdateCheckWorker

class AdminHubApp : Application(), ImageLoaderFactory {

    lateinit var database: AppDatabase
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var siteRepository: SiteRepository
        private set
    lateinit var updateService: GitHubUpdateService
        private set
    lateinit var apkDownloader: ApkDownloader
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        preferences = AppPreferences(this)
        siteRepository = SiteRepository(
            context = this,
            siteDao = database.siteDao(),
            metadataFetcher = SiteMetadataFetcher(this)
        )
        updateService = GitHubUpdateService()
        apkDownloader = ApkDownloader(this)

        UpdateCheckWorker.createNotificationChannel(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(SvgDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }
}
