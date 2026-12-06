# Атрибуты для рефлексии и читаемых stacktrace
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepattributes SourceFile,LineNumberTable

# Kotlin metadata
-keep class kotlin.Metadata { *; }
-keepclassmembers class **$WhenMappings { <fields>; }

# Coroutines service-loader factories
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Firestore DTO: CustomClassMapper ходит рефлексией по полям и пустому конструктору
-keepclassmembers class com.bobryanskiy.hvostiki.**.data.remote.**Dto {
    <fields>;
    <init>();
}

# Hilt/Room/Firebase/serialization несут собственные consumer-rules — дубли не нужны
-dontwarn com.google.firebase.**
