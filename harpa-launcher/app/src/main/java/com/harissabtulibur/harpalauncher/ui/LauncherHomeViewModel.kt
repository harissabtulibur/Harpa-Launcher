package com.harissabtulibur.harpalauncher.ui

import android.app.Application
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.harissabtulibur.harpalauncher.data.AppInfo
import com.harissabtulibur.harpalauncher.data.AppRepository
import com.harissabtulibur.harpalauncher.data.DesktopItem
import com.harissabtulibur.harpalauncher.data.LauncherPreferences
import com.harissabtulibur.harpalauncher.data.LauncherSettings
import com.harissabtulibur.harpalauncher.data.PlacedWidgetItem
import com.harissabtulibur.harpalauncher.util.IconShapeHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeUiState(
    val apps: List<AppInfo> = emptyList(),
    val pages: List<List<DesktopItem>> = emptyList(),
    val dockApps: List<AppInfo> = emptyList(),
    val widgetsByPage: Map<Int, List<PlacedWidgetItem>> = emptyMap(),
    val pageCount: Int = 1,
    val isLoadingApps: Boolean = true,
    val lastIconTheme: String = "",
    val ultraMinimalMode: Boolean = false,
    val accentColor: String = "blue",
    val loadedWithIcons: Boolean = true,
    val builtWithRealSettings: Boolean = false
)

class LauncherHomeViewModel(application: Application) : AndroidViewModel(application) {

    private val appRepository = AppRepository(application)
    private val pm: PackageManager = application.packageManager

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    val cachedApps: List<AppInfo>
        get() = _state.value.apps

    @Volatile
    private var latestSettings: LauncherSettings? = null

    private var loadJob: Job? = null

    fun loadAppsIfNeeded(settings: LauncherSettings, force: Boolean = false) {
        // Always record the latest real settings emitted by DataStore so stale coroutines can never wipe Home/Dock
        latestSettings = settings
        val current = _state.value
        val themeChanged = current.lastIconTheme.isNotBlank() && current.lastIconTheme != settings.iconTheme
        val wantIcons = !settings.ultraMinimalMode
        val iconPresenceChanged = current.apps.isNotEmpty() && (
            (wantIcons && !current.loadedWithIcons) ||
                (!wantIcons && current.loadedWithIcons)
            )
        if (!force && !themeChanged && !iconPresenceChanged && current.apps.isNotEmpty()) {
            rebuildHomeState(settings, current.apps)
            return
        }
        if (loadJob?.isActive == true && !force && !themeChanged && !iconPresenceChanged) return

        loadJob?.cancel()
        if (!wantIcons) {
            IconShapeHelper.clearCache()
        }
        _state.value = current.copy(isLoadingApps = current.apps.isEmpty())

        val targetTheme = settings.iconTheme
        loadJob = viewModelScope.launch(Dispatchers.IO) {
            var loaded = runCatching {
                appRepository.loadInstalledApps(
                    hiddenPackages = settings.hiddenApps,
                    homePackages = settings.homeApps.toSet(),
                    iconTheme = targetTheme,
                    loadIcons = wantIcons
                )
            }.getOrDefault(emptyList())

            // On low-RAM process restart, PackageManager can briefly return an empty list; retry once
            if (loaded.isEmpty()) {
                delay(450L)
                val retrySettings = latestSettings ?: settings
                val retryWantIcons = !retrySettings.ultraMinimalMode
                loaded = runCatching {
                    appRepository.loadInstalledApps(
                        hiddenPackages = retrySettings.hiddenApps,
                        homePackages = retrySettings.homeApps.toSet(),
                        iconTheme = retrySettings.iconTheme,
                        loadIcons = retryWantIcons
                    )
                }.getOrDefault(emptyList())
            }

            // Never wipe already-loaded apps if a transient empty query happened
            val activeSettings = latestSettings ?: settings
            val activeWantIcons = !activeSettings.ultraMinimalMode
            val effectiveApps = if (loaded.isNotEmpty()) {
                loaded.map { app ->
                    app.copy(
                        isHidden = app.packageName in activeSettings.hiddenApps,
                        isOnHome = app.packageName in activeSettings.homeApps,
                        launchCount = activeSettings.launchCounts[app.packageName] ?: 0
                    )
                }
            } else {
                _state.value.apps
            }

            if (effectiveApps.isNotEmpty()) {
                rebuildHomeState(
                    activeSettings,
                    effectiveApps,
                    iconTheme = activeSettings.iconTheme,
                    loadedWithIcons = if (loaded.isNotEmpty()) activeWantIcons else _state.value.loadedWithIcons
                )
            } else {
                _state.value = _state.value.copy(isLoadingApps = false)
            }
        }
    }

