# Rutas type-safe de Navigation Compose (kotlinx.serialization)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class com.constancia.app.** {
    *** Companion;
    static ** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.constancia.app.**$$serializer { *; }

# Glance crea la acción del widget por su nombre de clase.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
