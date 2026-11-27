# Preserve generic type signatures, enclosing methods, and annotations for Gson TypeToken & @SerializedName in R8 Full Mode
-keepattributes Signature
-keepattributes EnclosingMethod
-keepattributes *Annotation*
-keepattributes InnerClasses

# Gson classes, TypeAdapters, and TypeToken subclasses
-keep class com.google.gson.** { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken { *; }
-dontwarn com.google.gson.**
-dontwarn sun.misc.**

# Keep all fields of classes annotated with @SerializedName
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# App models serialized/deserialized with Gson
-keep class com.kiyp.app.theme.KiypTheme { *; }
-keep class com.kiyp.app.theme.KiypTheme$* { *; }
-keep class com.kiyp.app.theme.IndividualKeyStyle { *; }
-keep class com.kiyp.app.theme.ColorTypeAdapter { *; }
-keep class com.kiyp.app.data.emoji.EmojiItem { *; }
-keep class com.kiyp.app.data.emoji.EmojiItem$* { *; }
-keep class com.kiyp.app.data.emoji.SkinVariation { *; }
-keep class com.kiyp.app.data.clipboard.ClipItem { *; }

# Google API Client & Google Drive SDK
-keep class com.google.api.client.** { *; }
-keep class com.google.api.services.drive.** { *; }
-keep class com.google.http.client.** { *; }
-dontwarn com.google.api.client.**
-dontwarn com.google.common.**
-dontwarn org.apache.**
-dontwarn org.joda.**
-dontwarn javax.annotation.**

# uCrop & OkHttp / Okio
-keep class com.yalantis.ucrop.** { *; }
-dontwarn com.yalantis.ucrop.**
-dontwarn okhttp3.**
-dontwarn okio.**

# ML Kit
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
