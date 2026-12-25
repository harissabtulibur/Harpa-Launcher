package com.harissabtulibur.harpalauncher

/**
 * Konstanta global Harpa Launcher.
 *
 * Aturan Versi (Versioning Rules):
 * - Format: MAJOR.MINOR.PATCH (dimulai dari 1.0.0)
 * - Setiap revisi menaikkan digit terakhir (PATCH): 1.0.0 -> 1.0.1 -> ... -> 1.0.5
 * - Digit terakhir maksimal adalah 5.
 * - Setelah 1.0.5, revisi berikutnya menjadi 1.1.0 (begitu juga 1.1.5 -> 1.2.0, dst).
 */
object AppConstants {
    const val APP_NAME = "Harpa Launcher"
    const val VERSION_NAME = "1.0.2"
    const val VERSION_CODE = 3
    const val MAX_PATCH_DIGIT = 5
    const val AUTHOR = "harissabtulibur"
    const val COPYRIGHT = "© 2026 harissabtulibur"
    const val GITHUB_URL = "https://github.com/harissabtulibur/Harpa-Launcher"
    const val GITHUB_RELEASES_URL = "https://github.com/harissabtulibur/Harpa-Launcher/releases"
    const val DESCRIPTION =
        "Launcher Android 100% offline, gratis, dan open source (tanpa iklan/tracking/upload file user) dengan Search Bar universal, hpcalc, Harpa Manager, Harpa Viewer, Notesly, AudioPlayer/VidPlay, Harpa Games, serta Backup/Restore JSON. Tersedia dalam 3 varian: Utama (min RAM 3 GB), Lite (min RAM 2 GB), dan Android Go (min RAM 2 GB)."
    const val BACKUP_FILE_NAME = "harpa-launcher-backup.json"
    const val BACKUP_SCHEMA_VERSION = 3

    val SUPPORTED_FILE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "heic", "bmp", "svg",
        "mp4", "mkv", "avi", "3gp", "mov", "m4v", "webm",
        "mp3", "m4a", "wav", "flac", "ogg", "aac", "opus", "wma",
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub", "json", "xml", "md", "log", "vcf", "html",
        "apk", "zip", "rar", "7z", "tar", "gz", "iso"
    )

    val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "bmp", "svg")
    val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "avi", "3gp", "mov", "m4v", "webm")
    val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "wav", "flac", "ogg", "aac", "opus", "wma")
    val DOC_EXTENSIONS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub", "json", "xml", "md", "log", "vcf", "html")

    /**
     * Menghitung versi berikutnya sesuai aturan batas digit revisi maksimal 5.
     * Contoh: 1.0.4 -> 1.0.5, 1.0.5 -> 1.1.0, 1.1.5 -> 1.2.0.
     */
    fun nextRevisionVersion(current: String): String {
        val parts = current.trim().split(".").mapNotNull { it.toIntOrNull() }
        if (parts.size != 3) return "1.0.1"
        var (major, minor, patch) = parts
        if (patch >= MAX_PATCH_DIGIT) {
            patch = 0
            minor += 1
        } else {
            patch += 1
        }
        return "$major.$minor.$patch"
    }
}
