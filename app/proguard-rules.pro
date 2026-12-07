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
    public void setBackgroundTintList(android.content.res.ColorStateList);
}
-keep class * extends android.appwidget.AppWidgetProvider { *; }
-keep class androidx.window.layout.** { *; }

# Preserve ML Kit GenAI & Health Connect runtime reflection
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_genai_prompt.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }
-keep class com.google.firebase.components.** { *; }
-keep class com.google.android.datatransport.** { *; }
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

# Preserve Kairo plugin discovery, metadata models, scopes & Messenger IPC bridge
-keep class com.kairo.agent.data.PluginManager { *; }
-keep class com.kairo.agent.data.PluginManager$* { *; }
-keep class com.kairo.agent.data.KairoPlugin { *; }
-keep class com.kairo.agent.data.PluginToolSpec { *; }
-keep class com.kairo.agent.data.PluginScope { *; }
-keep class com.kairo.agent.data.PluginCategory { *; }
-keep class com.kairo.agent.agent.PluginToolBridge { *; }
-keep class com.kairo.agent.agent.PluginToolBridge$* { *; }
-keep class com.kairo.agent.update.PluginUpdateInfo { *; }
-keep class com.kairo.agent.update.AppEdition { *; }
