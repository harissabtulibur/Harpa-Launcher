package com.harissabtulibur.harislauncher.data.settings

import android.content.Context
import android.net.Uri
import com.harissabtulibur.harislauncher.AppConstants
import com.harissabtulibur.harislauncher.data.DesktopFolder
import com.harissabtulibur.harislauncher.data.LauncherSettings
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter

class SettingsExportImportManager(private val context: Context) {

    fun exportToJsonString(settings: LauncherSettings): String {
        val foldersArr = JSONArray()
        settings.folders.forEach { f ->
            foldersArr.put(JSONObject().apply {
                put("id", f.id)
                put("name", f.name)
                put("apps", JSONArray(f.packageNames))
            })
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
            put("drawerStyle", settings.drawerStyle)
            put("drawerGrid", settings.drawerGrid)
            put("drawerSearchBar", settings.drawerSearchBar)
            put("drawerTabBar", settings.drawerTabBar)
            put("hiddenApps", JSONArray(settings.hiddenApps.toList()))
            put("dockEnabled", settings.dockEnabled)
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
            put("homeApps", JSONArray(settings.homeApps))
            val placementsObj = JSONObject()
            settings.homePlacements.forEach { (k, v) -> placementsObj.put(k, v) }
            put("homePlacements", placementsObj)
            put("dockApps", JSONArray(settings.dockApps))
            put("folders", foldersArr)
            put("hudQuickApps", JSONArray(settings.hudQuickApps))
        }
        return json.toString(2)
    }

    fun writeSettingsToUri(uri: Uri, settings: LauncherSettings): Result<Unit> = runCatching {
        val content = exportToJsonString(settings)
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            OutputStreamWriter(stream, Charsets.UTF_8).use { writer ->
                writer.write(content)
                writer.flush()
            }
        } ?: error("Tidak dapat membuka lokasi penyimpanan untuk menulis file.")
    }

    fun readSettingsFromUri(uri: Uri): Result<LauncherSettings> = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } ?: error("Tidak dapat membaca file JSON.")
        parseJson(raw)
    }

    fun parseJson(raw: String): LauncherSettings {
        val json = JSONObject(raw)
        if (!json.has("version")) {
            error("Format JSON tidak valid: field 'version' tidak ditemukan.")
        }
        val version = json.optInt("version", -1)
        if (version < 1) {
            error("Versi schema backup tidak didukung: $version")
        }

        val desktopGrid = json.optString("desktopGrid", "5x5")
        val validGrids = setOf("4x4", "4x5", "5x5", "5x6", "6x5", "6x6")
        val sanitizedGrid = if (desktopGrid in validGrids) desktopGrid else "5x5"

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

        val placementsMap = mutableMapOf<String, Int>()
        val placementsObj = json.optJSONObject("homePlacements")
        placementsObj?.keys()?.forEach { key ->
            placementsMap[key] = placementsObj.optInt(key, 0)
        }

        return LauncherSettings(
            desktopGrid = sanitizedGrid,
            snapToGrid = json.optBoolean("snapToGrid", true),
            iconSize = json.optInt("iconSize", 100).coerceIn(80, 140),
            showLabels = json.optBoolean("showLabels", true),
            wallpaperScrolling = json.optBoolean("wallpaperScrolling", true),
            addNewAppsToHome = json.optBoolean("addNewAppsToHome", false),
            searchBarPosition = if (json.optString("searchBarPosition") == "bottom") "bottom" else "top",
            showCustomStatusBar = json.optBoolean("showCustomStatusBar", true),
            drawerStyle = json.optString("drawerStyle", "vertical"),
            drawerGrid = json.optInt("drawerGrid", 5).coerceIn(4, 6),
            drawerSearchBar = json.optBoolean("drawerSearchBar", true),
            drawerTabBar = json.optBoolean("drawerTabBar", true),
            hiddenApps = json.optStringArray("hiddenApps").toSet(),
            dockEnabled = json.optBoolean("dockEnabled", true),
            dockPages = json.optInt("dockPages", 1).coerceIn(1, 3),
            dockIcons = json.optInt("dockIcons", 5).coerceIn(1, 7),
            dockBackground = json.optString("dockBackground", "rounded"),
            iconTheme = json.optString("iconTheme", "rounded"),
            darkMode = json.optString("darkMode", "auto"),
            drawerBackground = json.optString("drawerBackground", "blur"),
            searchBarStyle = json.optString("searchBarStyle", "nova"),
            gestureSwipeUp = json.optString("gestureSwipeUp", "app_drawer"),
            gestureSwipeDown = json.optString("gestureSwipeDown", "notifications"),
            gestureDoubleTap = json.optString("gestureDoubleTap", "lock_screen"),
            gesturePinch = json.optString("gesturePinch", "overview"),
            fileSearchEnabled = json.optBoolean("fileSearchEnabled", true),
            indexedFolders = json.optStringArray("indexedFolders").toSet().ifEmpty { setOf("Semua") },
            homeApps = json.optStringArray("homeApps"),
            homePlacements = placementsMap,
            dockApps = json.optStringArray("dockApps"),
            folders = folders,
            hudQuickApps = json.optStringArray("hudQuickApps")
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
