package com.harissabtulibur.harpalauncher.data.indexer

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.harissabtulibur.harpalauncher.HarpaLauncherApp
import java.util.concurrent.TimeUnit

class FileIndexWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HarpaLauncherApp ?: return Result.success()
        return runCatching {
            val settings = app.preferences.getSettings()
            if (!settings.fileSearchEnabled) {
                return Result.success()
            }
            app.fileIndexer.indexAllMedia(
                allowedFolders = settings.indexedFolders,
                safTreeUris = settings.safStorageTreeUris
            )
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "harpa_periodic_file_index"
        private const val ONETIME_WORK_NAME = "harpa_onetime_file_index"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val periodicRequest = PeriodicWorkRequestBuilder<FileIndexWorker>(
                6, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(
                        PERIODIC_WORK_NAME,
                        ExistingPeriodicWorkPolicy.KEEP,
                        periodicRequest
                    )
            }
        }

        fun enqueueOneTimeIfNeeded(context: Context, replace: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<FileIndexWorker>().build()
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(
                        ONETIME_WORK_NAME,
                        if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                        request
                    )
            }
        }
    }
}
