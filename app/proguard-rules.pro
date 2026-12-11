# Forge Browser ProGuard/R8 rules.
# MVP release builds do not minify yet; keep the JS bridge entry point
# explicit for when they do.
-keepclassmembers class com.xanforge.forgebrowser.MainActivity$MediaBridge {
    public *;
}
