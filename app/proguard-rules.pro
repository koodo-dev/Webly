# App-specific rules. Shared WebView/bridge rules come from :core (consumer-rules.pro).

# APK signing library used to sign generated site apps.
-keep class com.android.apksig.** { *; }
-dontwarn com.android.apksig.**
