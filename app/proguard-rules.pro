# Stash release shrink rules (R8).

# Type-safe Navigation routes are @Serializable; keep their generated serializers.
-keepclassmembers class com.demongroker.stash.ui.** {
    *** Companion;
}
-keepclasseswithmembers class com.demongroker.stash.ui.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

# Kotlin coroutines / Compose ship their own consumer rules; nothing extra needed.
