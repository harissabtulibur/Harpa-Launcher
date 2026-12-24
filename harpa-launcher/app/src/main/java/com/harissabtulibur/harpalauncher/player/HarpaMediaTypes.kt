package com.harissabtulibur.harpalauncher.player

import android.content.Context
import com.harissabtulibur.harpalauncher.data.FileCategory
import com.harissabtulibur.harpalauncher.data.IndexedFileItem
import java.io.File
import java.util.Locale

object HarpaMediaTypes {

    val AUDIO_EXTENSIONS: Set<String> = setOf(
        "mp3", "m4a", "wav", "flac", "ogg", "oga", "aac", "opus",
        "wma", "amr", "3ga", "mid", "midi", "awb", "aiff", "aif",
        "ac3", "mka", "alac", "wv", "ape", "mp2", "caf"
    )

    val VIDEO_EXTENSIONS: Set<String> = setOf(
        "mp4", "mkv", "avi", "3gp", "3g2", "mov", "m4v", "webm",
        "ts", "mts", "m2ts", "flv", "wmv", "asf", "vob", "mpg",
        "mpeg", "ogv", "rmvb", "f4v", "divx"
    )

    fun extractExt(item: IndexedFileItem): String {
        val ext = item.extension.trim().lowercase(Locale.ROOT).removePrefix(".")
        if (ext.isNotEmpty()) return ext
        return item.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    }

    fun isAudio(item: IndexedFileItem): Boolean {
        val ext = extractExt(item)
        if (ext in AUDIO_EXTENSIONS) return true
        if (item.category == FileCategory.AUDIO) return true
        val mime = item.mimeType.lowercase(Locale.ROOT)
        return mime.startsWith("audio/")
    }

    fun isVideo(item: IndexedFileItem): Boolean {
        val ext = extractExt(item)
        if (ext in VIDEO_EXTENSIONS) return true
        if (item.category == FileCategory.VIDEO) return true
        val mime = item.mimeType.lowercase(Locale.ROOT)
        return mime.startsWith("video/")
    }

    /**
     * Mengembalikan path folder saja TANPA nama file.
     */
    fun folderPathOnly(item: IndexedFileItem): String {
        val rawPath = item.path.trim()
        if (rawPath.isNotEmpty()) {
            val file = File(rawPath)
            val parent = file.parentFile?.absolutePath ?: rawPath.substringBeforeLast('/', "")
            if (parent.isNotBlank()) return parent
        }
        val folder = item.folderName.trim()
        if (folder.isNotBlank()) return folder
        return "Penyimpanan Internal"
    }

    fun formatDuration(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun speedLabel(speed: Float): String = when {
        speed >= 1.9f -> "2x"
        speed >= 1.4f -> "1.5x"
        else -> "1x"
    }

    fun nextSpeed(speed: Float): Float = when {
        speed < 1.25f -> 1.5f
        speed < 1.75f -> 2.0f
        else -> 1.0f
    }
}

object LastOpenedFileStore {
    private const val PREFS = "harpa_last_opened_file"

    fun save(context: Context, item: IndexedFileItem) {
        if (item.path.isBlank() && item.contentUri.isBlank()) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong("id", item.id)
            .putString("name", item.name)
            .putString("path", item.path)
            .putString("mime", item.mimeType)
            .putString("ext", item.extension)
            .putString("category", item.category.name)
            .putLong("size", item.sizeBytes)
            .putLong("date", item.dateModified)
            .putString("folder", item.folderName)
            .putString("uri", item.contentUri)
            .apply()
    }

    fun load(context: Context): IndexedFileItem? {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val path = sp.getString("path", "").orEmpty()
        val uri = sp.getString("uri", "").orEmpty()
        if (path.isBlank() && uri.isBlank()) return null
        val catName = sp.getString("category", FileCategory.OTHER.name).orEmpty()
        val category = runCatching { FileCategory.valueOf(catName) }.getOrDefault(FileCategory.OTHER)
        return IndexedFileItem(
            id = sp.getLong("id", 0L),
            name = sp.getString("name", "File").orEmpty().ifBlank { "File" },
            path = path,
            mimeType = sp.getString("mime", "").orEmpty(),
            extension = sp.getString("ext", "").orEmpty(),
            category = category,
            sizeBytes = sp.getLong("size", 0L),
            dateModified = sp.getLong("date", 0L),
            folderName = sp.getString("folder", "").orEmpty(),
            contentUri = uri
        )
    }
}
