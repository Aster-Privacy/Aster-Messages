-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-keepclassmembers class org.astermail.messages.account.ui.register.TurnstileBridge {
    @android.webkit.JavascriptInterface <methods>;
}
