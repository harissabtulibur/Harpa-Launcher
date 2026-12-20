package com.harissabtulibur.harislauncher.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.launcherDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "haris_launcher_settings"
)

class LauncherPreferences(private val context: Context) {

    private object Keys {
        val DESKTOP_GRID = stringPreferencesKey("desktop_grid")
        val SNAP_TO_GRID = booleanPreferencesKey("snap_to_grid")
        val ICON_SIZE = intPreferencesKey("icon_size")
        val SHOW_LABELS = booleanPreferencesKey("show_labels")
        val WALLPAPER_SCROLLING = booleanPreferencesKey("wallpaper_scrolling")
        val ADD_NEW_APPS_TO_HOME = booleanPreferencesKey("add_new_apps_to_home")
        val SEARCH_BAR_POSITION = stringPreferencesKey("search_bar_position")
        val SHOW_CUSTOM_STATUS_BAR = booleanPreferencesKey("show_custom_status_bar")
        val HOME_CLOCK_SIZE_SP = intPreferencesKey("home_clock_size_sp")
        val HOME_DATE_SIZE_SP = intPreferencesKey("home_date_size_sp")
        val MY_APPS_GRID_COLUMNS = intPreferencesKey("my_apps_grid_columns")
        val DRAWER_STYLE = stringPreferencesKey("drawer_style")
        val DRAWER_GRID = intPreferencesKey("drawer_grid")
        val DRAWER_SEARCH_BAR = booleanPreferencesKey("drawer_search_bar")
        val DRAWER_TAB_BAR = booleanPreferencesKey("drawer_tab_bar")
        val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
        val DOCK_ENABLED = booleanPreferencesKey("dock_enabled")
        val DOCK_PAGES = intPreferencesKey("dock_pages")
        val DOCK_ICONS = intPreferencesKey("dock_icons")
        val DOCK_BACKGROUND = stringPreferencesKey("dock_background")
        val ICON_THEME = stringPreferencesKey("icon_theme")
        val DARK_MODE = stringPreferencesKey("dark_mode")
        val DRAWER_BACKGROUND = stringPreferencesKey("drawer_background")
        val SEARCH_BAR_STYLE = stringPreferencesKey("search_bar_style")
        val GESTURE_SWIPE_UP = stringPreferencesKey("gesture_swipe_up")
        val GESTURE_SWIPE_DOWN = stringPreferencesKey("gesture_swipe_down")
        val GESTURE_DOUBLE_TAP = stringPreferencesKey("gesture_double_tap")
        val GESTURE_PINCH = stringPreferencesKey("gesture_pinch")
        val FILE_SEARCH_ENABLED = booleanPreferencesKey("file_search_enabled")
        val INDEXED_FOLDERS = stringSetPreferencesKey("indexed_folders")
        val HOME_APPS = stringPreferencesKey("home_apps")
        val HOME_PLACEMENTS_JSON = stringPreferencesKey("home_placements_json")
        val PINNED_ACTIVITIES_JSON = stringPreferencesKey("pinned_activities_json")
        val DOCK_APPS = stringPreferencesKey("dock_apps")
        val FOLDERS_JSON = stringPreferencesKey("folders_json")
        val HUD_QUICK_APPS = stringPreferencesKey("hud_quick_apps")
        val LAUNCH_COUNTS_JSON = stringPreferencesKey("launch_counts_json")
        val ONBOARDING_PERMISSIONS_SHOWN = booleanPreferencesKey("onboarding_permissions_shown")
    }

