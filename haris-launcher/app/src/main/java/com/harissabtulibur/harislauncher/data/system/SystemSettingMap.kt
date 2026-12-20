package com.harissabtulibur.harislauncher.data.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.harissabtulibur.harislauncher.data.SystemSettingItem
import java.util.Locale

object SystemSettingMap {

    val allSettings: List<SystemSettingItem> = listOf(
        SystemSettingItem("wifi", "Wi-Fi", "Koneksi nirkabel & jaringan tersimpan", listOf("wifi", "wi-fi", "internet", "jaringan", "network"), Settings.ACTION_WIFI_SETTINGS, "Network"),
        SystemSettingItem("bluetooth", "Bluetooth", "Perangkat terhubung & pairing", listOf("bluetooth", "bt", "headset", "speaker", "earbuds"), Settings.ACTION_BLUETOOTH_SETTINGS, "Network"),
        SystemSettingItem("airplane", "Airplane Mode", "Mode pesawat & radio nirkabel", listOf("airplane", "pesawat", "flight", "mode pesawat"), Settings.ACTION_AIRPLANE_MODE_SETTINGS, "Network"),
        SystemSettingItem("mobile_data", "Mobile Network", "SIM card, roaming & jaringan seluler", listOf("data", "seluler", "sim", "mobile", "4g", "5g", "carrier"), Settings.ACTION_DATA_ROAMING_SETTINGS, "Network"),
        SystemSettingItem("data_usage", "Data Usage", "Pemakaian kuota & batas data", listOf("kuota", "usage", "pemakaian", "traffic"), Settings.ACTION_DATA_USAGE_SETTINGS, "Network"),
        SystemSettingItem("vpn", "VPN", "Konfigurasi jaringan privat virtual", listOf("vpn", "proxy", "tunnel", "private network"), Settings.ACTION_VPN_SETTINGS, "Network"),
        SystemSettingItem("nfc", "NFC", "Near Field Communication & pembayaran", listOf("nfc", "tap", "e-money", "flazz", "payment"), Settings.ACTION_NFC_SETTINGS, "Network"),
        SystemSettingItem("wireless", "Network & Internet", "Semua pengaturan nirkabel", listOf("wireless", "koneksi", "connectivity", "hotspot"), Settings.ACTION_WIRELESS_SETTINGS, "Network"),
        SystemSettingItem("apn", "Access Point Names", "Pengaturan APN operator", listOf("apn", "operator", "mms", "gateway"), Settings.ACTION_APN_SETTINGS, "Network"),
        SystemSettingItem("cast", "Cast Screen", "Mirror layar ke TV atau Chromecast", listOf("cast", "mirror", "chromecast", "screen share", "tv"), Settings.ACTION_CAST_SETTINGS, "Network"),
        SystemSettingItem("battery", "Battery", "Status baterai, penggunaan & hemat daya", listOf("battery", "baterai", "power", "daya", "hemat"), Settings.ACTION_BATTERY_SETTINGS, "Device"),
        SystemSettingItem("battery_saver", "Battery Saver", "Pengaturan penghemat baterai otomatis", listOf("saver", "battery saver", "hemat daya", "low power"), Settings.ACTION_BATTERY_SAVER_SETTINGS, "Device"),
        SystemSettingItem("display", "Display", "Kecerahan, ukuran font & timeout layar", listOf("display", "layar", "brightness", "kecerahan", "screen", "dark mode"), Settings.ACTION_DISPLAY_SETTINGS, "Device"),
        SystemSettingItem("night_display", "Night Light", "Filter cahaya biru & mode malam", listOf("night", "malam", "blue light", "eye comfort"), Settings.ACTION_NIGHT_DISPLAY_SETTINGS, "Device"),
        SystemSettingItem("sound", "Sound & Vibration", "Volume media, dering, alarm & getar", listOf("sound", "suara", "volume", "audio", "dering", "ringtone", "getar"), Settings.ACTION_SOUND_SETTINGS, "Device"),
        SystemSettingItem("zen_mode", "Do Not Disturb", "Mode jangan ganggu & prioritas", listOf("dnd", "jangan ganggu", "silent", "zen", "mute"), Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS, "Device"),
        SystemSettingItem("wallpaper", "Wallpaper", "Ubah gambar latar beranda & kunci", listOf("wallpaper", "background", "latar", "tema", "theme"), Settings.ACTION_WALLPAPER_SETTINGS, "Device"),
        SystemSettingItem("storage", "Storage", "Penyimpanan internal & pembersihan cache", listOf("storage", "penyimpanan", "memori", "space", "internal", "ruang"), Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "Device"),
        SystemSettingItem("memory", "Memory", "Penggunaan RAM perangkat", listOf("memory", "ram", "kinerja"), Settings.ACTION_MEMORY_CARD_SETTINGS, "Device"),
        SystemSettingItem("home", "Default Home App", "Pilih aplikasi launcher utama", listOf("home", "launcher", "default launcher", "beranda"), Settings.ACTION_HOME_SETTINGS, "Apps"),
        SystemSettingItem("apps", "Apps & Notifications", "Kelola seluruh aplikasi terpasang", listOf("apps", "aplikasi", "manage apps", "uninstall", "cache"), Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, "Apps"),
        SystemSettingItem("all_apps", "All Applications", "Daftar lengkap termasuk aplikasi sistem", listOf("all apps", "semua aplikasi", "system apps"), Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS, "Apps"),
        SystemSettingItem("default_apps", "Default Apps", "Browser, telepon, SMS & launcher bawaan", listOf("default apps", "bawaan", "browser"), Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, "Apps"),
        SystemSettingItem("overlay", "Display Over Other Apps", "Izin overlay jendela mengambang", listOf("overlay", "draw over", "floating", "izin overlay"), Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "Apps"),
        SystemSettingItem("unknown_sources", "Install Unknown Apps", "Izin instalasi APK di luar Play Store", listOf("unknown", "apk", "install", "sumber tidak dikenal"), Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "Apps"),
        SystemSettingItem("write_settings", "Modify System Settings", "Izin ubah pengaturan sistem", listOf("write settings", "modify", "ubah sistem"), Settings.ACTION_MANAGE_WRITE_SETTINGS, "Apps"),
        SystemSettingItem("usage_access", "Usage Access", "Akses statistik pemakaian aplikasi", listOf("usage access", "screen time", "statistik"), Settings.ACTION_USAGE_ACCESS_SETTINGS, "Apps"),
        SystemSettingItem("notification", "Notifications", "Kontrol notifikasi & bubble pesan", listOf("notification", "notifikasi", "alert", "pemberitahuan", "pesan"), "android.settings.NOTIFICATION_SETTINGS", "Apps"),
        SystemSettingItem("notification_listener", "Notification Access", "Akses baca notifikasi untuk launcher", listOf("notification access", "listener", "badge", "unread"), Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, "Apps"),
        SystemSettingItem("security", "Security", "Kunci layar, sidik jari & enkripsi", listOf("security", "keamanan", "lock", "pin", "fingerprint", "kunci"), Settings.ACTION_SECURITY_SETTINGS, "Privacy"),
        SystemSettingItem("privacy", "Privacy", "Dashboard privasi & izin aplikasi", listOf("privacy", "privasi", "permission", "izin"), "android.settings.PRIVACY_SETTINGS", "Privacy"),
        SystemSettingItem("location", "Location", "GPS, akurasi & izin lokasi", listOf("location", "lokasi", "gps", "maps", "posisi"), Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Privacy"),
        SystemSettingItem("biometric", "Biometric & Fingerprint", "Daftar sidik jari & wajah", listOf("biometric", "fingerprint", "sidik jari", "face unlock"), "android.settings.BIOMETRIC_ENROLL", "Privacy"),
        SystemSettingItem("accounts", "Accounts & Sync", "Akun Google, email & sinkronisasi", listOf("account", "akun", "google", "sync", "sinkron"), Settings.ACTION_SYNC_SETTINGS, "System"),
        SystemSettingItem("add_account", "Add Account", "Tambahkan akun baru ke perangkat", listOf("add account", "tambah akun", "login"), Settings.ACTION_ADD_ACCOUNT, "System"),
        SystemSettingItem("language", "Language & Input", "Bahasa sistem & tata letak keyboard", listOf("language", "bahasa", "locale", "indo", "english"), Settings.ACTION_LOCALE_SETTINGS, "System"),
        SystemSettingItem("input_method", "Keyboard & Input", "Pilih keyboard default & kamus", listOf("keyboard", "input", "gboard", "ketik"), Settings.ACTION_INPUT_METHOD_SETTINGS, "System"),
        SystemSettingItem("date", "Date & Time", "Tanggal, jam otomatis & zona waktu", listOf("date", "time", "tanggal", "jam", "waktu", "timezone"), Settings.ACTION_DATE_SETTINGS, "System"),
        SystemSettingItem("accessibility", "Accessibility", "Layanan aksesibilitas & TalkBack", listOf("accessibility", "aksesibilitas", "talkback", "assist"), Settings.ACTION_ACCESSIBILITY_SETTINGS, "System"),
        SystemSettingItem("developer", "Developer Options", "USB debugging, animasi & GPU", listOf("developer", "pengembang", "adb", "usb debugging", "debug"), Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "System"),
        SystemSettingItem("device_info", "About Phone", "Versi Android, IMEI & build number", listOf("about", "tentang ponsel", "imei", "build", "versi android"), Settings.ACTION_DEVICE_INFO_SETTINGS, "System"),
        SystemSettingItem("print", "Printing", "Layanan cetak & printer nirkabel", listOf("print", "printer", "cetak", "pdf"), Settings.ACTION_PRINT_SETTINGS, "System"),
        SystemSettingItem("captioning", "Captions", "Subtitle otomatis & gaya teks", listOf("caption", "subtitle", "cc", "teks"), Settings.ACTION_CAPTIONING_SETTINGS, "System"),
        SystemSettingItem("voice_input", "Voice Input", "Pengenalan suara & asisten", listOf("voice", "suara", "mic", "speech"), Settings.ACTION_VOICE_INPUT_SETTINGS, "System"),
        SystemSettingItem("dream", "Screen Saver", "Screensaver saat mengisi daya", listOf("dream", "screensaver", "daydream"), Settings.ACTION_DREAM_SETTINGS, "Device"),
        SystemSettingItem("hard_keyboard", "Physical Keyboard", "Pengaturan keyboard eksternal", listOf("physical keyboard", "external", "bluetooth keyboard"), Settings.ACTION_HARD_KEYBOARD_SETTINGS, "System"),
        SystemSettingItem("search", "Search Settings", "Preferensi pencarian sistem", listOf("search setting", "pencarian"), Settings.ACTION_SEARCH_SETTINGS, "System"),
        SystemSettingItem("settings_home", "All System Settings", "Buka halaman utama Setelan Android", listOf("settings", "setelan", "pengaturan", "control panel"), Settings.ACTION_SETTINGS, "System")
    )

    fun search(query: String): List<SystemSettingItem> {
        val clean = query.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return emptyList()
        return allSettings.filter { item ->
            item.title.lowercase(Locale.ROOT).contains(clean) ||
                item.subtitle.lowercase(Locale.ROOT).contains(clean) ||
                item.keywords.any { it.contains(clean) || clean.contains(it) }
        }
    }

    fun buildIntent(context: Context, item: SystemSettingItem): Intent {
        val packageUri = Uri.fromParts("package", context.packageName, null)
        val requiresPackageUri = setOf(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Settings.ACTION_MANAGE_WRITE_SETTINGS
        )
        return if (item.intentAction in requiresPackageUri) {
            Intent(item.intentAction, packageUri)
        } else {
            Intent(item.intentAction)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openSetting(context: Context, item: SystemSettingItem): Boolean {
        val intent = buildIntent(context, item)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
        }
    }
}
