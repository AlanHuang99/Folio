package com.folio.reader

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.folio.reader.data.SettingsStore
import com.folio.reader.data.sync.SyncScheduler
import com.folio.reader.ui.theme.NightModeController
import com.folio.reader.ui.theme.ThemeMode
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@HiltAndroidApp
class FolioApp : Application(), ImageLoaderFactory {

    @Inject
    lateinit var syncScheduler: SyncScheduler

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var nightModeController: NightModeController

    override fun onCreate() {
        super.onCreate()
        val themeMode = runBlocking { ThemeMode.fromName(settingsStore.themeMode.first()) }
        nightModeController.apply(themeMode)
        // Schedule periodic sync and flush any queued read/star actions on launch.
        syncScheduler.schedulePeriodicSync()
        syncScheduler.requestSync()
    }

    // Shared Coil image loader with an on-disk cache and crossfade, so article
    // thumbnails and inline images load once and reappear instantly on scroll.
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }
            .build()
}
