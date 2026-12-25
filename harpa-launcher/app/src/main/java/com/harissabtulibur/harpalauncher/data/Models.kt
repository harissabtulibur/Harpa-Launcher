package com.harissabtulibur.harpalauncher.data

import android.content.Intent
import android.graphics.drawable.Drawable

data class AppInfo(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: Drawable?,
    val isHidden: Boolean = false,
    val isOnHome: Boolean = false,
    val installTime: Long = 0L,
    val versionName: String = "",
    val launchCount: Int = 0
)

data class AppShortcutItem(
    val id: String,
    val label: String,
    val packageName: String,
    val icon: Drawable?
)

data class DesktopFolder(
    val id: String,
    val name: String,
    val packageNames: List<String>
)

data class PinnedActivityItem(
    val id: String,
    val label: String,
    val packageName: String,
    val activityName: String
) {
    val shortClass: String
        get() = if (activityName.startsWith(packageName)) {
            activityName.removePrefix(packageName)
        } else {
            "." + activityName.substringAfterLast(".")
        }
}

data class CustomSearchKeyword(
    val keyword: String,
    val packageName: String,
    val label: String,
    val searchUrlTemplate: String = ""
)

data class KeywordPresetInfo(
    val key: String,
    val aliases: List<String>,
    val label: String,
    val packageName: String,
    val exampleQuery: String,
    val description: String
)

sealed class DesktopItem {
    data class EmptySlot(val slotIndex: Int) : DesktopItem()
    data class SingleApp(val app: AppInfo) : DesktopItem()
    data class ActivityShortcut(val shortcut: PinnedActivityItem, val icon: Drawable?) : DesktopItem()
    data class Folder(val folder: DesktopFolder, val apps: List<AppInfo>) : DesktopItem()
}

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

data class ContactSearchItem(
    val id: String,
    val displayName: String,
    val phoneNumber: String,
    val isWhatsApp: Boolean = false,
    val email: String = "",
    val waDataId: String = ""
)

data class ActivityEntryItem(
    val appLabel: String,
    val activityLabel: String = "",
    val packageName: String,
    val activityName: String,
    val exported: Boolean,
    val totalActivitiesInPackage: Int,
    val icon: Drawable?
) {
    val displayTitle: String
        get() = activityLabel.ifBlank {
            activityName.substringAfterLast(".").substringAfterLast("$")
        }

    val shortClassName: String
        get() = if (activityName.startsWith(packageName)) {
            activityName.removePrefix(packageName)
        } else {
            "." + activityName.substringAfterLast(".")
        }
}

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
    ACTIVITIES("Activities"),
    CONTACTS("Kontak"),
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
    data class SmartIntent(
        val id: String,
        val title: String,
        val subtitle: String,
        val targetType: String,
        val query: String,
        val customPackage: String = "",
        val customUrlTemplate: String = ""
    ) : SearchResultItem()
    data class App(val app: AppInfo) : SearchResultItem()
    data class ActivityEntry(val entry: ActivityEntryItem) : SearchResultItem()
    data class Contact(val contact: ContactSearchItem) : SearchResultItem()
    data class Setting(val setting: SystemSettingItem) : SearchResultItem()
    data class FileEntry(val file: IndexedFileItem) : SearchResultItem()
    data class WebFallback(val query: String) : SearchResultItem()
}

data class LauncherSettings(
    val desktopGrid: String = "5x6",
    val snapToGrid: Boolean = true,
    val iconSize: Int = 100,
    val showLabels: Boolean = true,
    val wallpaperScrolling: Boolean = true,
    val addNewAppsToHome: Boolean = false,
    val searchBarPosition: String = "bottom",
    val showCustomStatusBar: Boolean = false,
    val homeClockSizeSp: Int = 64,
    val homeDateSizeSp: Int = 16,
    val homeClockDraggable: Boolean = true,
    val homeClockOffsetX: Int = 124,
    val homeClockOffsetY: Int = 163,
    val myAppsGridColumns: Int = 4,
    val myAppsPopupPosition: String = "bottom",
    val myAppsBottomOffsetDp: Int = 24,
    val notificationBadgesEnabled: Boolean = true,
    val drawerStyle: String = "vertical",
    val drawerGrid: Int = 5,
    val drawerSearchBar: Boolean = true,
    val drawerSearchBarPosition: String = "bottom",
    val drawerTabBar: Boolean = true,
    val loadingIndicatorMode: String = "bar",
    val performanceMode: String = "normal",
    val disabledBuiltInKeywords: Set<String> = emptySet(),
    val enabledKeywordPackages: Set<String> = emptySet(),
    val hiddenApps: Set<String> = emptySet(),
    val dockEnabled: Boolean = true,
    val dockDraggable: Boolean = true,
    val dockPages: Int = 1,
    val dockIcons: Int = 7,
    val dockBackground: String = "rounded",
    val iconTheme: String = "rounded",
    val darkMode: String = "auto",
    val drawerBackground: String = "blur",
    val searchBarStyle: String = "pill",
    val gestureSwipeUp: String = "app_drawer",
    val gestureSwipeDown: String = "notifications",
    val gestureDoubleTap: String = "lock_screen",
    val gesturePinch: String = "overview",
    val fileSearchEnabled: Boolean = true,
    val indexedFolders: Set<String> = setOf("Semua"),
    val safStorageTreeUris: Set<String> = emptySet(),
    val homeApps: List<String> = emptyList(),
    val homePlacements: Map<String, Int> = emptyMap(),
    val homePageCount: Int = 1,
    val placedWidgets: List<PlacedWidgetItem> = emptyList(),
    val pinnedActivities: List<PinnedActivityItem> = emptyList(),
    val dockApps: List<String> = emptyList(),
    val folders: List<DesktopFolder> = emptyList(),
    val hudQuickApps: List<String> = emptyList(),
    val customSearchKeywords: List<CustomSearchKeyword> = emptyList(),
    val launchCounts: Map<String, Int> = emptyMap(),
    val lockLayout: Boolean = false,
    val focusMode: Boolean = false,
    val autoOrganizeFolders: Boolean = false,
    val ultraMinimalMode: Boolean = false,
    val textModeFontSizeSp: Int = 17,
    val drawerTextSizeSp: Int = 12,
    val drawerSliderAnimSizeSp: Int = 18,
    val drawerTransparencyPercent: Int = 20,
    val folderTransparencyPercent: Int = 60,
    val hudSizePercent: Int = 100,
    val hudColorMode: String = "random",
    val appCategoryOverrides: Map<String, String> = emptyMap(),
    val accentColor: String = "teal",
    val themeColor: String = "blue",
    val audioOverlayAlphaPercent: Int = 85
) {
    val desktopColumns: Int
        get() = desktopGrid.substringBefore("x").toIntOrNull()?.coerceIn(4, 6) ?: 5

    val desktopRows: Int
        get() = desktopGrid.substringAfter("x").toIntOrNull()?.coerceIn(4, 6) ?: 5
}

data class PlacedWidgetItem(
    val appWidgetId: Int,
    val providerPackage: String,
    val providerClass: String,
    val pageIndex: Int = 0,
    val heightDp: Int = 140,
    val xDp: Int = 0,
    val yDp: Int = 0,
    val widthDp: Int = 0
)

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
