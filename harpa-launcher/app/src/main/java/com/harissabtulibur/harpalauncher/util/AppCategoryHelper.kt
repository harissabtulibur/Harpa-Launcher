package com.harissabtulibur.harpalauncher.util

import java.util.Locale

object AppCategoryHelper {

    val DEFAULT_CATEGORIES = listOf(
        "Semua",
        "Sosial",
        "Media",
        "Produktivitas",
        "Belanja & Keuangan",
        "Game",
        "Utilitas",
        "Lainnya"
    )

    val ASSIGNABLE_CATEGORIES = DEFAULT_CATEGORIES.filter { it != "Semua" }

    fun resolveCategory(
        packageName: String,
        label: String,
        overrides: Map<String, String>
    ): String {
        val manual = overrides[packageName]?.trim()
        if (!manual.isNullOrBlank()) return manual

        val hay = "$packageName $label".lowercase(Locale.ROOT)
        return when {
            listOf("whatsapp", "telegram", "instagram", "facebook", "fb.", "tiktok", "twitter", "x.com", "threads", "snapchat", "discord", "line", "wechat", "signal", "messenger", "viber", "chat", "sms", "messaging", "phone", "dialer", "contacts", "call").any { hay.contains(it) } ->
                "Sosial"
            listOf("youtube", "spotify", "netflix", "music", "video", "gallery", "photo", "camera", "vlc", "mxplayer", "primevideo", "disney", "vidio", "joox", "soundcloud", "radio", "podcast", "recorder", "media").any { hay.contains(it) } ->
                "Media"
            listOf("gmail", "mail", "docs", "sheets", "slides", "drive", "keep", "note", "office", "word", "excel", "powerpoint", "pdf", "calendar", "meet", "zoom", "teams", "slack", "notion", "trello", "canva", "chatgpt", "openai", "gemini", "claude", "copilot", "translate", "office", "wps", "adobe").any { hay.contains(it) } ->
                "Produktivitas"
            listOf("shopee", "tokopedia", "lazada", "blibli", "bukalapak", "gojek", "grab", "dana", "ovo", "gopay", "linkaja", "bca", "bri", "mandiri", "bni", "jago", "seabank", "bank", "pay", "wallet", "traveloka", "tiket", "kredivo", "akulaku").any { hay.contains(it) } ->
                "Belanja & Keuangan"
            listOf("game", "pubg", "mlbb", "mobilelegends", "freefire", "genshin", "honkai", "roblox", "minecraft", "coc", "clash", "brawl", "steam", "epicgames", "chess", "candy", "arcade", "playgames").any { hay.contains(it) } ->
                "Game"
            listOf("chrome", "browser", "firefox", "edge", "brave", "opera", "settings", "clock", "alarm", "calc", "calculator", "file", "explorer", "manager", "maps", "waze", "weather", "compass", "scanner", "qr", "vpn", "cleaner", "security", "playstore", "vending", "download", "backup", "terminal", "ssh").any { hay.contains(it) } ->
                "Utilitas"
            else -> "Lainnya"
        }
    }
}
