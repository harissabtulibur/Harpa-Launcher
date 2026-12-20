package com.harissabtulibur.harpalauncher.system

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

class LauncherDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        Toast.makeText(context, "Izin Lock Screen diaktifkan untuk Harpa Launcher.", Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Toast.makeText(context, "Izin Lock Screen dinonaktifkan.", Toast.LENGTH_SHORT).show()
    }
}
