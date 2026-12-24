package com.harissabtulibur.harpalauncher.system

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.data.NovaActionItem
import java.util.Locale

class NovaActionManager(
    private val context: Context,
    private val onOpenDrawer: () -> Unit,
    private val onOpenSearch: () -> Unit = {}
) {
    private var flashlightEnabled = false

    val actions: List<NovaActionItem> = listOf(
        NovaActionItem("app_drawer", "App Drawer", "Buka laci seluruh aplikasi", R.drawable.ic_apps, listOf("drawer", "apps", "laci", "app drawer")),
        NovaActionItem("lock_screen", "Lock Screen", "Kunci layar segera", R.drawable.ic_lock, listOf("lock", "kunci", "screen off", "sleep")),
        NovaActionItem("expand_notifications", "Expand Notifications", "Tarik panel notifikasi", R.drawable.ic_notifications, listOf("notif", "notification", "panel", "notifikasi")),
        NovaActionItem("expand_quick_settings", "Expand Quick Settings", "Buka setelan cepat sistem", R.drawable.ic_tune, listOf("quick", "qs", "toggle", "setelan cepat")),
        NovaActionItem("recent_apps", "Recent Apps", "Tampilkan aplikasi terbaru", R.drawable.ic_recents, listOf("recent", "overview", "multitask", "terbaru")),
        NovaActionItem("screenshot", "Screenshot", "Ambil tangkapan layar", R.drawable.ic_screenshot, listOf("screenshot", "ss", "tangkap", "capture")),
        NovaActionItem("toggle_wifi", "Toggle WiFi", "Aktifkan / matikan Wi-Fi", R.drawable.ic_wifi, listOf("wifi", "wi-fi", "internet")),
        NovaActionItem("toggle_bluetooth", "Toggle Bluetooth", "Aktifkan / matikan Bluetooth", R.drawable.ic_bluetooth, listOf("bluetooth", "bt")),
        NovaActionItem("toggle_location", "Toggle Location", "Aktifkan / matikan Lokasi (GPS)", R.drawable.ic_tune, listOf("location", "lokasi", "gps")),
        NovaActionItem("toggle_flashlight", "Toggle Flashlight", "Nyalakan / matikan senter", R.drawable.ic_flashlight, listOf("flash", "senter", "torch", "lampu")),
        NovaActionItem("open_camera", "Open Camera", "Buka aplikasi kamera", R.drawable.ic_camera, listOf("camera", "kamera", "foto", "photo")),
        NovaActionItem("nfc_settings", "NFC", "Buka pengaturan NFC", R.drawable.ic_tune, listOf("nfc", "tap", "bayar")),
        NovaActionItem("toggle_rotation", "Orientasi Layar", "Aktifkan / matikan rotasi otomatis", R.drawable.ic_tune, listOf("orientasi", "rotate", "rotasi", "orientation"))
    )

    fun search(query: String): List<NovaActionItem> {
        val clean = query.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return emptyList()
        return actions.filter { action ->
            action.title.lowercase(Locale.ROOT).contains(clean) ||
                action.subtitle.lowercase(Locale.ROOT).contains(clean) ||
                action.keywords.any { it.contains(clean) || clean.contains(it) }
        }
    }

    fun execute(actionId: String) {
        when (actionId) {
            "app_drawer" -> onOpenDrawer()
            "search" -> onOpenSearch()
            "lock_screen" -> lockScreen()
            "expand_notifications" -> expandStatusBar("expandNotificationsPanel")
            "expand_quick_settings" -> expandStatusBar("expandSettingsPanel")
            "recent_apps" -> showRecentApps()
            "screenshot" -> takeScreenshot()
            "toggle_wifi" -> toggleWifi()
            "toggle_bluetooth" -> toggleBluetooth()
            "toggle_location" -> toggleLocation()
            "toggle_flashlight" -> toggleFlashlight()
            "open_camera" -> openCamera()
            "nfc_settings" -> openNfcSettings()
            "toggle_rotation" -> toggleAutoRotation()
        }
    }

    private fun lockScreen() {
        val accessibility = LauncherAccessibilityService.instance
        if (accessibility != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            accessibility.performLockScreen()
            return
        }
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, LauncherDeviceAdminReceiver::class.java)
        if (dpm.isAdminActive(adminComponent)) {
            dpm.lockNow()
        } else {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Aktifkan izin Device Admin agar aksi Lock Screen dapat mengunci layar."
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    @SuppressLint("WrongConstant")
    private fun expandStatusBar(methodName: String) {
        val success = runCatching {
            val service = context.getSystemService("statusbar") ?: return@runCatching false
            val clazz = Class.forName("android.app.StatusBarManager")
            val method = clazz.getMethod(methodName)
            method.invoke(service)
            true
        }.getOrDefault(false)

        if (!success) {
            val service = LauncherAccessibilityService.instance
            if (service != null) {
                if (methodName == "expandSettingsPanel") service.performQuickSettings()
                else service.performNotifications()
            } else {
                toast("Aktifkan Layanan Aksesibilitas Harpa Launcher untuk membuka panel.")
            }
        }
    }

    private fun showRecentApps() {
        val service = LauncherAccessibilityService.instance
        if (service != null) {
            service.performRecents()
        } else {
            toast("Aktifkan Aksesibilitas Harpa Launcher untuk Recent Apps.")
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    private fun takeScreenshot() {
        val service = LauncherAccessibilityService.instance
        if (service != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            service.performScreenshot()
        } else {
            toast("Aktifkan Aksesibilitas Harpa Launcher untuk Screenshot.")
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun toggleWifi() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val panelIntent = Intent(Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(panelIntent)
            }.onFailure {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } else {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val next = !wifiManager.isWifiEnabled
            wifiManager.isWifiEnabled = next
            toast(if (next) "Wi-Fi diaktifkan" else "Wi-Fi dimatikan")
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun toggleBluetooth() {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = manager?.adapter
        if (adapter == null) {
            toast("Perangkat tidak mendukung Bluetooth.")
            return
        }
        val openedSettings = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        if (openedSettings) {
            context.startActivity(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val toggled = runCatching {
            if (adapter.isEnabled) adapter.disable() else adapter.enable()
        }.getOrDefault(false)
        if (toggled) {
            toast(if (adapter.isEnabled) "Mematikan Bluetooth..." else "Mengaktifkan Bluetooth...")
        } else {
            context.startActivity(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun toggleLocation() {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val gpsEnabled = runCatching {
            lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true ||
                lm?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true
        }.getOrDefault(false)
        toast(if (gpsEnabled) "Lokasi aktif — ketuk sakelar untuk mengubah" else "Lokasi nonaktif — aktifkan di pengaturan")
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            toast("Tidak dapat membuka pengaturan Lokasi.")
        }
    }

    private fun toggleFlashlight() {
        runCatching {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull() ?: return@runCatching
            flashlightEnabled = !flashlightEnabled
            cameraManager.setTorchMode(cameraId, flashlightEnabled)
            toast(if (flashlightEnabled) "Senter menyala" else "Senter dimatikan")
        }.onFailure {
            toast("Tidak dapat mengontrol senter di perangkat ini.")
        }
    }

    private fun openCamera() {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            toast("Aplikasi kamera tidak ditemukan.")
        }
    }

    private fun openNfcSettings() {
        val adapter = runCatching { NfcAdapter.getDefaultAdapter(context) }.getOrNull()
        if (adapter == null) {
            toast("Perangkat ini tidak mendukung NFC.")
            return
        }
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_NFC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            toast("Tidak dapat membuka pengaturan NFC.")
        }
    }

    private fun toggleAutoRotation() {
        if (Settings.System.canWrite(context)) {
            val ok = runCatching {
                val current = Settings.System.getInt(
                    context.contentResolver,
                    Settings.System.ACCELEROMETER_ROTATION,
                    0
                )
                val next = if (current == 1) 0 else 1
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.ACCELEROMETER_ROTATION,
                    next
                )
                toast(if (next == 1) "Rotasi otomatis diaktifkan" else "Orientasi dikunci (Potret)")
                true
            }.getOrDefault(false)
            if (ok) return
        }

        // Request WRITE_SETTINGS so HUD System can toggle auto-rotation directly with 1 tap
        val openedPermission = runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            toast("Izinkan 'Ubah setelan sistem' untuk toggle rotasi otomatis.")
            true
        }.getOrDefault(false)
        if (openedPermission) return

        // Direct Auto-Rotate Settings (Android 12+) fallback
        val openedRotateSettings = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val intent = Intent("android.settings.AUTO_ROTATE_SETTINGS")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                toast("Atur rotasi otomatis di Pengaturan.")
                true
            }.getOrDefault(false)
        } else {
            false
        }
        if (openedRotateSettings) return

        // Legacy Display Settings fallback
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            toast("Buka menu Rotasi otomatis di Pengaturan Tampilan.")
        }.onFailure {
            toast("Tidak dapat membuka pengaturan orientasi layar.")
        }
    }

    private fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
