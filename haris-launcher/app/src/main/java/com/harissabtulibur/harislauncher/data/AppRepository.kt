package com.harissabtulibur.harislauncher.data

import android.app.ActivityOptions
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import com.harissabtulibur.harislauncher.util.IconShapeHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

enum class AppLaunchMode {
    NORMAL,
    SPLIT_SCREEN,
    FLOATING
}

class AppRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    suspend fun loadInstalledApps(
        hiddenPackages: Set<String> = emptySet(),
        homePackages: Set<String> = emptySet(),
        iconTheme: String = "rounded"
    ): List<AppInfo> = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())

        resolved
            .filter { it.activityInfo.packageName != context.packageName }
            .map { info ->
                val pkg = info.activityInfo.packageName
                val rawIcon = info.loadIcon(pm)
                val shapedIcon = IconShapeHelper.applyShape(
                    context = context,
                    source = rawIcon,
                    shape = iconTheme,
                    cacheKey = "$pkg:${info.activityInfo.name}"
                )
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
        runCatching { widgetManager.installedProviders }.getOrDefault(emptyList()).map { provider ->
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

    fun launchApp(packageName: String, mode: AppLaunchMode = AppLaunchMode.NORMAL): Boolean {
        val intent = pm.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return when (mode) {
            AppLaunchMode.NORMAL -> runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)

            AppLaunchMode.SPLIT_SCREEN -> {
                intent.addFlags(
                    Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                )
                val ok = runCatching { context.startActivity(intent) }.isSuccess
                if (ok) {
                    Toast.makeText(
                        context,
                        "Membuka dalam mode Split Screen (jika didukung perangkat)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                ok
            }

            AppLaunchMode.FLOATING -> {
                val options = ActivityOptions.makeBasic()
                val dm = context.resources.displayMetrics
                val left = (dm.widthPixels * 0.08f).toInt()
                val top = (dm.heightPixels * 0.14f).toInt()
                val right = (dm.widthPixels * 0.92f).toInt()
                val bottom = (dm.heightPixels * 0.72f).toInt()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    options.launchBounds = Rect(left, top, right, bottom)
                }
                // Try WINDOWING_MODE_FREEFORM (5) via reflection for floating window support
                val setModeOk = runCatching {
                    val m = ActivityOptions::class.java.getMethod(
                        "setLaunchWindowingMode",
                        Int::class.javaPrimitiveType
                    )
                    m.invoke(options, 5)
                    true
                }.getOrDefault(false)

                intent.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                val ok = runCatching {
                    context.startActivity(intent, options.toBundle())
                }.isSuccess
                if (ok && !setModeOk) {
                    Toast.makeText(
                        context,
                        "Aktifkan 'Freeform Window' di Developer Options untuk jendela mengambang penuh",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                ok || runCatching { context.startActivity(intent) }.isSuccess
            }
        }
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun requestUninstall(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
