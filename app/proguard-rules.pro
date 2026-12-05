# Keep Argon2Kt JNI bindings intact under R8
-keep class com.lambdapioneer.argon2kt.** { *; }
-dontwarn com.lambdapioneer.argon2kt.**
