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

private val Context.launcherDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "haris_launcher_settings"
)

class LauncherPreferences(private val context: Context) {

    private object Keys {
        val DESKTOP_GRID = stringPreferencesKey("desktop_grid")
        val ICON_SIZE = intPreferencesKey("icon_size")
        val SHOW_LABELS = booleanPreferencesKey("show_labels")
        val WALLPAPER_SCROLLING = booleanPreferencesKey("wallpaper_scrolling")
        val ADD_NEW_APPS_TO_HOME = booleanPreferencesKey("add_new_apps_to_home")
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
        val DOCK_APPS = stringPreferencesKey("dock_apps")
        val ONBOARDING_PERMISSIONS_SHOWN = booleanPreferencesKey("onboarding_permissions_shown")
    }

    val settingsFlow: Flow<LauncherSettings> = context.launcherDataStore.data.map { prefs ->
        LauncherSettings(
            desktopGrid = prefs[Keys.DESKTOP_GRID] ?: "5x5",
            iconSize = (prefs[Keys.ICON_SIZE] ?: 100).coerceIn(80, 140),
            showLabels = prefs[Keys.SHOW_LABELS] ?: true,
            wallpaperScrolling = prefs[Keys.WALLPAPER_SCROLLING] ?: true,
            addNewAppsToHome = prefs[Keys.ADD_NEW_APPS_TO_HOME] ?: true,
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
            dockApps = decodeList(prefs[Keys.DOCK_APPS])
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
            prefs[Keys.ICON_SIZE] = settings.iconSize.coerceIn(80, 140)
            prefs[Keys.SHOW_LABELS] = settings.showLabels
            prefs[Keys.WALLPAPER_SCROLLING] = settings.wallpaperScrolling
            prefs[Keys.ADD_NEW_APPS_TO_HOME] = settings.addNewAppsToHome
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
            prefs[Keys.DOCK_APPS] = encodeList(settings.dockApps)
        }
    }

    suspend fun toggleHiddenApp(packageName: String) {
        updateSettings { current ->
            val updated = current.hiddenApps.toMutableSet()
            if (!updated.add(packageName)) {
                updated.remove(packageName)
            }
            current.copy(hiddenApps = updated)
        }
    }

    suspend fun addHomeApp(packageName: String) {
        updateSettings { current ->
            if (current.homeApps.contains(packageName)) current
            else current.copy(homeApps = current.homeApps + packageName)
        }
    }

    suspend fun removeHomeApp(packageName: String) {
        updateSettings { current ->
            current.copy(homeApps = current.homeApps.filterNot { it == packageName })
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
}
