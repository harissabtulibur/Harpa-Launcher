package com.harissabtulibur.harislauncher

import android.app.Application
import com.harissabtulibur.harislauncher.data.LauncherPreferences
import com.harissabtulibur.harislauncher.data.db.FileDatabase
import com.harissabtulibur.harislauncher.data.indexer.FileIndexer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class HarisLauncherApp : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    lateinit var preferences: LauncherPreferences
        private set
    lateinit var fileDatabase: FileDatabase
        private set
    lateinit var fileIndexer: FileIndexer
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = LauncherPreferences(this)
        fileDatabase = FileDatabase.getInstance(this)
        fileIndexer = FileIndexer(this, fileDatabase.fileDao())
    }
}
