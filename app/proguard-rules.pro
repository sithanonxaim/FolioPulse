# Keep Room, Jsoup, OkHttp, and Compose runtime essentials
-keep class com.foliopulse.reader.data.db.** { *; }
-keep class com.foliopulse.reader.data.model.** { *; }
-dontwarn org.jsoup.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
