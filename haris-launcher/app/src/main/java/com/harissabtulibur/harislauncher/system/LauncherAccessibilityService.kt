package com.harissabtulibur.harislauncher.system

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.accessibility.AccessibilityEvent

class LauncherAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Event listening intentionally minimal to keep battery usage near zero.
    }

    override fun onInterrupt() {
        // No continuous feedback active.
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    fun performLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }
    }

    fun performScreenshot() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        }
    }

    fun performNotifications() {
        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    }

    fun performQuickSettings() {
        performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
    }

    fun performRecents() {
        performGlobalAction(GLOBAL_ACTION_RECENTS)
    }

    fun performSplitScreen(): Boolean {
        return runCatching {
            val actionId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
                GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
            } else {
                // GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN constant (10) works on some OEM ROMs
                10
            }
            performGlobalAction(actionId)
        }.getOrDefault(false)
    }

    companion object {
        @Volatile
        var instance: LauncherAccessibilityService? = null
            private set
    }
}
