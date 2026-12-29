# Baby AI Release ProGuard Rules

# Preserve Room entities and generated database implementations
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Preserve NotificationListenerService referenced from AndroidManifest.xml
-keep class com.example.core.BabyNotificationListenerService { *; }

# Keep Firebase AI Logic / App Check classes safe from aggressive stripping
-keepattributes Signature, InnerClasses, EnclosingMethod
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }

# Suppress optional Kotlin/Compose warnings during shrinking
-dontwarn org.slf4j.**
-dontwarn com.google.errorprone.annotations.**
