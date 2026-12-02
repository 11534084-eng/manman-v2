# Keep JavaScriptInterface methods for WebView bridge
-keepclassmembers class com.manman.app.MainActivity$AndroidBridge {
    @android.webkit.JavascriptInterface <methods>;
}
