# Strip debug/verbose logs from release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
