# R8 rules for the release build.
#
# Retrofit, OkHttp, Media3, Coil, Dagger/Hilt and Paging all ship their own
# consumer rules, so nothing is repeated for them here. What R8 cannot work
# out on its own is kotlinx.serialization: the compiler plugin generates a
# `$$serializer` class per @Serializable type and looks it up reflectively,
# so shrinking has to be told those exist.

# Readable stack traces from a minified release build. Without this a crash
# report from a TV box is a list of obfuscated frame names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- kotlinx.serialization ---
-keepattributes *Annotation*, InnerClasses

# The generated serializers for our own DTOs and domain types.
-keep,includedescriptorclasses class com.codeoxy.kicktv.**$$serializer { *; }
-keepclassmembers class com.codeoxy.kicktv.** {
    *** Companion;
}
-keepclasseswithmembers class com.codeoxy.kicktv.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Enum entries are matched by name when they appear in a payload.
-keepclassmembers enum com.codeoxy.kicktv.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Serialization looks these up on the library side too.
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
