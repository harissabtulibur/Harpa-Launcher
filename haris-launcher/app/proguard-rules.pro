# Preserve Room entities and DAO implementations
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Preserve DeviceAdminReceiver
-keep public class * extends android.app.admin.DeviceAdminReceiver

# Preserve ViewBinding classes
-keep class com.harissabtulibur.harislauncher.databinding.** { *; }

# Preserve models used in JSON export/import
-keep class com.harissabtulibur.harislauncher.data.** { *; }
