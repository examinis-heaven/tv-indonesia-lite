# Keep app models & entry point
-keep class id.tvku.app.** { *; }

# Keep Media3 / ExoPlayer classes instantiated via reflection
-dontwarn androidx.media3.**
-keepclassmembers class androidx.media3.exoplayer.** {
    public <init>(...);
}
-keep class androidx.media3.exoplayer.hls.HlsMediaSource$Factory { *; }
-keep class androidx.media3.datasource.DefaultHttpDataSource$Factory { *; }
