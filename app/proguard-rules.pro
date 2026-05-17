# =============================================================
# ЯСНО — ProGuard / R8 Rules
# =============================================================
# Source: architecture/ARCHITECTURE.md §5 (Security)
#
# PRINCIPLE: Modern Android libraries ship consumer proguard rules
# via AAR/JAR metadata. Only add rules here for:
#   1. App-specific classes accessed via reflection
#   2. Missing/insufficient library consumer rules
#   3. Log stripping (assumenosideeffects)
#   4. Suppress known-safe warnings
#
# DO NOT add blanket "-keep class com.library.**" rules —
# they defeat R8 tree-shaking and inflate APK by megabytes.
#
# Libraries that ship their own consumer rules (no manual rules needed):
#   - Dagger/Hilt 2.53.1 ✓
#   - Retrofit 2.11.0 ✓
#   - OkHttp 4.12.0 ✓
#   - Room 2.6.1 ✓
#   - Coroutines 1.9.0 ✓
#   - Compose BOM 2024.12.01 ✓
#   - Lifecycle 2.8.7 ✓
#   - SQLCipher 4.6.1 ✓
#   - DataStore 1.1.1 ✓
# =============================================================

# ── General: keep metadata required by multiple libraries ─────
# Signature: needed for generics (Retrofit, Moshi, Room)
# InnerClasses + EnclosingMethod: needed for Kotlin nested/inner classes
# *Annotation*: needed for Hilt, Room, Moshi annotation processing
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes InnerClasses
-keepattributes EnclosingMethod

# ── Timber: strip debug/verbose/info logs in release ──────────
# Only warn and error remain in release builds.
-assumenosideeffects class timber.log.Timber {
    public static void d(...);
    public static void v(...);
    public static void i(...);
}
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}

# ── Moshi (codegen via KSP) ──────────────────────────────────
# moshi-kotlin-codegen generates JsonAdapter classes that are registered
# at compile time — no reflection needed. Keep only:
#   1. @JsonClass annotated class names (for error messages in adapters)
#   2. @Json annotated fields (accessed by generated code)
#   3. Generated adapters within project scope
-keepnames @com.squareup.moshi.JsonClass class *
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}
# Keep generated adapters — scoped to project package only
-keep class ru.yasno.app.**JsonAdapter { *; }

# ── OkHttp: suppress platform-specific warnings ──────────────
# OkHttp 4.x ships consumer rules, but these platform classes may
# be absent depending on the JDK/Android version.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ── Retrofit: supplement consumer rules ───────────────────────
# Retrofit 2.11.0 ships its own -if/-keep rules for R8 full mode.
# We only add -dontwarn for optional Kotlin extensions.
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*

# ── Room: keep RoomDatabase subclasses ────────────────────────
# Room ships consumer rules for @Entity/@Dao/@Database, but the
# generated _Impl class for RoomDatabase is instantiated via
# Room.databaseBuilder() reflection. Keep the database class.
-keep class * extends androidx.room.RoomDatabase { *; }

# ── WorkManager + Hilt: keep custom Worker classes ────────────
# HiltWorkerFactory uses reflection to instantiate Workers.
# Without this rule, R8 can strip Worker constructors.
-keepclassmembers class * extends androidx.work.ListenableWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}

# ── Kotlin enums: preserve entry names for serialization ──────
# Moshi and Room may serialize enum names. R8 can obfuscate them.
-keepclassmembers,allowoptimization enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ── Security-crypto alpha: suppress expected warnings ─────────
-dontwarn androidx.security.crypto.**

# ── App-specific: keep domain models used in serialization ────
# These packages contain classes serialized by Moshi (API DTOs),
# Room (entities), and local domain models. Keep field names for correct JSON mapping.
-keep class ru.yasno.app.domain.** { *; }
-keep class ru.yasno.app.data.remote.** { *; }
-keepclassmembers class ru.yasno.app.data.local.** {
    <fields>;
}
