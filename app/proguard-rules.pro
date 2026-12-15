# CampusPulse R8 / ProGuard Rules

# Preserve WebView JavascriptInterface methods
-keepclassmembers class com.nitclink.android.portal.webview.PortalJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve Kotlinx Serialization navigation keys
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.nitclink.android.AppScreen** {
    *;
}
