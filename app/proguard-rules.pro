-dontwarn de.robv.android.xposed.**
-dontwarn com.google.mlkit.**

-keep public class com.linguahook.app.xposed.LegacyXposedEntry {
    public <init>();
    public void handleLoadPackage(de.robv.android.xposed.callbacks.XC_LoadPackage$LoadPackageParam);
}
-keep,includedescriptorclasses class com.linguahook.app.xposed.ModuleStatus {
    *;
}
-keepclassmembers,includedescriptorclasses class com.linguahook.app.xposed.ModuleStatus {
    *;
}
-keep class com.linguahook.app.xposed.HookEngine {
    *;
}
-keep class com.linguahook.app.xposed.HookBackend {
    *;
}
-keep class com.linguahook.app.xposed.HookInvocation {
    *;
}
-keep public class com.linguahook.app.ipc.TranslationBridgeProvider {
    public <init>();
}
-keep class com.linguahook.app.data.local.** {
    *;
}

-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
    *;
}
-keepclassmembers class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}
