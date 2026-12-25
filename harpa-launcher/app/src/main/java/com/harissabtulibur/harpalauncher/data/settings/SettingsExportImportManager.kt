package com.harissabtulibur.harpalauncher.data.settings

import android.content.Context
import android.net.Uri
import com.harissabtulibur.harpalauncher.AppConstants
import com.harissabtulibur.harpalauncher.data.CustomSearchKeyword
import com.harissabtulibur.harpalauncher.data.DesktopFolder
import com.harissabtulibur.harpalauncher.data.LauncherSettings
import com.harissabtulibur.harpalauncher.data.PinnedActivityItem
import com.harissabtulibur.harpalauncher.data.PlacedWidgetItem
import com.harissabtulibur.harpalauncher.data.db.QuickNoteEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter

data class LauncherBackupBundle(
    val settings: LauncherSettings,
    val quickNotes: List<QuickNoteEntity> = emptyList(),
    val hasQuickNotesField: Boolean = false
)

class SettingsExportImportManager(private val context: Context) {

    fun exportToJsonString(
        settings: LauncherSettings,
        quickNotes: List<QuickNoteEntity> = emptyList()
    ): String {
        val foldersArr = JSONArray()
        settings.folders.forEach { f ->
            foldersArr.put(JSONObject().apply {
                put("id", f.id)
                put("name", f.name)
                put("apps", JSONArray(f.packageNames))
            })
        }

        val pinnedArr = JSONArray()
        settings.pinnedActivities.forEach { p ->
            pinnedArr.put(JSONObject().apply {
                put("id", p.id)
                put("label", p.label)
                put("pkg", p.packageName)
                put("cls", p.activityName)
            })
        }

        val customKwArr = JSONArray()
        settings.customSearchKeywords.forEach { k ->
            customKwArr.put(JSONObject().apply {
                put("keyword", k.keyword)
                put("pkg", k.packageName)
                put("label", k.label)
                put("url", k.searchUrlTemplate)
            })
        }

        val notesArr = JSONArray()
        quickNotes.forEach { n ->
            notesArr.put(JSONObject().apply {
                put("id", n.id)
                put("title", n.title)
                put("content", n.content)
                put("updatedAt", n.updatedAt)
            })
        }

        val catOverridesObj = JSONObject()
        settings.appCategoryOverrides.forEach { (pkg, cat) ->
            catOverridesObj.put(pkg, cat)
        }

        val json = JSONObject().apply {
            put("version", AppConstants.BACKUP_SCHEMA_VERSION)
            put("appName", AppConstants.APP_NAME)
            put("exportedAt", System.currentTimeMillis())
            put("desktopGrid", settings.desktopGrid)
            put("snapToGrid", settings.snapToGrid)
            put("iconSize", settings.iconSize)
            put("showLabels", settings.showLabels)
            put("wallpaperScrolling", settings.wallpaperScrolling)
            put("addNewAppsToHome", settings.addNewAppsToHome)
            put("searchBarPosition", settings.searchBarPosition)
            put("showCustomStatusBar", settings.showCustomStatusBar)
            put("homeClockSizeSp", settings.homeClockSizeSp)
            put("homeDateSizeSp", settings.homeDateSizeSp)
            put("homeClockDraggable", settings.homeClockDraggable)
            put("lockLayout", settings.lockLayout)
            put("focusMode", settings.focusMode)
            put("autoOrganizeFolders", settings.autoOrganizeFolders)
            put("ultraMinimalMode", settings.ultraMinimalMode)
            put("textModeFontSizeSp", settings.textModeFontSizeSp.coerceIn(10, 100))
            put("drawerTextSizeSp", settings.drawerTextSizeSp.coerceIn(8, 100))
            put("drawerSliderAnimSizeSp", settings.drawerSliderAnimSizeSp.coerceIn(10, 100))
            put("drawerTransparencyPercent", settings.drawerTransparencyPercent.coerceIn(0, 100))
            put("folderTransparencyPercent", settings.folderTransparencyPercent.coerceIn(0, 100))
            put("hudSizePercent", settings.hudSizePercent.coerceIn(70, 130))
            put("hudColorMode", if (settings.hudColorMode == "accent") "accent" else "random")
            put("appCategoryOverrides", catOverridesObj)
            put("accentColor", com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(settings.accentColor))
            put("themeColor", com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(settings.themeColor))
            put("homeClockOffsetX", settings.homeClockOffsetX)
            put("homeClockOffsetY", settings.homeClockOffsetY)
            put("myAppsGridColumns", settings.myAppsGridColumns)
            put("myAppsPopupPosition", settings.myAppsPopupPosition)
            put("myAppsBottomOffsetDp", settings.myAppsBottomOffsetDp)
            put("notificationBadgesEnabled", settings.notificationBadgesEnabled)
            put("drawerStyle", settings.drawerStyle)
            put("drawerGrid", settings.drawerGrid)
            put("drawerSearchBar", settings.drawerSearchBar)
            put("drawerSearchBarPosition", settings.drawerSearchBarPosition)
            put("drawerTabBar", settings.drawerTabBar)
            put("loadingIndicatorMode", settings.loadingIndicatorMode)
            put("performanceMode", settings.performanceMode)
            put("disabledBuiltInKeywords", JSONArray(settings.disabledBuiltInKeywords.toList()))
            put("enabledKeywordPackages", JSONArray(settings.enabledKeywordPackages.toList()))
            put("hiddenApps", JSONArray(settings.hiddenApps.toList()))
            put("dockEnabled", settings.dockEnabled)
            put("dockDraggable", settings.dockDraggable)
            put("dockPages", settings.dockPages)
            put("dockIcons", settings.dockIcons)
            put("dockBackground", settings.dockBackground)
            put("iconTheme", settings.iconTheme)
            put("darkMode", settings.darkMode)
            put("drawerBackground", settings.drawerBackground)
            put("searchBarStyle", settings.searchBarStyle)
            put("gestureSwipeUp", settings.gestureSwipeUp)
            put("gestureSwipeDown", settings.gestureSwipeDown)
            put("gestureDoubleTap", settings.gestureDoubleTap)
            put("gesturePinch", settings.gesturePinch)
            put("fileSearchEnabled", settings.fileSearchEnabled)
            put("indexedFolders", JSONArray(settings.indexedFolders.toList()))
            put("safStorageTreeUris", JSONArray(settings.safStorageTreeUris.toList()))
            put("homeApps", JSONArray(settings.homeApps))
            val placementsObj = JSONObject()
            settings.homePlacements.forEach { (k, v) -> placementsObj.put(k, v) }
            put("homePlacements", placementsObj)
            put("homePageCount", settings.homePageCount.coerceIn(1, 8))
            val widgetsArr = JSONArray()
            settings.placedWidgets.forEach { w ->
                widgetsArr.put(JSONObject().apply {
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
            put("placedWidgets", widgetsArr)
            put("pinnedActivities", pinnedArr)
            put("dockApps", JSONArray(settings.dockApps))
            put("folders", foldersArr)
            put("hudQuickApps", JSONArray(settings.hudQuickApps))
            put("customSearchKeywords", customKwArr)
            put("quickNotes", notesArr)
        }
        return json.toString(2)
    }

    fun writeSettingsToUri(
        uri: Uri,
        settings: LauncherSettings,
        quickNotes: List<QuickNoteEntity> = emptyList()
    ): Result<Unit> = runCatching {
        val content = exportToJsonString(settings, quickNotes)
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            OutputStreamWriter(stream, Charsets.UTF_8).use { writer ->
                writer.write(content)
                writer.flush()
            }
        } ?: error("Tidak dapat membuka lokasi penyimpanan untuk menulis file.")
    }

    fun readSettingsFromUri(uri: Uri): Result<LauncherSettings> = runCatching {
        readBackupBundleFromUri(uri).getOrThrow().settings
    }

    fun readBackupBundleFromUri(uri: Uri): Result<LauncherBackupBundle> = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } ?: error("Tidak dapat membaca file JSON.")
        parseBackupBundle(raw)
    }

