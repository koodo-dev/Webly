# JavaScript bridges: keep @JavascriptInterface methods (called reflectively from web pages).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
-keepattributes *Annotation*

# WebView clients are referenced by the framework.
-keepclassmembers class * extends android.webkit.WebViewClient { public *; }
-keepclassmembers class * extends android.webkit.WebChromeClient { public *; }

# Keep enum names: they are persisted in the sites JSON file and backups.
-keepclassmembers enum com.koodo.webly.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    **[] $VALUES;
    public *;
}
-keepnames enum com.koodo.webly.** { *; }
