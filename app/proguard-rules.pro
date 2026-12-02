# Keep Media3 playback & session classes
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Keep Room database, DAOs, and entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-dontwarn androidx.room.paging.**

# Keep Coil image decoders and components
-keep class coil.** { *; }
-dontwarn coil.**

# Strip verbose and debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}