    fun parseJson(raw: String): LauncherSettings = parseBackupBundle(raw).settings

    fun parseBackupBundle(raw: String): LauncherBackupBundle {
        val json = JSONObject(raw)
        if (!json.has("version")) {
            error("Format JSON tidak valid: field 'version' tidak ditemukan.")
        }
        val version = json.optInt("version", -1)
        if (version < 1) {
            error("Versi schema backup tidak didukung: $version")
        }

        val desktopGrid = json.optString("desktopGrid", "5x6")
        val validGrids = setOf("4x4", "4x5", "5x5", "5x6", "6x5", "6x6")
        val sanitizedGrid = if (desktopGrid in validGrids) desktopGrid else "5x6"

        val foldersArr = json.optJSONArray("folders") ?: JSONArray()
        val folders = (0 until foldersArr.length()).mapNotNull { i ->
            val obj = foldersArr.optJSONObject(i) ?: return@mapNotNull null
            val pkgs = obj.optStringArray("apps")
            if (pkgs.isEmpty()) null
            else DesktopFolder(
                id = obj.optString("id", "folder_$i"),
                name = obj.optString("name", "Folder ${i + 1}"),
                packageNames = pkgs
            )
        }

        val pinnedArr = json.optJSONArray("pinnedActivities") ?: JSONArray()
        val pinned = (0 until pinnedArr.length()).mapNotNull { i ->
            val obj = pinnedArr.optJSONObject(i) ?: return@mapNotNull null
            val id = obj.optString("id")
            val pkg = obj.optString("pkg")
            val cls = obj.optString("cls")
            if (id.isBlank() || pkg.isBlank() || cls.isBlank()) null
            else PinnedActivityItem(id, obj.optString("label", cls.substringAfterLast(".")), pkg, cls)
        }

        val customKwArr = json.optJSONArray("customSearchKeywords") ?: JSONArray()
        val customKeywords = (0 until customKwArr.length()).mapNotNull { i ->
            val obj = customKwArr.optJSONObject(i) ?: return@mapNotNull null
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

        val placementsMap = mutableMapOf<String, Int>()
        val placementsObj = json.optJSONObject("homePlacements")
        placementsObj?.keys()?.forEach { key ->
            placementsMap[key] = placementsObj.optInt(key, 0)
        }

        val catOverrides = mutableMapOf<String, String>()
        val catOverridesObj = json.optJSONObject("appCategoryOverrides")
        catOverridesObj?.keys()?.forEach { pkg ->
            val cat = catOverridesObj.optString(pkg).trim()
            if (pkg.isNotBlank() && cat.isNotBlank()) catOverrides[pkg] = cat
        }

        val hasNotes = json.has("quickNotes")
        val notesArr = json.optJSONArray("quickNotes") ?: JSONArray()
        val notes = (0 until notesArr.length()).mapNotNull { i ->
            val obj = notesArr.optJSONObject(i) ?: return@mapNotNull null
            val title = obj.optString("title").trim()
            val content = obj.optString("content")
            if (title.isBlank() && content.isBlank()) null
            else QuickNoteEntity(
                id = obj.optLong("id", 0L),
                title = title.ifBlank { "Catatan Tanpa Judul" },
                content = content,
                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
            )
        }

        val rawSearchStyle = json.optString("searchBarStyle", "pill")
        val popupPos = json.optString("myAppsPopupPosition", "bottom")
        val validPopupPos = if (popupPos in setOf("bottom", "lower", "center")) popupPos else "bottom"

        val parsedSettings = LauncherSettings(
            desktopGrid = sanitizedGrid,
            snapToGrid = json.optBoolean("snapToGrid", true),
            iconSize = json.optInt("iconSize", 100).coerceIn(80, 140),
            showLabels = json.optBoolean("showLabels", true),
            wallpaperScrolling = json.optBoolean("wallpaperScrolling", true),
            addNewAppsToHome = json.optBoolean("addNewAppsToHome", false),
            searchBarPosition = if (json.optString("searchBarPosition", "bottom") == "top") "top" else "bottom",
            showCustomStatusBar = json.optBoolean("showCustomStatusBar", false),
            homeClockSizeSp = json.optInt("homeClockSizeSp", 64).coerceIn(18, 64),
            homeDateSizeSp = json.optInt("homeDateSizeSp", 16).coerceIn(10, 26),
            homeClockDraggable = json.optBoolean("homeClockDraggable", true),
            lockLayout = json.optBoolean("lockLayout", false),
            focusMode = json.optBoolean("focusMode", false),
            autoOrganizeFolders = json.optBoolean("autoOrganizeFolders", false),
            ultraMinimalMode = json.optBoolean("ultraMinimalMode", false),
            textModeFontSizeSp = json.optInt("textModeFontSizeSp", 17).coerceIn(10, 100),
            drawerTextSizeSp = json.optInt("drawerTextSizeSp", 12).coerceIn(8, 100),
            drawerSliderAnimSizeSp = json.optInt("drawerSliderAnimSizeSp", 18).coerceIn(10, 100),
            drawerTransparencyPercent = json.optInt("drawerTransparencyPercent", 20).coerceIn(0, 100),
            folderTransparencyPercent = json.optInt("folderTransparencyPercent", 60).coerceIn(0, 100),
            hudSizePercent = json.optInt("hudSizePercent", 100).coerceIn(70, 130),
            hudColorMode = if (json.optString("hudColorMode") == "accent") "accent" else "random",
            appCategoryOverrides = catOverrides,
            accentColor = com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(json.optString("accentColor", "teal")),
            themeColor = com.harissabtulibur.harpalauncher.util.AccentColorHelper.sanitize(json.optString("themeColor", "blue")),
            homeClockOffsetX = json.optInt("homeClockOffsetX", 124),
            homeClockOffsetY = json.optInt("homeClockOffsetY", 163),
            myAppsGridColumns = json.optInt("myAppsGridColumns", 4).coerceIn(3, 5),
            myAppsPopupPosition = validPopupPos,
            myAppsBottomOffsetDp = json.optInt("myAppsBottomOffsetDp", 24).coerceIn(0, 260),
            notificationBadgesEnabled = json.optBoolean("notificationBadgesEnabled", true),
            drawerStyle = json.optString("drawerStyle", "vertical"),
            drawerGrid = json.optInt("drawerGrid", 5).coerceIn(4, 6),
            drawerSearchBar = json.optBoolean("drawerSearchBar", true),
            drawerSearchBarPosition = if (json.optString("drawerSearchBarPosition", "bottom") == "top") "top" else "bottom",
            drawerTabBar = json.optBoolean("drawerTabBar", true),
            loadingIndicatorMode = if (json.optString("loadingIndicatorMode") == "popup") "popup" else "bar",
            performanceMode = if (json.optString("performanceMode") == "light") "light" else "normal",
            disabledBuiltInKeywords = json.optStringArray("disabledBuiltInKeywords").toSet(),
            enabledKeywordPackages = json.optStringArray("enabledKeywordPackages").toSet(),
            hiddenApps = json.optStringArray("hiddenApps").toSet(),
            dockEnabled = json.optBoolean("dockEnabled", true),
            dockDraggable = json.optBoolean("dockDraggable", true),
            dockPages = json.optInt("dockPages", 1).coerceIn(1, 3),
            dockIcons = json.optInt("dockIcons", 7).coerceIn(1, 7),
            dockBackground = json.optString("dockBackground", "rounded"),
            iconTheme = json.optString("iconTheme", "rounded"),
            darkMode = json.optString("darkMode", "auto"),
            drawerBackground = json.optString("drawerBackground", "blur"),
            searchBarStyle = if (rawSearchStyle == "pixel") "pixel" else "pill",
            gestureSwipeUp = json.optString("gestureSwipeUp", "app_drawer"),
            gestureSwipeDown = json.optString("gestureSwipeDown", "notifications"),
            gestureDoubleTap = json.optString("gestureDoubleTap", "lock_screen"),
            gesturePinch = json.optString("gesturePinch", "overview"),
            fileSearchEnabled = json.optBoolean("fileSearchEnabled", true),
            indexedFolders = json.optStringArray("indexedFolders").toSet().ifEmpty { setOf("Semua") },
            safStorageTreeUris = json.optStringArray("safStorageTreeUris").toSet(),
            homeApps = json.optStringArray("homeApps"),
            homePlacements = placementsMap,
            homePageCount = json.optInt("homePageCount", 1).coerceIn(1, 8),
            placedWidgets = (json.optJSONArray("placedWidgets") ?: JSONArray()).let { arr ->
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
            },
            pinnedActivities = pinned,
            dockApps = json.optStringArray("dockApps").take(7),
            folders = folders,
            hudQuickApps = json.optStringArray("hudQuickApps"),
            customSearchKeywords = customKeywords
        )

        return LauncherBackupBundle(
            settings = parsedSettings,
            quickNotes = notes,
            hasQuickNotesField = hasNotes
        )
    }

    private fun JSONObject.optStringArray(key: String): List<String> {
        val arr = optJSONArray(key) ?: return emptyList()
        val list = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val value = arr.optString(i)
            if (value.isNotBlank()) list.add(value)
        }
        return list
    }
}
