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
    val lastIconTheme: String = ""
)

class LauncherHomeViewModel(application: Application) : AndroidViewModel(application) {

    private val appRepository = AppRepository(application)
    private val pm: PackageManager = application.packageManager

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    val cachedApps: List<AppInfo>
        get() = _state.value.apps

    private var loadingInFlight = false

    fun loadAppsIfNeeded(settings: LauncherSettings, force: Boolean = false) {
        val current = _state.value
        val themeChanged = current.lastIconTheme.isNotBlank() && current.lastIconTheme != settings.iconTheme
        if (!force && !themeChanged && current.apps.isNotEmpty()) {
            rebuildHomeState(settings, current.apps)
            return
        }
        if (loadingInFlight && !force) return
        loadingInFlight = true
        _state.value = current.copy(isLoadingApps = current.apps.isEmpty())

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val loaded = runCatching {
                    appRepository.loadInstalledApps(
                        hiddenPackages = settings.hiddenApps,
                        homePackages = settings.homeApps.toSet(),
                        iconTheme = settings.iconTheme
                    )
                }.getOrDefault(emptyList()).map { app ->
                    app.copy(launchCount = settings.launchCounts[app.packageName] ?: 0)
                }
                rebuildHomeState(settings, loaded, iconTheme = settings.iconTheme)
            } finally {
                loadingInFlight = false
            }
        }
    }

    fun rebuildHomeState(
        settings: LauncherSettings,
        appsOverride: List<AppInfo>? = null,
        iconTheme: String = settings.iconTheme
    ) {
        val sourceApps = appsOverride ?: _state.value.apps
        val visibleApps = sourceApps.filterNot { it.packageName in settings.hiddenApps }
        val folderedPkgs = settings.folders.flatMap { it.packageNames }.toSet()
        val pageSize = (settings.desktopColumns * settings.desktopRows).coerceAtLeast(16)
        val slottedItems = mutableMapOf<Int, DesktopItem>()
        val unplaced = mutableListOf<DesktopItem>()

        settings.folders.forEach { folder ->
            val folderApps = folder.packageNames.mapNotNull { pkg -> visibleApps.find { it.packageName == pkg } }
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
            .mapNotNull { pkg -> visibleApps.find { it.packageName == pkg } }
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
            val icon: Drawable? = visibleApps.find { it.packageName == shortcut.packageName }?.icon
                ?: runCatching {
                    IconShapeHelper.getCachedOrLoad(
                        getApplication(),
                        iconTheme,
                        "sc:${shortcut.packageName}"
                    ) { pm.getApplicationIcon(shortcut.packageName) }
                }.getOrNull()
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
            .mapNotNull { pkg -> visibleApps.find { it.packageName == pkg } }

        _state.value = HomeUiState(
            apps = sourceApps,
            pages = pages,
            dockApps = dockApps,
            widgetsByPage = widgetsByPage,
            pageCount = pageCount,
            isLoadingApps = false,
            lastIconTheme = iconTheme
        )
    }

    fun refreshLaunchCount(packageName: String, newCount: Int) {
        val current = _state.value
        val updated = current.apps.map {
            if (it.packageName == packageName) it.copy(launchCount = newCount) else it
        }
        _state.value = current.copy(apps = updated)
    }
}
