# Project-specific ProGuard rules for School Bus app

# Keep SourceFile and LineNumberTable for debugging stack traces
-keepattributes SourceFile,LineNumberTable

# --- Firebase ---
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**

# Firebase Auth
-keep class com.google.firebase.auth.** { *; }

# Firebase Firestore
-keep class com.google.firebase.firestore.** { *; }
-dontwarn com.google.firebase.firestore.**

# Firebase Database (Realtime)
-keep class com.google.firebase.database.** { *; }

# Firebase Messaging (FCM)
-keep class com.google.firebase.messaging.** { *; }
-keep class com.google.firebase.iid.** { *; }

# Firebase Components / Common
-keep class com.google.firebase.components.** { *; }
-keep class com.google.firebase.encoders.** { *; }
-keep class com.google.firebase.inject.** { *; }

# --- Google Play Services (Location, Tasks, etc.) ---
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.android.gms.**

# --- MapLibre Native ---
-keep class org.maplibre.android.** { *; }
-dontwarn org.maplibre.**

# --- SLF4J / Logging (used by MapLibre) ---
-keep class org.slf4j.** { *; }
-dontwarn org.slf4j.**

# --- AndroidX / Jetpack ---
-keep class androidx.** { *; }
-dontwarn androidx.**

# --- Material / Google Material Components ---
-keep class com.google.android.material.** { *; }

# --- Kotlin Standard Library ---
-keep class kotlin.** { *; }

# --- Application classes (models, activities, services, etc.) ---
-keep class com.example.school_bus.** { *; }

# --- Keep Parcelable / Serializable implementations ---
-keepclassmembers class * implements android.os.Parcelable {
    static ** CREATOR;
}
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# --- Keep enums ---
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# --- Keep native methods ---
-keepclasseswithmembernames class * {
    native <methods>;
}

# --- Keep setters/getters for JSON serialization (Firebase, etc.) ---
-keepclassmembers class * {
    public void set*(***);
    public *** get*();
    public boolean is*();
}

# --- OkHttp / Okio (transitive deps) ---
-dontwarn okhttp3.**
-dontwarn okio.**

# --- Gson (if used transitively) ---
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**