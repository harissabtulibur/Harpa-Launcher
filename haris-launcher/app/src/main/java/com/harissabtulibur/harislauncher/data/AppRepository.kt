package com.harissabtulibur.harislauncher.data

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.Settings
import com.harissabtulibur.harislauncher.util.IconShapeHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class AppRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    suspend fun loadInstalledApps(
        hiddenPackages: Set<String> = emptySet(),
        homePackages: Set<String> = emptySet(),
        iconTheme: String = "rounded"
    ): List<AppInfo> = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, 0)

        resolved
            .filter { it.activityInfo.packageName != context.packageName }
            .map { info ->
                val pkg = info.activityInfo.packageName
                val rawIcon = info.loadIcon(pm)
                val shapedIcon = IconShapeHelper.applyShape(context, rawIcon, iconTheme)
                val pkgInfo = runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull()

                AppInfo(
                    label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg },
                    packageName = pkg,
                    activityName = info.activityInfo.name,
                    icon = shapedIcon,
                    isHidden = pkg in hiddenPackages,
                    isOnHome = pkg in homePackages,
                    installTime = pkgInfo?.firstInstallTime ?: 0L,
                    versionName = pkgInfo?.versionName.orEmpty()
                )
            }
            .distinctBy { "${it.packageName}/${it.activityName}" }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    suspend fun loadAvailableWidgets(): List<WidgetInfoItem> = withContext(Dispatchers.IO) {
        val widgetManager = AppWidgetManager.getInstance(context)
        widgetManager.installedProviders.map { provider ->
            val preview = runCatching { provider.loadPreviewImage(context, 0) }.getOrNull()
                ?: runCatching { provider.loadIcon(context, 0) }.getOrNull()
            WidgetInfoItem(
                label = provider.loadLabel(pm).ifEmpty { provider.provider.shortClassName },
                packageName = provider.provider.packageName,
                className = provider.provider.className,
                minWidthDp = provider.minWidth,
                minHeightDp = provider.minHeight,
                preview = preview
            )
        }.sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    fun getAppShortcuts(packageName: String): List<AppShortcutItem> {
        return runCatching {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            if (!launcherApps.hasShortcutHostPermission()) return emptyList()
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(packageName)
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                )
            }
            val list = launcherApps.getShortcuts(query, Process.myUserHandle()).orEmpty()
            list.take(4).map { sc ->
                AppShortcutItem(
                    id = sc.id,
                    label = sc.shortLabel?.toString() ?: sc.id,
                    packageName = packageName,
                    icon = launcherApps.getShortcutIconDrawable(sc, 0)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun launchApp(packageName: String): Boolean {
        val intent = pm.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun requestUninstall(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
