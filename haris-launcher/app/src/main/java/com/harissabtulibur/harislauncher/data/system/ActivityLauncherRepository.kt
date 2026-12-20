package com.harissabtulibur.harislauncher.data.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import com.harissabtulibur.harislauncher.data.ActivityEntryItem
import com.harissabtulibur.harislauncher.data.db.ActivityDao
import com.harissabtulibur.harislauncher.data.db.IndexedActivityEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

class ActivityLauncherRepository(
    private val context: Context,
    private val activityDao: ActivityDao
) {
    private val indexMutex = Mutex()

    @Volatile
    private var isIndexing = false

    /**
     * Indexes installed package activities incrementally into Room SQLite
     * (never keeps thousands of activities in heap RAM and never calls
     * getInstalledPackages(GET_ACTIVITIES) which crashes POCO/Xiaomi Binder IPC).
     */
    @Suppress("DEPRECATION")
    suspend fun ensureIndexedInBackground(forceRefresh: Boolean = false) = withContext(Dispatchers.IO) {
        if (isIndexing) return@withContext
        indexMutex.withLock {
            if (isIndexing) return@withContext
            if (!forceRefresh && runCatching { activityDao.count() }.getOrDefault(0) > 0) {
                return@withContext
            }
            isIndexing = true
            try {
                val pm = context.packageManager
                val appInfos = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
                    } else {
                        pm.getInstalledApplications(0)
                    }
                }.getOrDefault(emptyList())

                val batch = ArrayList<IndexedActivityEntity>(120)
                for (appInfo in appInfos) {
                    val pkgName = appInfo.packageName ?: continue
                    val appLabel = runCatching { pm.getApplicationLabel(appInfo).toString() }
                        .getOrDefault(pkgName)
                    val appLabelLower = appLabel.lowercase(Locale.ROOT)

                    val pkgInfo = runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pm.getPackageInfo(
                                pkgName,
                                PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong())
                            )
                        } else {
                            pm.getPackageInfo(pkgName, PackageManager.GET_ACTIVITIES)
                        }
                    }.getOrNull() ?: continue

                    val activities = pkgInfo.activities ?: continue
                    val total = activities.size
                    if (total == 0) continue

                    // Prioritize exported activities first; cap per giant system package for low storage/RAM
                    val sorted = activities.sortedByDescending { it.exported }.take(60)
                    for (info in sorted) {
                        val name = info.name ?: continue
                        if (name.isBlank()) continue
                        batch.add(
                            IndexedActivityEntity(
                                appLabel = appLabel,
                                appLabelLower = appLabelLower,
                                packageName = pkgName,
                                activityName = name,
                                shortNameLower = name.substringAfterLast(".").lowercase(Locale.ROOT),
                                exported = info.exported,
                                totalActivitiesInPackage = total
                            )
                        )
                    }

                    if (batch.size >= 120) {
                        runCatching { activityDao.insertAll(batch.toList()) }
                        batch.clear()
                    }
                }
                if (batch.isNotEmpty()) {
                    runCatching { activityDao.insertAll(batch) }
                }
            } catch (_: Throwable) {
                // Safe fallback on restricted ROMs
            } finally {
                isIndexing = false
            }
        }
    }

    suspend fun removePackageIndex(packageName: String) = withContext(Dispatchers.IO) {
        runCatching { activityDao.deleteByPackage(packageName) }
    }

    @Suppress("DEPRECATION")
    suspend fun searchActivities(
        rawQuery: String,
        limit: Int = 25,
        iconProvider: (String) -> Drawable? = { null }
    ): List<ActivityEntryItem> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim().lowercase(Locale.ROOT)
        val pm = context.packageManager

        try {
            // Fast path: indexed Room SQLite query (ultra low RAM)
            val rows = runCatching {
                if (query.isEmpty()) activityDao.getExportedSample(limit)
                else activityDao.searchActivities(query, limit)
            }.getOrDefault(emptyList())

            if (rows.isNotEmpty()) {
                return@withContext rows.map { row ->
                    val icon = iconProvider(row.packageName) ?: runCatching {
                        pm.getApplicationIcon(row.packageName)
                    }.getOrNull()
                    ActivityEntryItem(
                        appLabel = row.appLabel,
                        packageName = row.packageName,
                        activityName = row.activityName,
                        exported = row.exported,
                        totalActivitiesInPackage = row.totalActivitiesInPackage,
                        icon = icon
                    )
                }
            }

            // Fallback live lookup for first-run before background Room index finishes
            val appInfos = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    pm.getInstalledApplications(0)
                }
            }.getOrDefault(emptyList())

            val candidates = if (query.isEmpty()) {
                appInfos.take(15)
            } else {
                appInfos.filter { info ->
                    val label = runCatching { pm.getApplicationLabel(info).toString() }
                        .getOrDefault(info.packageName)
                    label.lowercase(Locale.ROOT).contains(query) ||
                        info.packageName.lowercase(Locale.ROOT).contains(query)
                }.take(12)
            }

            val results = mutableListOf<ActivityEntryItem>()
            for (appInfo in candidates) {
                if (results.size >= limit) break
                val pkgName = appInfo.packageName ?: continue
                val appLabel = runCatching { pm.getApplicationLabel(appInfo).toString() }
                    .getOrDefault(pkgName)
                val pkgInfo = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(
                            pkgName,
                            PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong())
                        )
                    } else {
                        pm.getPackageInfo(pkgName, PackageManager.GET_ACTIVITIES)
                    }
                }.getOrNull() ?: continue
                val list = pkgInfo.activities ?: continue
                val icon = iconProvider(pkgName) ?: runCatching { pm.getApplicationIcon(appInfo) }.getOrNull()
                for (info in list.sortedByDescending { it.exported }) {
                    val actName = info.name ?: continue
                    val matches = query.isEmpty() ||
                        appLabel.lowercase(Locale.ROOT).contains(query) ||
                        pkgName.lowercase(Locale.ROOT).contains(query) ||
                        actName.lowercase(Locale.ROOT).contains(query)
                    if (matches && (info.exported || query.isNotEmpty())) {
                        results.add(
                            ActivityEntryItem(
                                appLabel = appLabel,
                                packageName = pkgName,
                                activityName = actName,
                                exported = info.exported,
                                totalActivitiesInPackage = list.size,
                                icon = icon
                            )
                        )
                        if (results.size >= limit) break
                    }
                }
            }
            results
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Multi-step launch strategy so System Settings activities (com.android.settings),
     * WebView DevTools, and MIUI/HyperOS sub-activities open reliably instead of failing.
     */
    fun launchActivity(entry: ActivityEntryItem): Boolean {
        val component = ComponentName(entry.packageName, entry.activityName)

        // 1. Direct explicit component without forcing ACTION_MAIN (many Settings sub-pages reject ACTION_MAIN)
        val plainIntent = Intent().apply {
            this.component = component
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (runCatching { context.startActivity(plainIntent) }.isSuccess) return true

        // 2. Explicit component with ACTION_MAIN
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            this.component = component
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        if (runCatching { context.startActivity(mainIntent) }.isSuccess) return true

        // 3. Explicit component with ACTION_VIEW
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            this.component = component
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(viewIntent) }.isSuccess) return true

        // 4. Smart System Settings action fallback for com.android.settings / com.miui.securitycenter
        if (entry.packageName.contains("settings", ignoreCase = true)) {
            val mappedAction = mapSettingsActivityToAction(entry.activityName)
            if (mappedAction != null) {
                val settingsIntent = Intent(mappedAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(settingsIntent) }.isSuccess) return true
            }
            val rootSettings = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(rootSettings) }.isSuccess) return true
        }

        // 5. Try launching the parent package main intent
        val pkgLaunch = context.packageManager.getLaunchIntentForPackage(entry.packageName)
        if (pkgLaunch != null) {
            pkgLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(pkgLaunch) }.isSuccess) {
                Toast.makeText(
                    context,
                    "Sub-activity dibatasi sistem, membuka ${entry.appLabel}",
                    Toast.LENGTH_SHORT
                ).show()
                return true
            }
        }

        // 6. Final graceful fallback: open App Info
        runCatching {
            val infoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${entry.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(infoIntent)
            Toast.makeText(
                context,
                "Activity tidak diekspor, membuka Info Aplikasi",
                Toast.LENGTH_SHORT
            ).show()
        }.onFailure {
            Toast.makeText(
                context,
                "Activity tidak dapat dibuka (dibatasi sistem)",
                Toast.LENGTH_SHORT
            ).show()
        }
        return false
    }

    private fun mapSettingsActivityToAction(activityName: String): String? {
        val lower = activityName.lowercase(Locale.ROOT)
        return when {
            "wifi" in lower -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" in lower -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" in lower || "brightness" in lower -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" in lower || "audio" in lower || "volume" in lower -> Settings.ACTION_SOUND_SETTINGS
            "battery" in lower || "power" in lower -> Intent.ACTION_POWER_USAGE_SUMMARY
            "storage" in lower -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "location" in lower || "gps" in lower -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "develop" in lower -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            "security" in lower -> Settings.ACTION_SECURITY_SETTINGS
            "privacy" in lower -> "android.settings.PRIVACY_SETTINGS"
            "notif" in lower -> "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"
            "language" in lower || "locale" in lower -> Settings.ACTION_LOCALE_SETTINGS
            "date" in lower || "time" in lower -> Settings.ACTION_DATE_SETTINGS
            "accessibility" in lower -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "application" in lower || "manageapp" in lower -> Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS
            "wireless" in lower || "network" in lower -> Settings.ACTION_WIRELESS_SETTINGS
            "nfc" in lower -> Settings.ACTION_NFC_SETTINGS
            "airplane" in lower -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "wallpaper" in lower -> Intent.ACTION_SET_WALLPAPER
            "about" in lower || "deviceinfo" in lower -> Settings.ACTION_DEVICE_INFO_SETTINGS
            else -> null
        }
    }
}
