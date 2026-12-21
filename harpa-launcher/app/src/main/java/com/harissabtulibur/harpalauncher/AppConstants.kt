package com.harissabtulibur.harpalauncher

object AppConstants {
    const val APP_NAME = "Harpa Launcher"
    const val VERSION_NAME = "1.0.3"
    const val VERSION_CODE = 4
    const val AUTHOR = "harissabtulibur"
    const val COPYRIGHT = "© 2026 harissabtulibur"
    const val GITHUB_URL = "https://github.com/harissabtulibur/Harpa-Launcher"
    const val GITHUB_RELEASES_URL = "https://github.com/harissabtulibur/Harpa-Launcher/releases"
    const val DESCRIPTION =
        "Launcher Android ringan, cepat, dan hemat RAM (Minimal RAM 3 GB · Rekomendasi 4 GB) dengan pencarian terpadu File Search (Internal, SD Card & USB OTG), Widget Home Screen, Notesly, System Setting Activity, serta backup/restore layout lengkap."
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
}
