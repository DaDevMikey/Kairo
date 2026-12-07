# Keep Kotlinx Serialization generated serializers & Companion objects
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.kairo.agent.**$$serializer { *; }
-keepclassmembers class com.kairo.agent.** {
    *** Companion;
}
-keepclasseswithmembers class com.kairo.agent.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preserve RemoteViews reflection targets (WidgetBackground)
-keepclassmembers class android.widget.FrameLayout {
    public void setBackgroundColor(int);
    public void setBackgroundResource(int);
}

# Preserve ML Kit GenAI & Health Connect runtime reflection
-keep class com.google.mlkit.genai.** { *; }
-keep class androidx.health.connect.** { *; }
-keep class com.kairo.agent.service.** { *; }
-keep class com.kairo.agent.remote.** { *; }

# Preserve SESL9 native view constructors instantiated from Compose / XML
-keepclassmembers class androidx.appcompat.widget.** {
    public <init>(android.content.Context, ...);
}
-keepclassmembers class com.kairo.agent.ui.components.OneUiLoadingSpinner {
    public <init>(android.content.Context, ...);
}
