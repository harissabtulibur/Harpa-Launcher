package com.harissabtulibur.harislauncher.data

import android.content.Intent
import android.graphics.drawable.Drawable

data class AppInfo(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: Drawable,
    val isHidden: Boolean = false,
    val isOnHome: Boolean = false,
    val installTime: Long = 0L,
    val versionName: String = ""
)

data class AppShortcutItem(
    val id: String,
    val label: String,
    val packageName: String,
    val icon: Drawable?
)

data class NovaActionItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val iconRes: Int,
    val keywords: List<String>
)

data class SystemSettingItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val keywords: List<String>,
    val intentAction: String,
    val category: String = "System"
)

data class IndexedFileItem(
    val id: Long,
    val name: String,
    val path: String,
    val mimeType: String,
    val extension: String,
    val category: FileCategory,
    val sizeBytes: Long,
    val dateModified: Long,
    val folderName: String,
    val contentUri: String
)

enum class FileCategory(val label: String) {
    IMAGE("Images"),
    VIDEO("Video"),
    AUDIO("Audio"),
    DOCUMENT("Docs"),
    ARCHIVE("Files"),
    APK("Files"),
    OTHER("Files")
}

enum class SearchFilter(val label: String) {
    ALL("Semua"),
    APPS("Apps"),
    FILES("Files"),
    IMAGES("Images"),
    VIDEO("Video"),
    DOCS("Docs"),
    AUDIO("Audio"),
    SETTINGS("Settings")
}

sealed class SearchResultItem {
    data class Header(val title: String, val count: Int) : SearchResultItem()
    data class NovaAction(val action: NovaActionItem) : SearchResultItem()
    data class App(val app: AppInfo) : SearchResultItem()
    data class Setting(val setting: SystemSettingItem) : SearchResultItem()
    data class FileEntry(val file: IndexedFileItem) : SearchResultItem()
    data class WebFallback(val query: String) : SearchResultItem()
}

data class LauncherSettings(
    val desktopGrid: String = "5x5",
    val iconSize: Int = 100,
    val showLabels: Boolean = true,
    val wallpaperScrolling: Boolean = true,
    val addNewAppsToHome: Boolean = true,
    val drawerStyle: String = "vertical",
    val drawerGrid: Int = 5,
    val drawerSearchBar: Boolean = true,
    val drawerTabBar: Boolean = true,
    val hiddenApps: Set<String> = emptySet(),
    val dockEnabled: Boolean = true,
    val dockPages: Int = 1,
    val dockIcons: Int = 5,
    val dockBackground: String = "rounded",
    val iconTheme: String = "rounded",
    val darkMode: String = "auto",
    val drawerBackground: String = "blur",
    val searchBarStyle: String = "nova",
    val gestureSwipeUp: String = "app_drawer",
    val gestureSwipeDown: String = "notifications",
    val gestureDoubleTap: String = "lock_screen",
    val gesturePinch: String = "overview",
    val fileSearchEnabled: Boolean = true,
    val indexedFolders: Set<String> = setOf("Semua"),
    val homeApps: List<String> = emptyList(),
    val dockApps: List<String> = emptyList()
) {
    val desktopColumns: Int
        get() = desktopGrid.substringBefore("x").toIntOrNull()?.coerceIn(4, 6) ?: 5

    val desktopRows: Int
        get() = desktopGrid.substringAfter("x").toIntOrNull()?.coerceIn(4, 6) ?: 5
}

data class WidgetInfoItem(
    val label: String,
    val packageName: String,
    val className: String,
    val minWidthDp: Int,
    val minHeightDp: Int,
    val preview: Drawable?
)

data class AppLaunchAction(
    val intent: Intent,
    val label: String
)
