# Keep Room entities and JSON models if obfuscated
-keep class com.tasbeeh.app.data.local.** { *; }

# Keep preference enums serialized by name in DataStore and JSON backups
-keep enum com.tasbeeh.app.data.preferences.** { *; }
-keepclassmembers enum com.tasbeeh.app.data.preferences.** { *; }
