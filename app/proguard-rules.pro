# R8 / ProGuard rules for LinguaHook

-dontwarn de.robv.android.xposed.**
-dontwarn com.google.mlkit.**

-keep public class com.example.xposed.LegacyXposedEntry {
    public <init>();
    public void handleLoadPackage(de.robv.android.xposed.callbacks.XC_LoadPackage$LoadPackageParam);
}
-keep,includedescriptorclasses class com.example.xposed.ModuleStatus {
    *;
}
-keepclassmembers,includedescriptorclasses class com.example.xposed.ModuleStatus {
    *;
}
-keep class com.example.xposed.HookEngine {
    *;
}
-keep class com.example.xposed.HookBackend {
    *;
}
-keep class com.example.xposed.HookInvocation {
    *;
}
-keep public class com.example.ipc.TranslationBridgeProvider {
    public <init>();
}
-keep class com.example.data.local.** {
    *;
}

# Preserve ComponentRegistrar classes & no-arg constructors for ML Kit ComponentDiscovery
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
    *;
}
-keepclassmembers class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}
