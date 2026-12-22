package com.harissabtulibur.harpalauncher.system

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

data class PermissionStatusItem(
    val id: String,
    val title: String,
    val description: String,
    val isGranted: Boolean,
    val intent: Intent
)

object PermissionHelper {

    fun isDefaultLauncher(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolveInfo = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfo?.activityInfo?.packageName == context.packageName
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun hasOverlayPermission(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun hasDeviceAdmin(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val component = ComponentName(context, LauncherDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(component)
    }

    fun hasNotificationAccess(context: Context): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
    }

    fun hasUsageAccess(context: Context): Boolean {
        return runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName
                )
            }
            mode == android.app.AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }

    fun buildStatuses(context: Context): List<PermissionStatusItem> {
        val packageUri = Uri.fromParts("package", context.packageName, null)
        val adminComponent = ComponentName(context, LauncherDeviceAdminReceiver::class.java)

        val allFilesIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        }

        return listOf(
            PermissionStatusItem(
                id = "default_home",
                title = "Set Default Launcher",
                description = "Jadikan Harpa Launcher sebagai layar utama perangkat.",
                isGranted = isDefaultLauncher(context),
                intent = Intent(Settings.ACTION_HOME_SETTINGS)
            ),
            PermissionStatusItem(
                id = "all_files",
                title = "All Files Access",
                description = "Diperlukan untuk Harpa Manager, copy/cut/paste, hidden files & File Search.",
                isGranted = hasAllFilesAccess(),
                intent = allFilesIntent
            ),
            PermissionStatusItem(
                id = "overlay",
                title = "Display Over Other Apps",
                description = "Mengizinkan menu cepat dan overlay gestur berjalan lancar.",
                isGranted = hasOverlayPermission(context),
                intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
            ),
            PermissionStatusItem(
                id = "device_admin",
                title = "Device Admin (Lock Screen)",
                description = "Diperlukan agar aksi Lock Screen & Double Tap dapat mengunci layar.",
                isGranted = hasDeviceAdmin(context),
                intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                    putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Izinkan Harpa Launcher mengunci layar saat aksi Lock Screen dipilih."
                    )
                }
            ),
            PermissionStatusItem(
                id = "notification_access",
                title = "Notification Access",
                description = "Mendukung pembacaan badge notifikasi hijau dan kontrol panel notifikasi.",
                isGranted = hasNotificationAccess(context),
                intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            ),
            PermissionStatusItem(
                id = "usage_access",
                title = "Akses Penggunaan (Info Penyimpanan)",
                description = "Menampilkan rincian ukuran APK, data, cache & file aplikasi di menu Info App Drawer.",
                isGranted = hasUsageAccess(context),
                intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            ),
            PermissionStatusItem(
                id = "sd_otg_storage",
                title = "Izin SD Card & USB OTG",
                description = "Mengizinkan pencarian file menyeluruh di penyimpanan internal, SD Card, dan flashdisk OTG.",
                isGranted = hasAllFilesAccess(),
                intent = allFilesIntent
            )
        )
    }
}
