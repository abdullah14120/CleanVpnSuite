# حماية نواة Xray (gomobile / libv2ray)
-keep class libv2ray.** { *; }
-keep class go.** { *; }
-dontwarn libv2ray.**
-dontwarn go.**

# حماية جسر hev-socks5-tunnel (JNI)
-keep class hev.htproxy.** { *; }
-dontwarn hev.htproxy.**

# حماية نماذج Firebase Realtime Database
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.abdullah.vpnclient.data.** { *; }
