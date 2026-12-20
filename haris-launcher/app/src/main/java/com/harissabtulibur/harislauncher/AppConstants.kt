package com.harissabtulibur.harislauncher

object AppConstants {
    const val APP_NAME = "Harpa Launcher"
    const val VERSION_NAME = "1.0.0"
    const val VERSION_CODE = 1
    const val AUTHOR = "harissabtulibur"
    const val COPYRIGHT = "© 2026 harissabtulibur"
    const val GITHUB_URL = "https://github.com/harissabtulibur/haris-launcher"
    const val GITHUB_RELEASES_URL = "https://github.com/harissabtulibur/haris-launcher/releases"
    const val DESCRIPTION =
        "Launcher Android ringan, cepat, dan hemat RAM dengan pencarian terpadu File Search, System Setting Activity, Installed App Activity, serta backup/restore layout lengkap."
    const val BACKUP_FILE_NAME = "harpa-launcher-backup.json"
    const val BACKUP_SCHEMA_VERSION = 2

    val SUPPORTED_FILE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "mp4", "mp3", "pdf", "docx", "xlsx", "pptx", "apk", "zip"
    )

    val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png")
    val VIDEO_EXTENSIONS = setOf("mp4")
    val AUDIO_EXTENSIONS = setOf("mp3")
    val DOC_EXTENSIONS = setOf("pdf", "docx", "xlsx", "pptx")
}
