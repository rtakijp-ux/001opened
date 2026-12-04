# WebView から呼ばれるウォッチ結果の受け口
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