    val settingsFlow: Flow<LauncherSettings> = context.launcherDataStore.data.map { prefs ->
        LauncherSettings(
            desktopGrid = prefs[Keys.DESKTOP_GRID] ?: "5x5",
            snapToGrid = prefs[Keys.SNAP_TO_GRID] ?: true,
            iconSize = (prefs[Keys.ICON_SIZE] ?: 100).coerceIn(80, 140),
            showLabels = prefs[Keys.SHOW_LABELS] ?: true,
            wallpaperScrolling = prefs[Keys.WALLPAPER_SCROLLING] ?: true,
            addNewAppsToHome = prefs[Keys.ADD_NEW_APPS_TO_HOME] ?: false,
            searchBarPosition = prefs[Keys.SEARCH_BAR_POSITION] ?: "top",
            showCustomStatusBar = prefs[Keys.SHOW_CUSTOM_STATUS_BAR] ?: true,
            homeClockSizeSp = (prefs[Keys.HOME_CLOCK_SIZE_SP] ?: 28).coerceIn(18, 64),
            homeDateSizeSp = (prefs[Keys.HOME_DATE_SIZE_SP] ?: 12).coerceIn(10, 26),
            myAppsGridColumns = (prefs[Keys.MY_APPS_GRID_COLUMNS] ?: 4).coerceIn(3, 5),
            drawerStyle = prefs[Keys.DRAWER_STYLE] ?: "vertical",
            drawerGrid = (prefs[Keys.DRAWER_GRID] ?: 5).coerceIn(4, 6),
            drawerSearchBar = prefs[Keys.DRAWER_SEARCH_BAR] ?: true,
            drawerTabBar = prefs[Keys.DRAWER_TAB_BAR] ?: true,
            hiddenApps = prefs[Keys.HIDDEN_APPS] ?: emptySet(),
            dockEnabled = prefs[Keys.DOCK_ENABLED] ?: true,
            dockPages = (prefs[Keys.DOCK_PAGES] ?: 1).coerceIn(1, 3),
            dockIcons = (prefs[Keys.DOCK_ICONS] ?: 5).coerceIn(1, 7),
            dockBackground = prefs[Keys.DOCK_BACKGROUND] ?: "rounded",
            iconTheme = prefs[Keys.ICON_THEME] ?: "rounded",
            darkMode = prefs[Keys.DARK_MODE] ?: "auto",
            drawerBackground = prefs[Keys.DRAWER_BACKGROUND] ?: "blur",
            searchBarStyle = prefs[Keys.SEARCH_BAR_STYLE] ?: "nova",
            gestureSwipeUp = prefs[Keys.GESTURE_SWIPE_UP] ?: "app_drawer",
            gestureSwipeDown = prefs[Keys.GESTURE_SWIPE_DOWN] ?: "notifications",
            gestureDoubleTap = prefs[Keys.GESTURE_DOUBLE_TAP] ?: "lock_screen",
            gesturePinch = prefs[Keys.GESTURE_PINCH] ?: "overview",
            fileSearchEnabled = prefs[Keys.FILE_SEARCH_ENABLED] ?: true,
            indexedFolders = prefs[Keys.INDEXED_FOLDERS] ?: setOf("Semua"),
            homeApps = decodeList(prefs[Keys.HOME_APPS]),
            homePlacements = decodeCounts(prefs[Keys.HOME_PLACEMENTS_JSON]),
            pinnedActivities = decodePinnedActivities(prefs[Keys.PINNED_ACTIVITIES_JSON]),
            dockApps = decodeList(prefs[Keys.DOCK_APPS]).take(7),
            folders = decodeFolders(prefs[Keys.FOLDERS_JSON]),
            hudQuickApps = decodeList(prefs[Keys.HUD_QUICK_APPS]),
            launchCounts = decodeCounts(prefs[Keys.LAUNCH_COUNTS_JSON])
        )
    }

