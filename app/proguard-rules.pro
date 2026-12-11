# Jsoup keeps no reflection-critical members, but its optional XML parser is not used.
-dontwarn org.jsoup.**
# OkHttp / Okio optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep the app's own classes intact (small app; avoids any reflection surprises in release).
-keep class lu.fgfc.jobs.** { *; }
-keepattributes SourceFile,LineNumberTable