    fun rebuildHomeState(
        settings: LauncherSettings,
        appsOverride: List<AppInfo>? = null,
        iconTheme: String = settings.iconTheme,
        loadedWithIcons: Boolean = _state.value.loadedWithIcons
    ) {
        latestSettings = settings
        val sourceApps = appsOverride ?: _state.value.apps
        // Guard against rendering empty pages/dock before PackageManager finishes loading apps
        if (sourceApps.isEmpty() && (settings.homeApps.isNotEmpty() || settings.dockApps.isNotEmpty() || settings.folders.isNotEmpty())) {
            return
        }

        val visibleApps = sourceApps.filterNot { it.packageName in settings.hiddenApps }
        val appByPkg = sourceApps.associateBy { it.packageName }
        val visibleByPkg = visibleApps.associateBy { it.packageName }
        val folderedPkgs = settings.folders.flatMap { it.packageNames }.toSet()
        val pageSize = (settings.desktopColumns * settings.desktopRows).coerceAtLeast(16)
        val slottedItems = mutableMapOf<Int, DesktopItem>()
        val unplaced = mutableListOf<DesktopItem>()

        settings.folders.forEach { folder ->
            val folderApps = folder.packageNames.mapNotNull { pkg -> visibleByPkg[pkg] }
            if (folderApps.isNotEmpty()) {
                val slot = settings.homePlacements[folder.id]
                val item = DesktopItem.Folder(folder, folderApps)
                if (slot != null && slot >= 0 && !slottedItems.containsKey(slot)) {
                    slottedItems[slot] = item
                } else {
                    unplaced.add(item)
                }
            }
        }

        settings.homeApps
            .filterNot { it in folderedPkgs }
            .mapNotNull { pkg -> visibleByPkg[pkg] ?: appByPkg[pkg]?.takeUnless { it.packageName in settings.hiddenApps } }
            .forEach { app ->
                val slot = settings.homePlacements[app.packageName]
                val item = DesktopItem.SingleApp(app)
                if (slot != null && slot >= 0 && !slottedItems.containsKey(slot)) {
                    slottedItems[slot] = item
                } else {
                    unplaced.add(item)
                }
            }

        settings.pinnedActivities.forEach { shortcut ->
            val icon: Drawable? = if (settings.ultraMinimalMode) {
                null
            } else {
                visibleByPkg[shortcut.packageName]?.icon
                    ?: runCatching {
                        IconShapeHelper.getCachedOrLoad(
                            getApplication(),
                            iconTheme,
                            "sc:${shortcut.packageName}"
                        ) { pm.getApplicationIcon(shortcut.packageName) }
                    }.getOrNull()
            }
            val slot = settings.homePlacements[shortcut.id]
            val item = DesktopItem.ActivityShortcut(shortcut, icon)
            if (slot != null && slot >= 0 && !slottedItems.containsKey(slot)) {
                slottedItems[slot] = item
            } else {
                unplaced.add(item)
            }
        }

        var cursorSlot = 0
        for (item in unplaced) {
            while (slottedItems.containsKey(cursorSlot)) cursorSlot++
            slottedItems[cursorSlot] = item
        }

        val maxSlot = slottedItems.keys.maxOrNull() ?: 0
        val maxWidgetPage = settings.placedWidgets.maxOfOrNull { it.pageIndex } ?: 0
        val pageCount = maxOf(
            settings.homePageCount,
            (maxSlot / pageSize) + 1,
            maxWidgetPage + 1
        ).coerceIn(1, 8)

        val pages = (0 until pageCount).map { pageIdx ->
            val base = pageIdx * pageSize
            (0 until pageSize).map { offset ->
                val globalSlot = base + offset
                slottedItems[globalSlot] ?: DesktopItem.EmptySlot(globalSlot)
            }
        }

        val widgetsByPage = settings.placedWidgets.groupBy { w ->
            w.pageIndex.coerceIn(0, pageCount - 1)
        }

        val dockApps = settings.dockApps
            .take(LauncherPreferences.MAX_DOCK_ICONS)
            .mapNotNull { pkg -> visibleByPkg[pkg] ?: appByPkg[pkg]?.takeUnless { it.packageName in settings.hiddenApps } }

        _state.value = HomeUiState(
            apps = sourceApps,
            pages = pages,
            dockApps = dockApps,
            widgetsByPage = widgetsByPage,
            pageCount = pageCount,
            isLoadingApps = false,
            lastIconTheme = iconTheme,
            ultraMinimalMode = settings.ultraMinimalMode,
            accentColor = settings.accentColor,
            loadedWithIcons = loadedWithIcons,
            builtWithRealSettings = true
        )
    }

