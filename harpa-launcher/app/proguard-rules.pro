# Preserve Room entities and DAO implementations
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# Preserve Android system entry points registered in AndroidManifest.xml
-keep public class * extends android.app.admin.DeviceAdminReceiver
-keep public class * extends android.accessibilityservice.AccessibilityService
-keep public class * extends android.service.notification.NotificationListenerService
-keep public class * extends android.content.BroadcastReceiver

# Preserve ViewBinding classes
-keep class com.harissabtulibur.harpalauncher.databinding.** { *; }

# Preserve models, JSON export/import helpers, and system integration classes
-keep class com.harissabtulibur.harpalauncher.data.** { *; }
-keep class com.harissabtulibur.harpalauncher.util.** { *; }
-keep class com.harissabtulibur.harpalauncher.system.** { *; }

# Preserve DataStore & Kotlin Coroutines metadata
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
}
