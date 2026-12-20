package com.harissabtulibur.harislauncher.data.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.Toast
import com.harissabtulibur.harislauncher.data.ActivityEntryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class ActivityLauncherRepository(private val context: Context) {

    private data class CachedPackageSummary(
        val appLabel: String,
        val packageName: String,
        val activityNames: List<Pair<String, Boolean>> // (className, exported)
    )

    @Volatile
    private var cachedPackages: List<CachedPackageSummary>? = null

    /**
     * Safe for POCO / Xiaomi (MIUI / HyperOS): avoids calling
     * pm.getInstalledPackages(GET_ACTIVITIES) in a single Binder IPC call,
     * which triggers TransactionTooLargeException on ROMs with many apps.
     */
    @Suppress("DEPRECATION")
    suspend fun searchActivities(
        rawQuery: String,
        limit: Int = 25,
        iconProvider: (String) -> Drawable? = { null }
    ): List<ActivityEntryItem> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim().lowercase(Locale.ROOT)
        val pm = context.packageManager
        val results = mutableListOf<ActivityEntryItem>()

        try {
            // Fast path: get lightweight ApplicationInfo list first (no activity arrays over Binder).
            val appInfos = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    pm.getInstalledApplications(0)
                }
            }.getOrDefault(emptyList())

            val candidates = if (query.isEmpty()) {
                appInfos.take(20)
            } else {
                // Check apps matching label/package first, then fall back to inspecting a bounded set.
                val directMatches = appInfos.filter { info ->
                    val label = runCatching { pm.getApplicationLabel(info).toString() }
                        .getOrDefault(info.packageName)
                    label.lowercase(Locale.ROOT).contains(query) ||
                        info.packageName.lowercase(Locale.ROOT).contains(query)
                }
                if (directMatches.isNotEmpty()) {
                    directMatches.take(16)
                } else {
                    appInfos.take(40)
                }
            }

            for (appInfo in candidates) {
                if (results.size >= limit) break
                val pkgName = appInfo.packageName ?: continue
                val appLabel = runCatching { pm.getApplicationLabel(appInfo).toString() }
                    .getOrDefault(pkgName)

                val summary = fetchPackageActivitiesSafely(pm, pkgName, appLabel) ?: continue
                val totalCount = summary.activityNames.size
                if (totalCount == 0) continue

                val pkgMatches = query.isEmpty() ||
                    appLabel.lowercase(Locale.ROOT).contains(query) ||
                    pkgName.lowercase(Locale.ROOT).contains(query)

                var iconLoaded = false
                var icon: Drawable? = null

                for ((actName, exported) in summary.activityNames) {
                    val shortName = actName.substringAfterLast(".")
                    val matches = pkgMatches ||
                        actName.lowercase(Locale.ROOT).contains(query) ||
                        shortName.lowercase(Locale.ROOT).contains(query)

                    if (matches && (exported || query.isNotEmpty())) {
                        if (!iconLoaded) {
                            icon = iconProvider(pkgName) ?: runCatching {
                                pm.getApplicationIcon(appInfo)
                            }.getOrNull()
                            iconLoaded = true
                        }
                        results.add(
                            ActivityEntryItem(
                                appLabel = appLabel,
                                packageName = pkgName,
                                activityName = actName,
                                exported = exported,
                                totalActivitiesInPackage = totalCount,
                                icon = icon
                            )
                        )
                        if (results.size >= limit) break
                    }
                }
            }
        } catch (_: Throwable) {
            // Never force-close the launcher due to vendor PackageManager limits.
            return@withContext emptyList()
        }

        results.sortedWith(
            compareByDescending<ActivityEntryItem> { it.exported }
                .thenBy { it.appLabel.lowercase(Locale.ROOT) }
        )
    }

    @Suppress("DEPRECATION")
    private fun fetchPackageActivitiesSafely(
        pm: PackageManager,
        pkgName: String,
        appLabel: String
    ): CachedPackageSummary? {
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    pkgName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong())
                )
            } else {
                pm.getPackageInfo(pkgName, PackageManager.GET_ACTIVITIES)
            }
            val list = pkgInfo.activities
                ?.mapNotNull { info ->
                    val name = info.name
                    if (name.isNullOrBlank()) null else (name to info.exported)
                }
                .orEmpty()
            CachedPackageSummary(appLabel, pkgName, list)
        } catch (_: Throwable) {
            null
        }
    }

    fun launchActivity(entry: ActivityEntryItem): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                component = ComponentName(entry.packageName, entry.activityName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            runCatching {
                val fallback = Intent(Intent.ACTION_VIEW).apply {
                    component = ComponentName(entry.packageName, entry.activityName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            }.getOrElse {
                Toast.makeText(
                    context,
                    "Activity tidak dapat dibuka (tidak diekspor / dibatasi sistem)",
                    Toast.LENGTH_SHORT
                ).show()
                false
            }
        }
    }
}
