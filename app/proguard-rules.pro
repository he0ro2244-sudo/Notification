# Notif Tiles: the widget calls framework methods by name (RemoteViews) and the system starts our services
# and activities from the manifest, so nothing special has to be kept. Keep line numbers for readable crashes.
-keepattributes SourceFile,LineNumberTable
-dontwarn com.google.android.gms.**

# Offline language model (MediaPipe): it is loaded through native code, so its classes must keep their names
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.mediapipe.proto.**
-dontwarn com.google.auto.value.**
-dontwarn javax.lang.model.**
