package com.harissabtulibur.harpalauncher.data

import android.app.ActivityOptions
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import com.harissabtulibur.harpalauncher.util.IconShapeHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

enum class AppLaunchMode {
    NORMAL,
    SPLIT_SCREEN
}

class AppRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    suspend fun loadInstalledApps(
        hiddenPackages: Set<String> = emptySet(),
        homePackages: Set<String> = emptySet(),
        iconTheme: String = "rounded",
        loadIcons: Boolean = true
    ): List<AppInfo> = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())

        resolved
            .filter { it.activityInfo.packageName != context.packageName }
            .map { info ->
                val pkg = info.activityInfo.packageName
                val shapedIcon = if (loadIcons) {
                    val cacheKey = "$pkg:${info.activityInfo.name}"
                    IconShapeHelper.getCachedOrLoad(context, iconTheme, cacheKey) {
                        info.loadIcon(pm)
                    }
                } else {
                    null
                }

                AppInfo(
                    label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg },
                    packageName = pkg,
                    activityName = info.activityInfo.name,
                    icon = shapedIcon,
                    isHidden = pkg in hiddenPackages,
                    isOnHome = pkg in homePackages,
                    installTime = 0L,
                    versionName = ""
                )
            }
            .distinctBy { "${it.packageName}/${it.activityName}" }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    suspend fun loadAppInfo(
        packageName: String,
        hiddenPackages: Set<String> = emptySet(),
        homePackages: Set<String> = emptySet(),
        iconTheme: String = "rounded",
        loadIcons: Boolean = true
    ): AppInfo? = withContext(Dispatchers.IO) {
        if (packageName.isBlank() || packageName == context.packageName) return@withContext null
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(packageName)
        val info = runCatching { pm.queryIntentActivities(intent, 0).firstOrNull() }.getOrNull()
            ?: return@withContext null
        val shapedIcon = if (loadIcons) {
            val cacheKey = "$packageName:${info.activityInfo.name}"
            IconShapeHelper.getCachedOrLoad(context, iconTheme, cacheKey) {
                info.loadIcon(pm)
            }
        } else {
            null
        }
        val pkgInfo = runCatching { pm.getPackageInfo(packageName, 0) }.getOrNull()
        AppInfo(
            label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { packageName },
            packageName = packageName,
            activityName = info.activityInfo.name,
            icon = shapedIcon,
            isHidden = packageName in hiddenPackages,
            isOnHome = packageName in homePackages,
            installTime = pkgInfo?.firstInstallTime ?: System.currentTimeMillis(),
            versionName = pkgInfo?.versionName.orEmpty()
        )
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
                    Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or
                        Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                        Intent.FLAG_ACTIVITY_NEW_DOCUMENT
                )
                val access = com.harissabtulibur.harpalauncher.system.LauncherAccessibilityService.instance
                val options = ActivityOptions.makeBasic()
                runCatching {
                    val m = ActivityOptions::class.java.getMethod(
                        "setLaunchWindowingMode",
                        Int::class.javaPrimitiveType
                    )
                    m.invoke(options, 6)
                }

                val ok = runCatching {
                    context.startActivity(intent, options.toBundle())
                }.isSuccess || runCatching {
                    context.startActivity(intent)
                }.isSuccess

                if (ok) {
                    if (access != null) {
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            val toggled = access.performSplitScreen()
                            if (!toggled) {
                                Toast.makeText(
                                    context,
                                    "Mode Split Screen dikirim (atau aktifkan dari Recent Apps).",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }, 360L)
                    } else {
                        Toast.makeText(
                            context,
                            "Aktifkan Izin Aksesibilitas Harpa Launcher agar Split Screen otomatis berjalan.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                ok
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