    fun refreshLaunchCount(packageName: String, newCount: Int) {
        val current = _state.value
        val updated = current.apps.map {
            if (it.packageName == packageName) it.copy(launchCount = newCount) else it
        }
        _state.value = current.copy(apps = updated)
    }

    /**
     * Menghapus aplikasi secara instan dari App Drawer, Homescreen, Folder (menghapus folder jika kosong),
     * dan Dock tanpa perlu menunggu reload penuh.
     */
    fun removeAppImmediately(packageName: String, settings: LauncherSettings): LauncherSettings {
        val updatedFolders = settings.folders
            .map { folder -> folder.copy(packageNames = folder.packageNames.filterNot { it == packageName }) }
            .filter { it.packageNames.isNotEmpty() }
        val removedFolderIds = settings.folders.map { it.id }.toSet() - updatedFolders.map { it.id }.toSet()
        val updatedPlacements = settings.homePlacements.toMutableMap().apply {
            remove(packageName)
            removedFolderIds.forEach { remove(it) }
        }
        val cleanedSettings = settings.copy(
            homeApps = settings.homeApps.filterNot { it == packageName },
            dockApps = settings.dockApps.filterNot { it == packageName },
            folders = updatedFolders,
            hiddenApps = settings.hiddenApps - packageName,
            pinnedActivities = settings.pinnedActivities.filterNot { it.packageName == packageName },
            homePlacements = updatedPlacements
        )
        val remainingApps = _state.value.apps.filterNot { it.packageName == packageName }
        IconShapeHelper.clearCache()
        rebuildHomeState(
            settings = cleanedSettings,
            appsOverride = remainingApps,
            iconTheme = cleanedSettings.iconTheme,
            loadedWithIcons = !cleanedSettings.ultraMinimalMode
        )
        return cleanedSettings
    }

    /**
     * Menambahkan aplikasi baru secara instan ke App Drawer saja (urut abjad, anti duplikat).
     * TIDAK menambahkan ke Homescreen atau Dock secara otomatis.
     */
    fun addAppImmediately(app: AppInfo, settings: LauncherSettings): Boolean {
        val current = _state.value
        if (current.apps.any { it.packageName == app.packageName }) return false
        val updatedApps = (current.apps + app.copy(
            isHidden = app.packageName in settings.hiddenApps,
            isOnHome = false
        )).sortedBy { it.label.lowercase(java.util.Locale.ROOT) }
        _state.value = current.copy(apps = updatedApps)
        return true
    }
}
