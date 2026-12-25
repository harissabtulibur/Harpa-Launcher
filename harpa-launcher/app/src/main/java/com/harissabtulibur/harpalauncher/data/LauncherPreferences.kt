package com.harissabtulibur.harpalauncher.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.launcherDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "harpa_launcher_settings"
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
        val HOME_CLOCK_DRAGGABLE = booleanPreferencesKey("home_clock_draggable")
        val HOME_CLOCK_OFFSET_X = intPreferencesKey("home_clock_offset_x")
        val HOME_CLOCK_OFFSET_Y = intPreferencesKey("home_clock_offset_y")
        val MY_APPS_GRID_COLUMNS = intPreferencesKey("my_apps_grid_columns")
        val MY_APPS_POPUP_POSITION = stringPreferencesKey("my_apps_popup_position")
        val MY_APPS_BOTTOM_OFFSET_DP = intPreferencesKey("my_apps_bottom_offset_dp")
        val NOTIFICATION_BADGES_ENABLED = booleanPreferencesKey("notification_badges_enabled")
        val DRAWER_STYLE = stringPreferencesKey("drawer_style")
        val DRAWER_GRID = intPreferencesKey("drawer_grid")
        val DRAWER_SEARCH_BAR = booleanPreferencesKey("drawer_search_bar")
        val DRAWER_SEARCH_BAR_POSITION = stringPreferencesKey("drawer_search_bar_position")
        val DRAWER_TAB_BAR = booleanPreferencesKey("drawer_tab_bar")
        val LOADING_INDICATOR_MODE = stringPreferencesKey("loading_indicator_mode")
        val PERFORMANCE_MODE = stringPreferencesKey("performance_mode")
        val DISABLED_BUILTIN_KEYWORDS = stringSetPreferencesKey("disabled_builtin_keywords")
        val ENABLED_KEYWORD_PACKAGES = stringSetPreferencesKey("enabled_keyword_packages")
        val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
        val DOCK_ENABLED = booleanPreferencesKey("dock_enabled")
        val DOCK_DRAGGABLE = booleanPreferencesKey("dock_draggable")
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
        val SAF_STORAGE_TREE_URIS = stringSetPreferencesKey("saf_storage_tree_uris")
        val HOME_APPS = stringPreferencesKey("home_apps")
        val HOME_PLACEMENTS_JSON = stringPreferencesKey("home_placements_json")
        val HOME_PAGE_COUNT = intPreferencesKey("home_page_count")
        val PLACED_WIDGETS_JSON = stringPreferencesKey("placed_widgets_json")
        val PINNED_ACTIVITIES_JSON = stringPreferencesKey("pinned_activities_json")
        val DOCK_APPS = stringPreferencesKey("dock_apps")
        val FOLDERS_JSON = stringPreferencesKey("folders_json")
        val HUD_QUICK_APPS = stringPreferencesKey("hud_quick_apps")
        val CUSTOM_KEYWORDS_JSON = stringPreferencesKey("custom_keywords_json")
        val LAUNCH_COUNTS_JSON = stringPreferencesKey("launch_counts_json")
        val ONBOARDING_PERMISSIONS_SHOWN = booleanPreferencesKey("onboarding_permissions_shown")
        val AUTO_INDEXED_MEDIA = booleanPreferencesKey("auto_indexed_media")
        val AUTO_INDEXED_CONTACTS = booleanPreferencesKey("auto_indexed_contacts")
        val DEFAULT_DOCK_SEEDED = booleanPreferencesKey("default_dock_seeded")
        val LOCK_LAYOUT = booleanPreferencesKey("lock_layout")
        val FOCUS_MODE = booleanPreferencesKey("focus_mode")
        val AUTO_ORGANIZE_FOLDERS = booleanPreferencesKey("auto_organize_folders")
        val ULTRA_MINIMAL_MODE = booleanPreferencesKey("ultra_minimal_mode")
        val TEXT_MODE_FONT_SIZE_SP = intPreferencesKey("text_mode_font_size_sp")
        val DRAWER_TEXT_SIZE_SP = intPreferencesKey("drawer_text_size_sp")
        val DRAWER_SLIDER_ANIM_SIZE_SP = intPreferencesKey("drawer_slider_anim_size_sp")
        val DRAWER_TRANSPARENCY_PERCENT = intPreferencesKey("drawer_transparency_percent")
        val FOLDER_TRANSPARENCY_PERCENT = intPreferencesKey("folder_transparency_percent")
        val HUD_SIZE_PERCENT = intPreferencesKey("hud_size_percent")
        val HUD_COLOR_MODE = stringPreferencesKey("hud_color_mode")
        val APP_CATEGORY_OVERRIDES_JSON = stringPreferencesKey("app_category_overrides_json")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val THEME_COLOR = stringPreferencesKey("theme_color")
        val AUDIO_OVERLAY_ALPHA_PERCENT = intPreferencesKey("audio_overlay_alpha_percent")
    }

    val settingsFlow: Flow<LauncherSettings> = context.launcherDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
        val rawSearchStyle = prefs[Keys.SEARCH_BAR_STYLE] ?: "pill"
        LauncherSettings(
            desktopGrid = prefs[Keys.DESKTOP_GRID] ?: "5x6",
            snapToGrid = prefs[Keys.SNAP_TO_GRID] ?: true,
            iconSize = (prefs[Keys.ICON_SIZE] ?: 100).coerceIn(80, 140),
            showLabels = prefs[Keys.SHOW_LABELS] ?: true,
            wallpaperScrolling = prefs[Keys.WALLPAPER_SCROLLING] ?: true,
            addNewAppsToHome = prefs[Keys.ADD_NEW_APPS_TO_HOME] ?: false,
            searchBarPosition = if (prefs[Keys.SEARCH_BAR_POSITION] == "top") "top" else "bottom",
            showCustomStatusBar = prefs[Keys.SHOW_CUSTOM_STATUS_BAR] ?: false,
            homeClockSizeSp = (prefs[Keys.HOME_CLOCK_SIZE_SP] ?: 64).coerceIn(18, 64),
            homeDateSizeSp = (prefs[Keys.HOME_DATE_SIZE_SP] ?: 16).coerceIn(10, 26),
            homeClockDraggable = prefs[Keys.HOME_CLOCK_DRAGGABLE] ?: true,
            homeClockOffsetX = prefs[Keys.HOME_CLOCK_OFFSET_X] ?: 124,
            homeClockOffsetY = prefs[Keys.HOME_CLOCK_OFFSET_Y] ?: 163,
            myAppsGridColumns = (prefs[Keys.MY_APPS_GRID_COLUMNS] ?: 4).coerceIn(3, 5),
            myAppsPopupPosition = prefs[Keys.MY_APPS_POPUP_POSITION] ?: "bottom",
            myAppsBottomOffsetDp = (prefs[Keys.MY_APPS_BOTTOM_OFFSET_DP] ?: 24).coerceIn(0, 260),
            notificationBadgesEnabled = prefs[Keys.NOTIFICATION_BADGES_ENABLED] ?: true,
            drawerStyle = prefs[Keys.DRAWER_STYLE] ?: "vertical",
            drawerGrid = (prefs[Keys.DRAWER_GRID] ?: 5).coerceIn(4, 6),
            drawerSearchBar = prefs[Keys.DRAWER_SEARCH_BAR] ?: true,
            drawerSearchBarPosition = if (prefs[Keys.DRAWER_SEARCH_BAR_POSITION] == "top") "top" else "bottom",
            drawerTabBar = prefs[Keys.DRAWER_TAB_BAR] ?: true,
            loadingIndicatorMode = if (prefs[Keys.LOADING_INDICATOR_MODE] == "popup") "popup" else "bar",
            performanceMode = if (prefs[Keys.PERFORMANCE_MODE] == "light") "light" else "normal",
            disabledBuiltInKeywords = prefs[Keys.DISABLED_BUILTIN_KEYWORDS] ?: emptySet(),
            enabledKeywordPackages = prefs[Keys.ENABLED_KEYWORD_PACKAGES] ?: emptySet(),
            hiddenApps = prefs[Keys.HIDDEN_APPS] ?: emptySet(),
            dockEnabled = prefs[Keys.DOCK_ENABLED] ?: true,
            dockDraggable = prefs[Keys.DOCK_DRAGGABLE] ?: true,
            dockPages = (prefs[Keys.DOCK_PAGES] ?: 1).coerceIn(1, 3),
            dockIcons = (prefs[Keys.DOCK_ICONS] ?: 7).coerceIn(1, 7),
            dockBackground = prefs[Keys.DOCK_BACKGROUND] ?: "rounded",
            iconTheme = prefs[Keys.ICON_THEME] ?: "rounded",
            darkMode = prefs[Keys.DARK_MODE] ?: "auto",
            drawerBackground = prefs[Keys.DRAWER_BACKGROUND] ?: "blur",
            searchBarStyle = if (rawSearchStyle == "pixel") "pixel" else "pill",
            gestureSwipeUp = prefs[Keys.GESTURE_SWIPE_UP] ?: "app_drawer",
            gestureSwipeDown = prefs[Keys.GESTURE_SWIPE_DOWN] ?: "notifications",
            gestureDoubleTap = prefs[Keys.GESTURE_DOUBLE_TAP] ?: "lock_screen",
            gesturePinch = prefs[Keys.GESTURE_PINCH] ?: "overview",
            fileSearchEnabled = prefs[Keys.FILE_SEARCH_ENABLED] ?: true,
            indexedFolders = prefs[Keys.INDEXED_FOLDERS] ?: setOf("Semua"),
            safStorageTreeUris = prefs[Keys.SAF_STORAGE_TREE_URIS] ?: emptySet(),
            homeApps = decodeList(prefs[Keys.HOME_APPS]),
            homePlacements = decodeCounts(prefs[Keys.HOME_PLACEMENTS_JSON]),
            homePageCount = (prefs[Keys.HOME_PAGE_COUNT] ?: 1).coerceIn(1, 8),
            placedWidgets = decodePlacedWidgets(prefs[Keys.PLACED_WIDGETS_JSON]),
            pinnedActivities = decodePinnedActivities(prefs[Keys.PINNED_ACTIVITIES_JSON]),
            dockApps = decodeList(prefs[Keys.DOCK_APPS]).take(7),
            folders = decodeFolders(prefs[Keys.FOLDERS_JSON]),
            hudQuickApps = decodeList(prefs[Keys.HUD_QUICK_APPS]),
            customSearchKeywords = decodeCustomKeywords(prefs[Keys.CUSTOM_KEYWORDS_JSON]),
            launchCounts = decodeCounts(prefs[Keys.LAUNCH_COUNTS_JSON]),
            lockLayout = prefs[Keys.LOCK_LAYOUT] ?: false,
            focusMode = prefs[Keys.FOCUS_MODE] ?: false,
            autoOrganizeFolders = prefs[Keys.AUTO_ORGANIZE_FOLDERS] ?: false,
            ultraMinimalMode = prefs[Keys.ULTRA_MINIMAL_MODE] ?: false,
            textModeFontSizeSp = (prefs[Keys.TEXT_MODE_FONT_SIZE_SP] ?: 17).coerceIn(10, 100),
            drawerTextSizeSp = (prefs[Keys.DRAWER_TEXT_SIZE_SP] ?: 12).coerceIn(8, 100),
            drawerSliderAnimSizeSp = (prefs[Keys.DRAWER_SLIDER_ANIM_SIZE_SP] ?: 18).coerceIn(10, 100),
            drawerTransparencyPercent = (prefs[Keys.DRAWER_TRANSPARENCY_PERCENT] ?: 20).coerceIn(0, 100),
            folderTransparencyPercent = (prefs[Keys.FOLDER_TRANSPARENCY_PERCENT] ?: 60).coerceIn(0, 100),
            hudSizePercent = (prefs[Keys.HUD_SIZE_PERCENT] ?: 100).coerceIn(70, 130),
            hudColorMode = if (prefs[Keys.HUD_COLOR_MODE] == "accent") "accent" else "random",
            appCategoryOverrides = decodeStringMap(prefs[Keys.APP_CATEGORY_OVERRIDES_JSON]),
            accentColor = prefs[Keys.ACCENT_COLOR] ?: "teal",
            themeColor = prefs[Keys.THEME_COLOR]
                ?: com.harissabtulibur.harpalauncher.util.ThemeManager.getThemeColor(context),
            audioOverlayAlphaPercent = (prefs[Keys.AUDIO_OVERLAY_ALPHA_PERCENT] ?: 85).coerceIn(15, 100)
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
            prefs[Keys.HOME_CLOCK_DRAGGABLE] = settings.homeClockDraggable
            prefs[Keys.LOCK_LAYOUT] = settings.lockLayout
            prefs[Keys.FOCUS_MODE] = settings.focusMode
            prefs[Keys.AUTO_ORGANIZE_FOLDERS] = settings.autoOrganizeFolders
            prefs[Keys.ULTRA_MINIMAL_MODE] = settings.ultraMinimalMode
            prefs[Keys.TEXT_MODE_FONT_SIZE_SP] = settings.textModeFontSizeSp.coerceIn(10, 100)
            prefs[Keys.DRAWER_TEXT_SIZE_SP] = settings.drawerTextSizeSp.coerceIn(8, 100)
            prefs[Keys.DRAWER_SLIDER_ANIM_SIZE_SP] = settings.drawerSliderAnimSizeSp.coerceIn(10, 100)
            prefs[Keys.DRAWER_TRANSPARENCY_PERCENT] = settings.drawerTransparencyPercent.coerceIn(0, 100)
            prefs[Keys.FOLDER_TRANSPARENCY_PERCENT] = settings.folderTransparencyPercent.coerceIn(0, 100)
            prefs[Keys.HUD_SIZE_PERCENT] = settings.hudSizePercent.coerceIn(70, 130)
            prefs[Keys.HUD_COLOR_MODE] = if (settings.hudColorMode == "accent") "accent" else "random"
            prefs[Keys.APP_CATEGORY_OVERRIDES_JSON] = encodeStringMap(settings.appCategoryOverrides)
            prefs[Keys.ACCENT_COLOR] = com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(settings.accentColor)
            prefs[Keys.THEME_COLOR] = com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(settings.themeColor)
            prefs[Keys.AUDIO_OVERLAY_ALPHA_PERCENT] = settings.audioOverlayAlphaPercent.coerceIn(15, 100)
            prefs[Keys.HOME_CLOCK_OFFSET_X] = settings.homeClockOffsetX
            prefs[Keys.HOME_CLOCK_OFFSET_Y] = settings.homeClockOffsetY
            prefs[Keys.MY_APPS_GRID_COLUMNS] = settings.myAppsGridColumns.coerceIn(3, 5)
            prefs[Keys.MY_APPS_POPUP_POSITION] = settings.myAppsPopupPosition
            prefs[Keys.MY_APPS_BOTTOM_OFFSET_DP] = settings.myAppsBottomOffsetDp.coerceIn(0, 260)
            prefs[Keys.NOTIFICATION_BADGES_ENABLED] = settings.notificationBadgesEnabled
            prefs[Keys.DRAWER_STYLE] = settings.drawerStyle
            prefs[Keys.DRAWER_GRID] = settings.drawerGrid.coerceIn(4, 6)
            prefs[Keys.DRAWER_SEARCH_BAR] = settings.drawerSearchBar
            prefs[Keys.DRAWER_SEARCH_BAR_POSITION] = if (settings.drawerSearchBarPosition == "bottom") "bottom" else "top"
            prefs[Keys.DRAWER_TAB_BAR] = settings.drawerTabBar
            prefs[Keys.LOADING_INDICATOR_MODE] = if (settings.loadingIndicatorMode == "popup") "popup" else "bar"
            prefs[Keys.PERFORMANCE_MODE] = if (settings.performanceMode == "light") "light" else "normal"
            prefs[Keys.DISABLED_BUILTIN_KEYWORDS] = settings.disabledBuiltInKeywords
            prefs[Keys.ENABLED_KEYWORD_PACKAGES] = settings.enabledKeywordPackages
            prefs[Keys.HIDDEN_APPS] = settings.hiddenApps
            prefs[Keys.DOCK_ENABLED] = settings.dockEnabled
            prefs[Keys.DOCK_DRAGGABLE] = settings.dockDraggable
            prefs[Keys.DOCK_PAGES] = settings.dockPages.coerceIn(1, 3)
            prefs[Keys.DOCK_ICONS] = settings.dockIcons.coerceIn(1, 7)
            prefs[Keys.DOCK_BACKGROUND] = settings.dockBackground
            prefs[Keys.ICON_THEME] = settings.iconTheme
            prefs[Keys.DARK_MODE] = settings.darkMode
            prefs[Keys.DRAWER_BACKGROUND] = settings.drawerBackground
            prefs[Keys.SEARCH_BAR_STYLE] = if (settings.searchBarStyle == "pixel") "pixel" else "pill"
            prefs[Keys.GESTURE_SWIPE_UP] = settings.gestureSwipeUp
            prefs[Keys.GESTURE_SWIPE_DOWN] = settings.gestureSwipeDown
            prefs[Keys.GESTURE_DOUBLE_TAP] = settings.gestureDoubleTap
            prefs[Keys.GESTURE_PINCH] = settings.gesturePinch
            prefs[Keys.FILE_SEARCH_ENABLED] = settings.fileSearchEnabled
            prefs[Keys.INDEXED_FOLDERS] = settings.indexedFolders
            prefs[Keys.SAF_STORAGE_TREE_URIS] = settings.safStorageTreeUris
            prefs[Keys.HOME_APPS] = encodeList(settings.homeApps)
            prefs[Keys.HOME_PLACEMENTS_JSON] = encodeCounts(settings.homePlacements)
            prefs[Keys.HOME_PAGE_COUNT] = settings.homePageCount.coerceIn(1, 8)
            prefs[Keys.PLACED_WIDGETS_JSON] = encodePlacedWidgets(settings.placedWidgets)
            prefs[Keys.PINNED_ACTIVITIES_JSON] = encodePinnedActivities(settings.pinnedActivities)
            prefs[Keys.DOCK_APPS] = encodeList(settings.dockApps.take(7))
            prefs[Keys.FOLDERS_JSON] = encodeFolders(settings.folders)
            prefs[Keys.HUD_QUICK_APPS] = encodeList(settings.hudQuickApps)
            prefs[Keys.CUSTOM_KEYWORDS_JSON] = encodeCustomKeywords(settings.customSearchKeywords)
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

    suspend fun setAppCategory(packageName: String, category: String) {
        updateSettings { current ->
            val updated = current.appCategoryOverrides.toMutableMap()
            if (category.isBlank() || category == "Auto") {
                updated.remove(packageName)
            } else {
                updated[packageName] = category.trim()
            }
            current.copy(appCategoryOverrides = updated)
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

    suspend fun removePackageEverywhere(packageName: String) {
        if (packageName.isBlank()) return
        updateSettings { current ->
            val nextPlacements = current.homePlacements.toMutableMap().apply { remove(packageName) }
            val updatedFolders = current.folders.mapNotNull { folder ->
                val remaining = folder.packageNames.filterNot { it == packageName }
                if (remaining.isEmpty()) {
                    nextPlacements.remove(folder.id)
                    null
                } else {
                    folder.copy(packageNames = remaining)
                }
            }
            val removedShortcutIds = current.pinnedActivities
                .filter { it.packageName == packageName }
                .map { it.id }
                .toSet()
            removedShortcutIds.forEach { nextPlacements.remove(it) }
            val updatedOverrides = current.appCategoryOverrides.toMutableMap().apply { remove(packageName) }
            val updatedCounts = current.launchCounts.toMutableMap().apply { remove(packageName) }

            current.copy(
                homeApps = current.homeApps.filterNot { it == packageName },
                dockApps = current.dockApps.filterNot { it == packageName },
                folders = updatedFolders,
                hiddenApps = current.hiddenApps - packageName,
                pinnedActivities = current.pinnedActivities.filterNot { it.packageName == packageName },
                hudQuickApps = current.hudQuickApps.filterNot { it == packageName },
                enabledKeywordPackages = current.enabledKeywordPackages - packageName,
                customSearchKeywords = current.customSearchKeywords.filterNot { it.packageName == packageName },
                appCategoryOverrides = updatedOverrides,
                launchCounts = updatedCounts,
                homePlacements = nextPlacements
            )
        }

        // Bersihkan juga cache SharedPreferences legacy jika ada
        runCatching {
            val legacyPrefs = listOf("folder_prefs", "dock_prefs", "hidden_apps")
            legacyPrefs.forEach { prefsName ->
                val sp = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                val editor = sp.edit()
                var changed = false
                sp.all.forEach { (key, value) ->
                    when {
                        key == packageName -> {
                            editor.remove(key)
                            changed = true
                        }
                        value is Set<*> && value.contains(packageName) -> {
                            val filtered = value.filterIsInstance<String>().filterNot { it == packageName }.toSet()
                            if (filtered.isEmpty()) editor.remove(key) else editor.putStringSet(key, filtered)
                            changed = true
                        }
                        value is String && value == packageName -> {
                            editor.remove(key)
                            changed = true
                        }
                    }
                }
                if (changed) editor.apply()
            }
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

    suspend fun setHomeClockOffset(offsetXPx: Int, offsetYPx: Int) {
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.HOME_CLOCK_OFFSET_X] = offsetXPx
            prefs[Keys.HOME_CLOCK_OFFSET_Y] = offsetYPx
        }
    }

    suspend fun setMyAppsGridColumns(columns: Int) {
        updateSettings { it.copy(myAppsGridColumns = columns.coerceIn(3, 5)) }
    }

    suspend fun setMyAppsPopupPosition(pos: String) {
        val valid = if (pos in setOf("bottom", "lower", "center")) pos else "bottom"
        val offset = when (valid) {
            "bottom" -> 24
            "lower" -> 110
            else -> 0
        }
        updateSettings { it.copy(myAppsPopupPosition = valid, myAppsBottomOffsetDp = offset) }
    }

    suspend fun setDockApps(packageNames: List<String>) {
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.DOCK_APPS] = encodeList(packageNames.take(MAX_DOCK_ICONS))
        }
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

    suspend fun addCustomKeyword(item: CustomSearchKeyword) {
        val normalized = item.keyword.trim().lowercase()
        if (normalized.isBlank() || item.packageName.isBlank()) return
        updateSettings { current ->
            val filtered = current.customSearchKeywords.filterNot { it.keyword.equals(normalized, true) }
            current.copy(
                customSearchKeywords = filtered + item.copy(keyword = normalized)
            )
        }
    }

    suspend fun removeCustomKeyword(keyword: String) {
        updateSettings { current ->
            current.copy(
                customSearchKeywords = current.customSearchKeywords.filterNot { it.keyword.equals(keyword, true) }
            )
        }
    }

    suspend fun setDrawerSearchBarPosition(position: String) {
        val valid = if (position == "bottom") "bottom" else "top"
        updateSettings { it.copy(drawerSearchBarPosition = valid) }
    }

    suspend fun setLoadingIndicatorMode(mode: String) {
        val valid = if (mode == "popup") "popup" else "bar"
        updateSettings { it.copy(loadingIndicatorMode = valid) }
    }

    suspend fun setPerformanceMode(mode: String) {
        val valid = if (mode == "light") "light" else "normal"
        updateSettings { it.copy(performanceMode = valid) }
    }

    suspend fun setDisabledBuiltInKeywords(keys: Set<String>) {
        updateSettings { it.copy(disabledBuiltInKeywords = keys) }
    }

    suspend fun setEnabledKeywordPackages(packages: Set<String>) {
        updateSettings { it.copy(enabledKeywordPackages = packages) }
    }

    suspend fun addSafTreeUri(uriString: String) {
        if (uriString.isBlank()) return
        updateSettings { it.copy(safStorageTreeUris = it.safStorageTreeUris + uriString) }
    }

    suspend fun clearSafTreeUris() {
        updateSettings { it.copy(safStorageTreeUris = emptySet()) }
    }

    suspend fun addHomePage(): Int {
        var newCount = 1
        updateSettings { current ->
            newCount = (current.homePageCount + 1).coerceAtMost(8)
            current.copy(homePageCount = newCount)
        }
        return newCount
    }

    suspend fun removeHomePage(pageIndex: Int): List<Int> {
        val deletedWidgetIds = mutableListOf<Int>()
        updateSettings { current ->
            val pageSize = (current.desktopColumns * current.desktopRows).coerceAtLeast(16)
            val maxSlot = current.homePlacements.values.maxOrNull() ?: 0
            val maxWidgetPage = current.placedWidgets.maxOfOrNull { it.pageIndex } ?: 0
            val totalPages = maxOf(current.homePageCount, (maxSlot / pageSize) + 1, maxWidgetPage + 1).coerceAtLeast(1)
            if (totalPages <= 1 || pageIndex !in 0 until totalPages) return@updateSettings current

            val newPlacements = mutableMapOf<String, Int>()
            current.homePlacements.forEach { (key, slot) ->
                val p = slot / pageSize
                val offset = slot % pageSize
                when {
                    p < pageIndex -> newPlacements[key] = slot
                    p == pageIndex -> {
                        val fallbackPage = (pageIndex - 1).coerceAtLeast(0)
                        var targetSlot = fallbackPage * pageSize + offset
                        while (targetSlot in newPlacements.values) targetSlot++
                        newPlacements[key] = targetSlot
                    }
                    else -> newPlacements[key] = (p - 1) * pageSize + offset
                }
            }

            val updatedWidgets = current.placedWidgets.map { w ->
                when {
                    w.pageIndex < pageIndex -> w
                    w.pageIndex == pageIndex -> w.copy(pageIndex = (pageIndex - 1).coerceAtLeast(0))
                    else -> w.copy(pageIndex = w.pageIndex - 1)
                }
            }

            current.copy(
                homePageCount = (totalPages - 1).coerceAtLeast(1),
                homePlacements = newPlacements,
                placedWidgets = updatedWidgets
            )
        }
        return deletedWidgetIds
    }

    suspend fun addPlacedWidget(widget: PlacedWidgetItem) {
        updateSettings { current ->
            val filtered = current.placedWidgets.filterNot { it.appWidgetId == widget.appWidgetId }
            val nextPageCount = maxOf(current.homePageCount, widget.pageIndex + 1).coerceIn(1, 8)
            current.copy(
                placedWidgets = filtered + widget,
                homePageCount = nextPageCount
            )
        }
    }

    suspend fun removePlacedWidget(appWidgetId: Int) {
        updateSettings { current ->
            current.copy(placedWidgets = current.placedWidgets.filterNot { it.appWidgetId == appWidgetId })
        }
    }

    suspend fun updatePlacedWidgetHeight(appWidgetId: Int, heightDp: Int) {
        updateSettings { current ->
            current.copy(
                placedWidgets = current.placedWidgets.map { w ->
                    if (w.appWidgetId == appWidgetId) w.copy(heightDp = heightDp.coerceIn(64, 420)) else w
                }
            )
        }
    }

    suspend fun updatePlacedWidgetBounds(
        appWidgetId: Int,
        xDp: Int,
        yDp: Int,
        widthDp: Int,
        heightDp: Int
    ) {
        updateSettings { current ->
            current.copy(
                placedWidgets = current.placedWidgets.map { w ->
                    if (w.appWidgetId == appWidgetId) {
                        w.copy(
                            xDp = xDp.coerceAtLeast(0),
                            yDp = yDp.coerceAtLeast(0),
                            widthDp = if (widthDp <= 0) 0 else widthDp.coerceIn(110, 600),
                            heightDp = heightDp.coerceIn(64, 420)
                        )
                    } else w
                }
            )
        }
    }

    suspend fun movePlacedWidgetToPage(appWidgetId: Int, targetPage: Int) {
        updateSettings { current ->
            val clamped = targetPage.coerceIn(0, 7)
            current.copy(
                placedWidgets = current.placedWidgets.map { w ->
                    if (w.appWidgetId == appWidgetId) w.copy(pageIndex = clamped) else w
                },
                homePageCount = maxOf(current.homePageCount, clamped + 1).coerceIn(1, 8)
            )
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
        context.launcherDataStore.edit { prefs ->
            val counts = decodeCounts(prefs[Keys.LAUNCH_COUNTS_JSON]).toMutableMap()
            counts[packageName] = (counts[packageName] ?: 0) + 1
            prefs[Keys.LAUNCH_COUNTS_JSON] = encodeCounts(counts)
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
        context.launcherDataStore.edit { it[Keys.DEFAULT_DOCK_SEEDED] = false }
    }

    suspend fun isOnboardingPermissionsShown(): Boolean =
        context.launcherDataStore.data.first()[Keys.ONBOARDING_PERMISSIONS_SHOWN] ?: false

    suspend fun markOnboardingPermissionsShown() {
        context.launcherDataStore.edit { it[Keys.ONBOARDING_PERMISSIONS_SHOWN] = true }
    }

    suspend fun isAutoIndexedMedia(): Boolean =
        context.launcherDataStore.data.first()[Keys.AUTO_INDEXED_MEDIA] ?: false

    suspend fun markAutoIndexedMedia() {
        context.launcherDataStore.edit { it[Keys.AUTO_INDEXED_MEDIA] = true }
    }

    suspend fun isAutoIndexedContacts(): Boolean =
        context.launcherDataStore.data.first()[Keys.AUTO_INDEXED_CONTACTS] ?: false

    suspend fun markAutoIndexedContacts() {
        context.launcherDataStore.edit { it[Keys.AUTO_INDEXED_CONTACTS] = true }
    }

    suspend fun isDefaultDockSeeded(): Boolean =
        context.launcherDataStore.data.first()[Keys.DEFAULT_DOCK_SEEDED] ?: false

    suspend fun markDefaultDockSeeded(dockPackages: List<String> = emptyList()) {
        context.launcherDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_DOCK_SEEDED] = true
            if (dockPackages.isNotEmpty()) {
                prefs[Keys.DOCK_APPS] = encodeList(dockPackages.take(MAX_DOCK_ICONS))
                prefs[Keys.DOCK_ICONS] = MAX_DOCK_ICONS
            }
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

    private fun encodeCustomKeywords(items: List<CustomSearchKeyword>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("keyword", item.keyword)
                put("pkg", item.packageName)
                put("label", item.label)
                put("url", item.searchUrlTemplate)
            })
        }
        return arr.toString()
    }

    private fun decodeCustomKeywords(raw: String?): List<CustomSearchKeyword> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val kw = obj.optString("keyword").trim().lowercase()
                val pkg = obj.optString("pkg").trim()
                if (kw.isBlank() || pkg.isBlank()) null
                else CustomSearchKeyword(
                    keyword = kw,
                    packageName = pkg,
                    label = obj.optString("label", kw),
                    searchUrlTemplate = obj.optString("url", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodePlacedWidgets(items: List<PlacedWidgetItem>): String {
        val arr = JSONArray()
        items.forEach { w ->
            arr.put(JSONObject().apply {
                put("id", w.appWidgetId)
                put("pkg", w.providerPackage)
                put("cls", w.providerClass)
                put("page", w.pageIndex)
                put("heightDp", w.heightDp)
                put("xDp", w.xDp)
                put("yDp", w.yDp)
                put("widthDp", w.widthDp)
            })
        }
        return arr.toString()
    }

    private fun decodePlacedWidgets(raw: String?): List<PlacedWidgetItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optInt("id", -1)
                val pkg = obj.optString("pkg")
                val cls = obj.optString("cls")
                if (id < 0 || pkg.isBlank() || cls.isBlank()) null
                else PlacedWidgetItem(
                    appWidgetId = id,
                    providerPackage = pkg,
                    providerClass = cls,
                    pageIndex = obj.optInt("page", 0).coerceAtLeast(0),
                    heightDp = obj.optInt("heightDp", 140).coerceIn(64, 420),
                    xDp = obj.optInt("xDp", 0).coerceAtLeast(0),
                    yDp = obj.optInt("yDp", 0).coerceAtLeast(0),
                    widthDp = obj.optInt("widthDp", 0).coerceAtLeast(0)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeStringMap(map: Map<String, String>): String {
        val obj = JSONObject()
        map.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) obj.put(k, v)
        }
        return obj.toString()
    }

    private fun decodeStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = linkedMapOf<String, String>()
            obj.keys().forEach { key ->
                val v = obj.optString(key).trim()
                if (key.isNotBlank() && v.isNotBlank()) map[key] = v
            }
            map
        }.getOrDefault(emptyMap())
    }

    companion object {
        const val MAX_DOCK_ICONS = 7
    }
}
