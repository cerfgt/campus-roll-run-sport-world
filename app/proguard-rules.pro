# Navigation, fragments and generated ViewBinding references.
-keep class com.campus.rollrun.MainActivity { *; }
-keep class com.campus.rollrun.LoginActivity { *; }
-keep class com.campus.rollrun.RunnerApp { *; }
-keep class com.campus.rollrun.ui.** { *; }
-keep class com.campus.rollrun.databinding.** { *; }

# Retrofit creates proxies at runtime; preserve endpoint signatures and parameter names.
-keep,allowobfuscation,allowshrinking interface com.campus.rollrun.net.CampusApi
-keepclasseswithmembers,allowshrinking class * {
    @retrofit2.http.* <methods>;
}
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, AnnotationDefault

# Gson reflects protocol/entity field names; obfuscation must not rename them.
-keep class com.campus.rollrun.net.** { <fields>; }
-keep class com.campus.rollrun.run.** { <fields>; }
-keep class com.campus.rollrun.data.** { <fields>; }
-keep class com.campus.rollrun.jumprope.** { <fields>; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Room reflects entities and the generated database implementation in R8 builds.
-keep class com.campus.rollrun.run.RunRecord { *; }
-keep class com.campus.rollrun.data.WorkoutRecord { *; }
-keep class com.campus.rollrun.run.RunDatabase_Impl { public <init>(); }
-keep class com.campus.rollrun.data.WorkoutDatabase_Impl { public <init>(); }
-keepclassmembers class com.campus.rollrun.run.RunRecord, com.campus.rollrun.data.WorkoutRecord {
    public <init>();
}

# Original NetEase/GeeTest SDK classes must retain JNI and WebView bridge names.
-keep class com.netease.** { *; }
-keep class com.geetest.** { *; }
-keep class o00oOooo.** { *; }
-dontwarn com.netease.**
-dontwarn com.geetest.**
-dontwarn o00oOooo.**

-keep class com.amap.api.** { *; }
-keep class com.autonavi.** { *; }
-keep class com.loc.** { *; }
-dontwarn com.amap.api.**
-dontwarn com.autonavi.**
-dontwarn com.loc.**

# GT4 SDK bytecode references the ORIGINAL obfuscated Kotlin/AndroidX names
# (vo0, uo0, kotlin.jvm.internal.o00Ooo, ...). Those exact classes are shipped
# in the prebuilt dependency dex (classes2.dex) ported from the original app;
# app obfuscation is disabled so R8 cannot rename unrelated classes onto them.
-dontobfuscate
-dontwarn **

# V105: GeeTest SDK（原厂混淆 jar）在 API33+ 引用原厂改名的 androidx 辅助类，
# 本工程用明文实现补齐；必须保留类名/方法名，否则引用解析不到。
-keep class androidx.appcompat.app.OooOOO0 { *; }
-dontwarn androidx.appcompat.app.OooOOO0
