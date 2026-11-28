# --- App DTOs used by Retrofit/Moshi ---
-keep class de.robnice.homeshoplist.data.dto.** { *; }
-keep class de.robnice.homeshoplist.data.update.** { *; }

# Keep Kotlin metadata for Moshi/Kotlin reflection related lookups
-keep class kotlin.Metadata { *; }

# Keep classes annotated with @JsonClass
-keep @com.squareup.moshi.JsonClass class * { *; }

# Keep generated Moshi adapters
-keep class **JsonAdapter { *; }

# Retrofit interfaces may be proxied and can be stripped too aggressively by R8 full mode
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>

# Keep signatures commonly needed by Retrofit/R8 full mode
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response

-dontwarn com.squareup.moshi.**
-dontwarn kotlin.Unit

# Room creates the generated *_Impl database classes via reflection (also WorkManager's
# internal WorkDatabase). Room's own consumer rule did not cover them in our release build,
# which crashed the app on start with NoSuchMethodException (WorkDatabase_Impl.<init>).
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# Same problem for WorkManager and Glance in the 1.17.0 release: R8 removed the constructors that
# WorkManager and Glance call via reflection. WorkManager could not create its OverwritingInputMerger
# ("has no zero argument constructor"), so Glance's SessionWorker never ran and all widgets stayed
# on the loading spinner. Keep every class these libraries instantiate by name.
-keep class * extends androidx.work.InputMerger { public <init>(); }
-keep class * extends androidx.work.ListenableWorker { public <init>(android.content.Context, androidx.work.WorkerParameters); }
-keep class androidx.work.WorkerParameters { *; }
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
