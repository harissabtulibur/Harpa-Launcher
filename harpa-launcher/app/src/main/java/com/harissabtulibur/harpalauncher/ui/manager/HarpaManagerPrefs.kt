package com.harissabtulibur.harpalauncher.ui.manager

import android.content.Context
import android.graphics.Color
import com.harissabtulibur.harpalauncher.util.AccentColorHelper
import com.harissabtulibur.harpalauncher.util.ThemeManager

data class HarpaManagerSettings(
    val showHiddenFiles: Boolean = false,
    val viewMode: String = "list",
    val sortBy: String = "name",
    val sortAsc: Boolean = true,
    val foldersFirst: Boolean = true,
    val showExtensions: Boolean = true,
    val showFileDetails: Boolean = true,
    val compactMode: Boolean = false,
    val showStoragePanel: Boolean = true,
    val accentOverride: String = "theme",
    val folderTintMode: String = "accent",
    val confirmBeforeDelete: Boolean = true,
    val openWithViewerFirst: Boolean = true,
    val bookmarks: Set<String> = emptySet()
)

object HarpaClipboard {
    enum class Mode { COPY, MOVE }

    @Volatile
    var mode: Mode? = null
        private set

    @Volatile
    var paths: List<String> = emptyList()
        private set

    fun set(nextMode: Mode, targetPaths: List<String>) {
        val cleaned = targetPaths.filter { it.isNotBlank() }.distinct()
        if (cleaned.isEmpty()) {
            clear()
            return
        }
        mode = nextMode
        paths = cleaned
    }

    fun clear() {
        mode = null
        paths = emptyList()
    }

    fun hasItems(): Boolean = mode != null && paths.isNotEmpty()
}

object HarpaManagerPrefs {
    private const val PREFS_NAME = "harpa_manager_prefs"

    private const val KEY_HIDDEN = "show_hidden_files"
    private const val KEY_VIEW_MODE = "view_mode"
    private const val KEY_SORT_BY = "sort_by"
    private const val KEY_SORT_ASC = "sort_asc"
    private const val KEY_FOLDERS_FIRST = "folders_first"
    private const val KEY_SHOW_EXT = "show_extensions"
    private const val KEY_SHOW_DETAILS = "show_file_details"
    private const val KEY_COMPACT = "compact_mode"
    private const val KEY_STORAGE_PANEL = "show_storage_panel"
    private const val KEY_ACCENT_OVERRIDE = "accent_override"
    private const val KEY_FOLDER_TINT = "folder_tint_mode"
    private const val KEY_CONFIRM_DELETE = "confirm_before_delete"
    private const val KEY_VIEWER_FIRST = "open_with_viewer_first"
    private const val KEY_BOOKMARKS = "bookmarks"

    fun load(context: Context): HarpaManagerSettings {
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return HarpaManagerSettings(
            showHiddenFiles = p.getBoolean(KEY_HIDDEN, false),
            viewMode = p.getString(KEY_VIEW_MODE, "list").orEmpty().ifBlank { "list" },
            sortBy = p.getString(KEY_SORT_BY, "name").orEmpty().ifBlank { "name" },
            sortAsc = p.getBoolean(KEY_SORT_ASC, true),
            foldersFirst = p.getBoolean(KEY_FOLDERS_FIRST, true),
            showExtensions = p.getBoolean(KEY_SHOW_EXT, true),
            showFileDetails = p.getBoolean(KEY_SHOW_DETAILS, true),
            compactMode = p.getBoolean(KEY_COMPACT, false),
            showStoragePanel = p.getBoolean(KEY_STORAGE_PANEL, true),
            accentOverride = p.getString(KEY_ACCENT_OVERRIDE, "theme").orEmpty().ifBlank { "theme" },
            folderTintMode = p.getString(KEY_FOLDER_TINT, "accent").orEmpty().ifBlank { "accent" },
            confirmBeforeDelete = p.getBoolean(KEY_CONFIRM_DELETE, true),
            openWithViewerFirst = p.getBoolean(KEY_VIEWER_FIRST, true),
            bookmarks = p.getStringSet(KEY_BOOKMARKS, emptySet()).orEmpty().toSet()
        )
    }

    fun save(context: Context, s: HarpaManagerSettings) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HIDDEN, s.showHiddenFiles)
            .putString(KEY_VIEW_MODE, s.viewMode)
            .putString(KEY_SORT_BY, s.sortBy)
            .putBoolean(KEY_SORT_ASC, s.sortAsc)
            .putBoolean(KEY_FOLDERS_FIRST, s.foldersFirst)
            .putBoolean(KEY_SHOW_EXT, s.showExtensions)
            .putBoolean(KEY_SHOW_DETAILS, s.showFileDetails)
            .putBoolean(KEY_COMPACT, s.compactMode)
            .putBoolean(KEY_STORAGE_PANEL, s.showStoragePanel)
            .putString(KEY_ACCENT_OVERRIDE, s.accentOverride)
            .putString(KEY_FOLDER_TINT, s.folderTintMode)
            .putBoolean(KEY_CONFIRM_DELETE, s.confirmBeforeDelete)
            .putBoolean(KEY_VIEWER_FIRST, s.openWithViewerFirst)
            .putStringSet(KEY_BOOKMARKS, s.bookmarks.toSet())
            .apply()
    }

    fun reset(context: Context): HarpaManagerSettings {
        val currentBookmarks = load(context).bookmarks
        val fresh = HarpaManagerSettings(bookmarks = currentBookmarks)
        save(context, fresh)
        return fresh
    }

    fun resolveEffectivePalette(context: Context, settings: HarpaManagerSettings): ThemeManager.ThemePalette {
        val colorId = if (settings.accentOverride == "theme") {
            ThemeManager.getThemeColor(context)
        } else {
            AccentColorHelper.sanitize(settings.accentOverride)
        }
        return ThemeManager.getPalette(colorId)
    }

    fun resolveFolderColor(palette: ThemeManager.ThemePalette, folderTintMode: String): Int {
        return when (folderTintMode) {
            "amber" -> Color.parseColor("#F59E0B")
            "cyan" -> Color.parseColor("#06B6D4")
            "emerald" -> Color.parseColor("#10B981")
            else -> palette.iconTint
        }
    }
}
