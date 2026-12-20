package com.harissabtulibur.harislauncher.data.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import com.harissabtulibur.harislauncher.data.ActivityEntryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class ActivityLauncherRepository(private val context: Context) {

    @Suppress("DEPRECATION")
    suspend fun searchActivities(rawQuery: String, limit: Int = 35): List<ActivityEntryItem> =
        withContext(Dispatchers.IO) {
            val query = rawQuery.trim().lowercase(Locale.ROOT)
            val pm = context.packageManager
            val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong()))
            } else {
                pm.getInstalledPackages(PackageManager.GET_ACTIVITIES)
            }

            val results = mutableListOf<ActivityEntryItem>()
            for (pkgInfo in packages) {
                val activities = pkgInfo.activities ?: continue
                val appInfo = pkgInfo.applicationInfo ?: continue
                val appLabel = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkgInfo.packageName)
                val pkgName = pkgInfo.packageName
                val totalCount = activities.size
                val pkgMatches = query.isEmpty() ||
                    appLabel.lowercase(Locale.ROOT).contains(query) ||
                    pkgName.lowercase(Locale.ROOT).contains(query)

                val icon = if (pkgMatches || activities.any { it.name.lowercase(Locale.ROOT).contains(query) }) {
                    runCatching { pm.getApplicationIcon(appInfo) }.getOrNull()
                } else {
                    null
                }

                for (act in activities) {
                    val actName = act.name.orEmpty()
                    val shortName = actName.substringAfterLast(".")
                    val matches = pkgMatches ||
                        actName.lowercase(Locale.ROOT).contains(query) ||
                        shortName.lowercase(Locale.ROOT).contains(query)

                    if (matches && (act.exported || query.isNotEmpty())) {
                        results.add(
                            ActivityEntryItem(
                                appLabel = appLabel,
                                packageName = pkgName,
                                activityName = actName,
                                exported = act.exported,
                                totalActivitiesInPackage = totalCount,
                                icon = icon
                            )
                        )
                        if (results.size >= limit) return@withContext results
                    }
                }
            }
            results.sortedWith(compareByDescending<ActivityEntryItem> { it.exported }.thenBy { it.appLabel.lowercase(Locale.ROOT) })
        }

    fun launchActivity(entry: ActivityEntryItem): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                component = ComponentName(entry.packageName, entry.activityName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrElse {
            Toast.makeText(
                context,
                "Activity tidak diekspor atau butuh izin sistem: ${entry.activityName.substringAfterLast(".")}",
                Toast.LENGTH_SHORT
            ).show()
            false
        }
    }
}
