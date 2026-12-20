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

                val batch = ArrayList<IndexedActivityEntity>(140)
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

                    // Capture ALL Settings activities (e.g. DataSaver, ReduceBrightColors/Ekstra Redup, ScreenZoom)
                    val cap = if (pkgName.contains("settings", ignoreCase = true)) 220 else 80
                    val sorted = activities.sortedByDescending { it.exported }.take(cap)

                    for (info in sorted) {
                        val name = info.name ?: continue
                        if (name.isBlank()) continue
                        val rawActLabel = runCatching { info.loadLabel(pm)?.toString()?.trim().orEmpty() }.getOrDefault("")
                        val cleanActLabel = rawActLabel.ifBlank {
                            name.substringAfterLast(".").substringAfterLast("$")
                        }
                        batch.add(
                            IndexedActivityEntity(
                                appLabel = appLabel,
                                appLabelLower = appLabelLower,
                                activityLabel = cleanActLabel,
                                activityLabelLower = cleanActLabel.lowercase(Locale.ROOT),
                                packageName = pkgName,
                                activityName = name,
                                shortNameLower = name.substringAfterLast(".").lowercase(Locale.ROOT),
                                exported = info.exported,
                                totalActivitiesInPackage = total
                            )
                        )
                    }

                    if (batch.size >= 140) {
                        runCatching { activityDao.insertAll(batch.toList()) }
                        batch.clear()
                    }
                }
                if (batch.isNotEmpty()) {
                    runCatching { activityDao.insertAll(batch) }
                }
            } catch (_: Throwable) {
                // Safe fallback on MIUI/HyperOS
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
        limit: Int = 30,
        iconProvider: (String) -> Drawable? = { null }
    ): List<ActivityEntryItem> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim().lowercase(Locale.ROOT)
        val pm = context.packageManager

        try {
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
                        activityLabel = row.activityLabel,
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
                    val actLabel = runCatching { info.loadLabel(pm)?.toString()?.trim().orEmpty() }.getOrDefault("")
                    val cleanLabel = actLabel.ifBlank { actName.substringAfterLast(".").substringAfterLast("$") }
                    val matches = query.isEmpty() ||
                        cleanLabel.lowercase(Locale.ROOT).contains(query) ||
                        appLabel.lowercase(Locale.ROOT).contains(query) ||
                        pkgName.lowercase(Locale.ROOT).contains(query) ||
                        actName.lowercase(Locale.ROOT).contains(query)
                    if (matches && (info.exported || query.isNotEmpty())) {
                        results.add(
                            ActivityEntryItem(
                                appLabel = appLabel,
                                activityLabel = cleanLabel,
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

    fun launchActivity(entry: ActivityEntryItem): Boolean =
        launchActivityComponent(entry.packageName, entry.activityName, entry.displayTitle)

    fun launchActivityComponent(packageName: String, activityName: String, label: String): Boolean {
        val component = ComponentName(packageName, activityName)

        // 0. Special handling for Android Settings sub-activities that work best via public Intent action
        if (packageName.contains("settings", ignoreCase = true)) {
            val mappedAction = mapSettingsActivityToAction(activityName, label)
            if (mappedAction != null) {
                val actionIntent = Intent(mappedAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(actionIntent) }.isSuccess) return true
            }
        }

        // 1. Direct explicit component without ACTION_MAIN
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

        // 4. Fallback for Settings root
        if (packageName.contains("settings", ignoreCase = true)) {
            val rootSettings = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(rootSettings) }.isSuccess) return true
        }

        // 5. Try launching the parent package main intent
        val pkgLaunch = context.packageManager.getLaunchIntentForPackage(packageName)
        if (pkgLaunch != null) {
            pkgLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(pkgLaunch) }.isSuccess) {
                Toast.makeText(
                    context,
                    "Sub-activity dibatasi sistem, membuka $label",
                    Toast.LENGTH_SHORT
                ).show()
                return true
            }
        }

        // 6. Final fallback: open App Info
        runCatching {
            val infoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(infoIntent)
            Toast.makeText(
                context,
                "Activity tidak diekspor, membuka Info Aplikasi",
                Toast.LENGTH_SHORT
            ).show()
        }.onFailure {
            Toast.makeText(context, "Activity tidak dapat dibuka (dibatasi sistem)", Toast.LENGTH_SHORT).show()
        }
        return false
    }

    private fun mapSettingsActivityToAction(activityName: String, label: String): String? {
        val lower = "${activityName.lowercase(Locale.ROOT)} ${label.lowercase(Locale.ROOT)}"
        return when {
            "reducebrightcolors" in lower || "extradim" in lower || "ekstra redup" in lower || "redup" in lower ->
                "android.settings.REDUCE_BRIGHT_COLORS_SETTINGS"
            "datasaver" in lower || "penghemat data" in lower || "datausage" in lower ->
                "android.settings.IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS"
            "screenzoom" in lower || "displaysize" in lower || "ukuran layar" in lower ->
                Settings.ACTION_DISPLAY_SETTINGS
            "nightdisplay" in lower || "cahaya malam" in lower ->
                "android.settings.NIGHT_DISPLAY_SETTINGS"
            "darktheme" in lower || "mode gelap" in lower ->
                Settings.ACTION_DISPLAY_SETTINGS
            "wifi" in lower -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" in lower -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" in lower || "brightness" in lower || "layar" in lower -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" in lower || "audio" in lower || "volume" in lower || "suara" in lower -> Settings.ACTION_SOUND_SETTINGS
            "battery" in lower || "power" in lower || "baterai" in lower -> Intent.ACTION_POWER_USAGE_SUMMARY
            "storage" in lower || "penyimpanan" in lower -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "location" in lower || "gps" in lower || "lokasi" in lower -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "develop" in lower || "pengembang" in lower -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            "security" in lower || "keamanan" in lower -> Settings.ACTION_SECURITY_SETTINGS
            "privacy" in lower || "privasi" in lower -> "android.settings.PRIVACY_SETTINGS"
            "notif" in lower -> "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"
            "language" in lower || "locale" in lower || "bahasa" in lower -> Settings.ACTION_LOCALE_SETTINGS
            "date" in lower || "time" in lower || "tanggal" in lower -> Settings.ACTION_DATE_SETTINGS
            "accessibility" in lower || "aksesibilitas" in lower -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "application" in lower || "manageapp" in lower -> Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS
            "wireless" in lower || "network" in lower || "jaringan" in lower -> Settings.ACTION_WIRELESS_SETTINGS
            "nfc" in lower -> Settings.ACTION_NFC_SETTINGS
            "airplane" in lower || "pesawat" in lower -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "wallpaper" in lower -> Intent.ACTION_SET_WALLPAPER
            "about" in lower || "deviceinfo" in lower || "tentang ponsel" in lower -> Settings.ACTION_DEVICE_INFO_SETTINGS
            else -> null
        }
    }
}