    suspend fun getSettings(): LauncherSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        val current = getSettings()
        saveSettings(transform(current))
    }

    suspend fun saveSettings(settings: LauncherSettings) {
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.DESKTOP_GRID] = settings.desktopGrid
            prefs[Keys.SNAP_TO_GRID] = settings.snapToGrid
            prefs[Keys.ICON_SIZE] = settings.iconSize.coerceIn(80, 140)
            prefs[Keys.SHOW_LABELS] = settings.showLabels
            prefs[Keys.WALLPAPER_SCROLLING] = settings.wallpaperScrolling
            prefs[Keys.ADD_NEW_APPS_TO_HOME] = settings.addNewAppsToHome
            prefs[Keys.SEARCH_BAR_POSITION] = if (settings.searchBarPosition == "bottom") "bottom" else "top"
            prefs[Keys.SHOW_CUSTOM_STATUS_BAR] = settings.showCustomStatusBar
            prefs[Keys.HOME_CLOCK_SIZE_SP] = settings.homeClockSizeSp.coerceIn(18, 64)
            prefs[Keys.HOME_DATE_SIZE_SP] = settings.homeDateSizeSp.coerceIn(10, 26)
            prefs[Keys.MY_APPS_GRID_COLUMNS] = settings.myAppsGridColumns.coerceIn(3, 5)
            prefs[Keys.DRAWER_STYLE] = settings.drawerStyle
            prefs[Keys.DRAWER_GRID] = settings.drawerGrid.coerceIn(4, 6)
            prefs[Keys.DRAWER_SEARCH_BAR] = settings.drawerSearchBar
            prefs[Keys.DRAWER_TAB_BAR] = settings.drawerTabBar
            prefs[Keys.HIDDEN_APPS] = settings.hiddenApps
            prefs[Keys.DOCK_ENABLED] = settings.dockEnabled
            prefs[Keys.DOCK_PAGES] = settings.dockPages.coerceIn(1, 3)
            prefs[Keys.DOCK_ICONS] = settings.dockIcons.coerceIn(1, 7)
            prefs[Keys.DOCK_BACKGROUND] = settings.dockBackground
            prefs[Keys.ICON_THEME] = settings.iconTheme
            prefs[Keys.DARK_MODE] = settings.darkMode
            prefs[Keys.DRAWER_BACKGROUND] = settings.drawerBackground
            prefs[Keys.SEARCH_BAR_STYLE] = settings.searchBarStyle
            prefs[Keys.GESTURE_SWIPE_UP] = settings.gestureSwipeUp
            prefs[Keys.GESTURE_SWIPE_DOWN] = settings.gestureSwipeDown
            prefs[Keys.GESTURE_DOUBLE_TAP] = settings.gestureDoubleTap
            prefs[Keys.GESTURE_PINCH] = settings.gesturePinch
            prefs[Keys.FILE_SEARCH_ENABLED] = settings.fileSearchEnabled
            prefs[Keys.INDEXED_FOLDERS] = settings.indexedFolders
            prefs[Keys.HOME_APPS] = encodeList(settings.homeApps)
            prefs[Keys.HOME_PLACEMENTS_JSON] = encodeCounts(settings.homePlacements)
            prefs[Keys.PINNED_ACTIVITIES_JSON] = encodePinnedActivities(settings.pinnedActivities)
            prefs[Keys.DOCK_APPS] = encodeList(settings.dockApps.take(7))
            prefs[Keys.FOLDERS_JSON] = encodeFolders(settings.folders)
            prefs[Keys.HUD_QUICK_APPS] = encodeList(settings.hudQuickApps)
            prefs[Keys.LAUNCH_COUNTS_JSON] = encodeCounts(settings.launchCounts)
        }
    }

    suspend fun toggleHiddenApp(packageName: String) {
        updateSettings { current ->
            val updated = current.hiddenApps.toMutableSet()
            if (!updated.add(packageName)) updated.remove(packageName)
            current.copy(hiddenApps = updated)
        }
    }

    suspend fun addHomeApp(packageName: String) {
        updateSettings { current ->
            val updatedApps = if (current.homeApps.contains(packageName)) current.homeApps
            else current.homeApps + packageName
            val nextPlacements = current.homePlacements.toMutableMap()
            if (!nextPlacements.containsKey(packageName)) {
                val usedSlots = nextPlacements.values.toSet()
                var firstFree = 0
                while (firstFree in usedSlots) firstFree++
                nextPlacements[packageName] = firstFree
            }
            current.copy(homeApps = updatedApps, homePlacements = nextPlacements)
        }
    }

    suspend fun removeHomeApp(packageName: String) {
        updateSettings { current ->
            val nextPlacements = current.homePlacements.toMutableMap().apply { remove(packageName) }
            current.copy(
                homeApps = current.homeApps.filterNot { it == packageName },
                homePlacements = nextPlacements
            )
        }
    }

    suspend fun addPinnedActivity(item: PinnedActivityItem) {
        updateSettings { current ->
            val exists = current.pinnedActivities.any {
                it.packageName == item.packageName && it.activityName == item.activityName
            }
            val updated = if (exists) current.pinnedActivities else current.pinnedActivities + item
            val nextPlacements = current.homePlacements.toMutableMap()
            if (!nextPlacements.containsKey(item.id)) {
                val usedSlots = nextPlacements.values.toSet()
                var firstFree = 0
                while (firstFree in usedSlots) firstFree++
                nextPlacements[item.id] = firstFree
            }
            current.copy(pinnedActivities = updated, homePlacements = nextPlacements)
        }
    }

    suspend fun removePinnedActivity(shortcutId: String) {
        updateSettings { current ->
            val nextPlacements = current.homePlacements.toMutableMap().apply { remove(shortcutId) }
            current.copy(
                pinnedActivities = current.pinnedActivities.filterNot { it.id == shortcutId },
                homePlacements = nextPlacements
            )
        }
    }

    suspend fun setHomeClockSize(sizeSp: Int) {
        updateSettings { it.copy(homeClockSizeSp = sizeSp.coerceIn(18, 64)) }
    }

    suspend fun setHomeDateSize(sizeSp: Int) {
        updateSettings { it.copy(homeDateSizeSp = sizeSp.coerceIn(10, 26)) }
    }

    suspend fun setMyAppsGridColumns(columns: Int) {
        updateSettings { it.copy(myAppsGridColumns = columns.coerceIn(3, 5)) }
    }

    suspend fun toggleDockApp(packageName: String, maxSlots: Int = MAX_DOCK_ICONS) {
        val effectiveMax = maxSlots.coerceAtMost(MAX_DOCK_ICONS)
        updateSettings { current ->
            val next = current.dockApps.toMutableList()
            if (packageName in next) {
                next.remove(packageName)
            } else if (next.size < effectiveMax) {
                next.add(packageName)
            }
            current.copy(dockApps = next.take(MAX_DOCK_ICONS))
        }
    }

    suspend fun pinDockApp(packageName: String, maxSlots: Int = MAX_DOCK_ICONS): Boolean {
        val effectiveMax = maxSlots.coerceAtMost(MAX_DOCK_ICONS)
        val current = getSettings()
        if (packageName in current.dockApps) return true
        if (current.dockApps.size >= effectiveMax) return false
        saveSettings(current.copy(dockApps = (current.dockApps + packageName).take(MAX_DOCK_ICONS)))
        return true
    }

    suspend fun unpinDockApp(packageName: String) {
        updateSettings { current ->
            current.copy(dockApps = current.dockApps.filterNot { it == packageName })
        }
    }

    suspend fun moveItemToSlot(itemKey: String, targetSlot: Int) {
        if (itemKey.isBlank() || targetSlot < 0) return
        updateSettings { current ->
            val nextPlacements = current.homePlacements.toMutableMap()
            val occupant = nextPlacements.entries.find { it.value == targetSlot && it.key != itemKey }?.key
            val prevSlot = nextPlacements[itemKey]
            nextPlacements[itemKey] = targetSlot
            if (occupant != null && prevSlot != null) {
                nextPlacements[occupant] = prevSlot
            }
            current.copy(homePlacements = nextPlacements)
        }
    }

    suspend fun incrementLaunchCount(packageName: String) {
        updateSettings { current ->
            val next = current.launchCounts.toMutableMap()
            next[packageName] = (next[packageName] ?: 0) + 1
            current.copy(launchCounts = next)
        }
    }

    suspend fun mergeIntoFolder(sourcePkg: String, targetPkg: String) {
        if (sourcePkg == targetPkg) return
        updateSettings { current ->
            val existingFolder = current.folders.find { targetPkg in it.packageNames || sourcePkg in it.packageNames }
            val updatedFolders = if (existingFolder != null) {
                current.folders.map { f ->
                    if (f.id == existingFolder.id) {
                        f.copy(packageNames = (f.packageNames + sourcePkg + targetPkg).distinct())
                    } else f
                }
            } else {
                val id = "folder_${System.currentTimeMillis()}"
                val newFolder = DesktopFolder(
                    id = id,
                    name = "Folder ${current.folders.size + 1}",
                    packageNames = listOf(targetPkg, sourcePkg)
                )
                current.folders + newFolder
            }
            val cleanedHome = current.homeApps.filterNot { it == sourcePkg || it == targetPkg }
            val targetSlot = current.homePlacements[targetPkg]
                ?: existingFolder?.let { current.homePlacements[it.id] }
                ?: current.homePlacements[sourcePkg]
                ?: 0
            val folderId = existingFolder?.id ?: updatedFolders.lastOrNull()?.id
            val nextPlacements = current.homePlacements.toMutableMap().apply {
                remove(sourcePkg)
                remove(targetPkg)
                if (folderId != null) this[folderId] = targetSlot
            }
            current.copy(folders = updatedFolders, homeApps = cleanedHome, homePlacements = nextPlacements)
        }
    }

    suspend fun renameFolder(folderId: String, newName: String) {
        updateSettings { current ->
            current.copy(
                folders = current.folders.map { f ->
                    if (f.id == folderId) f.copy(name = newName.trim().ifEmpty { f.name }) else f
                }
            )
        }
    }

    suspend fun addAppToFolder(folderId: String, packageName: String) {
        updateSettings { current ->
            current.copy(
                folders = current.folders.map { f ->
                    if (f.id == folderId) f.copy(packageNames = (f.packageNames + packageName).distinct()) else f
                },
                homeApps = current.homeApps.filterNot { it == packageName }
            )
        }
    }

    suspend fun removeAppFromFolder(folderId: String, packageName: String) {
        updateSettings { current ->
            val targetFolder = current.folders.find { it.id == folderId } ?: return@updateSettings current
            val left = targetFolder.packageNames.filterNot { it == packageName }
            val updatedFolders = if (left.size <= 1) {
                current.folders.filterNot { it.id == folderId }
            } else {
                current.folders.map { f -> if (f.id == folderId) f.copy(packageNames = left) else f }
            }
            val restored = if (left.size == 1) left + packageName else listOf(packageName)
            val nextPlacements = current.homePlacements.toMutableMap()
            if (left.size <= 1) {
                val fSlot = nextPlacements.remove(folderId) ?: 0
                restored.forEachIndexed { idx, pkg ->
                    var slot = fSlot + idx
                    while (nextPlacements.values.contains(slot)) slot++
                    nextPlacements[pkg] = slot
                }
            }
            current.copy(
                folders = updatedFolders,
                homeApps = (current.homeApps + restored).distinct(),
                homePlacements = nextPlacements
            )
        }
    }

    suspend fun dissolveFolder(folderId: String) {
        updateSettings { current ->
            val folder = current.folders.find { it.id == folderId } ?: return@updateSettings current
            val nextPlacements = current.homePlacements.toMutableMap()
            val startSlot = nextPlacements.remove(folderId) ?: 0
            folder.packageNames.forEachIndexed { idx, pkg ->
                if (!nextPlacements.containsKey(pkg)) {
                    var slot = startSlot + idx
                    while (nextPlacements.values.contains(slot)) slot++
                    nextPlacements[pkg] = slot
                }
            }
            current.copy(
                folders = current.folders.filterNot { it.id == folderId },
                homeApps = (current.homeApps + folder.packageNames).distinct(),
                homePlacements = nextPlacements
            )
        }
    }

    suspend fun deleteFolder(folderId: String) {
        updateSettings { current ->
            val nextPlacements = current.homePlacements.toMutableMap().apply { remove(folderId) }
            current.copy(
                folders = current.folders.filterNot { it.id == folderId },
                homePlacements = nextPlacements
            )
        }
    }

    suspend fun toggleHudQuickApp(packageName: String) {
        updateSettings { current ->
            val next = current.hudQuickApps.toMutableList()
            if (packageName in next) next.remove(packageName) else next.add(packageName)
            current.copy(hudQuickApps = next.take(16))
        }
    }

    suspend fun resetToDefaults() {
        saveSettings(LauncherSettings())
    }

    suspend fun isOnboardingPermissionsShown(): Boolean {
        return context.launcherDataStore.data.first()[Keys.ONBOARDING_PERMISSIONS_SHOWN] ?: false
    }

    suspend fun markOnboardingPermissionsShown() {
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_PERMISSIONS_SHOWN] = true
        }
    }

    private fun encodeList(items: List<String>): String =
        items.filter { it.isNotBlank() }.distinct().joinToString(",")

    private fun decodeList(raw: String?): List<String> =
        if (raw.isNullOrBlank()) emptyList() else raw.split(",").filter { it.isNotBlank() }

    private fun encodeFolders(folders: List<DesktopFolder>): String {
        val arr = JSONArray()
        folders.forEach { f ->
            val obj = JSONObject()
            obj.put("id", f.id)
            obj.put("name", f.name)
            obj.put("apps", JSONArray(f.packageNames))
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeFolders(raw: String?): List<DesktopFolder> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val appsArr = obj.optJSONArray("apps") ?: JSONArray()
                val pkgs = (0 until appsArr.length()).mapNotNull { j ->
                    appsArr.optString(j).takeIf { it.isNotBlank() }
                }
                if (pkgs.isEmpty()) null
                else DesktopFolder(
                    id = obj.optString("id", "folder_$i"),
                    name = obj.optString("name", "Folder ${i + 1}"),
                    packageNames = pkgs
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeCounts(counts: Map<String, Int>): String {
        val obj = JSONObject()
        counts.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeCounts(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, Int>()
            obj.keys().forEach { key -> map[key] = obj.optInt(key, 0) }
            map
        }.getOrDefault(emptyMap())
    }

    private fun encodePinnedActivities(items: List<PinnedActivityItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("label", item.label)
            obj.put("pkg", item.packageName)
            obj.put("cls", item.activityName)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodePinnedActivities(raw: String?): List<PinnedActivityItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optString("id")
                val pkg = obj.optString("pkg")
                val cls = obj.optString("cls")
                if (id.isBlank() || pkg.isBlank() || cls.isBlank()) null
                else PinnedActivityItem(
                    id = id,
                    label = obj.optString("label", cls.substringAfterLast(".")),
                    packageName = pkg,
                    activityName = cls
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val MAX_DOCK_ICONS = 7
    }
}
