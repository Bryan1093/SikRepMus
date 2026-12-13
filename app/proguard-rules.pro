# Google Play Billing
-keep class com.android.billingclient.** { *; }
-dontwarn com.android.billingclient.**

# Room Entities & DAOs
-keep class com.example.sikrepmus.data.local.** { *; }

# Media3
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# OpenGL ES Renderer
-keep class com.example.sikrepmus.ui.visualizer.** { *; }
