# 壁纸轮换 —— R8 规则
#
# 保留 Application / Activity / Receiver（系统通过反射和 Manifest 实例化）
-keep class com.litejokee.wallrotator.WallRotatorApp { *; }
-keep class com.litejokee.wallrotator.MainActivity { *; }
-keep class com.litejokee.wallrotator.work.** { *; }

# WorkManager 通过反射重建 Worker，构造函数不能删
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.CoroutineWorker
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# DataStore / Proto 相关
-keepclassmembers class * extends androidx.datastore.core.Serializer { *; }

# Kotlin 协程内部
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# Coil
-dontwarn coil.**

# 保留行号，崩溃栈可读
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
