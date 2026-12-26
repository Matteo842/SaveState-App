# Add project specific ProGuard rules here.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Compose
-keep class androidx.compose.** { *; }

# libsu (root access)
-keep class com.topjohnwu.superuser.** { *; }

# Started by name, in another process, by Shizuku, Shevery and similar apps
-keep class com.savestate.app.data.access.SaveFileService { *; }
-keep class com.savestate.app.data.access.ISaveFileService { *; }
-keep class com.savestate.app.data.access.ISaveFileService$* { *; }

# Shizuku: these classes travel between processes by name
-keep class moe.shizuku.api.BinderContainer { *; }
-keep class moe.shizuku.server.** { *; }
