package com.harissabtulibur.harpalauncher

import android.app.Application
import android.content.ComponentCallbacks2
import com.harissabtulibur.harpalauncher.data.LauncherPreferences
import com.harissabtulibur.harpalauncher.data.db.FileDatabase
import com.harissabtulibur.harpalauncher.data.indexer.FileIndexer
import com.harissabtulibur.harpalauncher.util.AccentColorHelper
import com.harissabtulibur.harpalauncher.util.IconShapeHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class HarpaLauncherApp : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    lateinit var preferences: LauncherPreferences
        private set
    lateinit var fileDatabase: FileDatabase
        private set
    lateinit var fileIndexer: FileIndexer
        private set

    override fun onCreate() {
        super.onCreate()
        com.harissabtulibur.harpalauncher.util.ThemeManager.init(this)
        preferences = LauncherPreferences(this)
        fileDatabase = FileDatabase.getInstance(this)
        fileIndexer = FileIndexer(this, fileDatabase.fileDao())
        com.harissabtulibur.harpalauncher.system.DailyCacheCleanupWorker.scheduleDailyAt3Am(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            IconShapeHelper.clearCache()
            AccentColorHelper.clearCache()
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            IconShapeHelper.trimCache()
            AccentColorHelper.clearCache()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        IconShapeHelper.clearCache()
        AccentColorHelper.clearCache()
    }
}
