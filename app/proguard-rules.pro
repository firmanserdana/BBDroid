# Angus Mail / Jakarta Mail find their IMAP/SMTP implementations by class name (META-INF/javamail.providers and
# ServiceLoader), which R8 can't see. Without these rules a release build fails every sync with
# "NoSuchProviderException: imap" (seen on the emulator 2026-11-06).
-keep class org.eclipse.angus.mail.** { *; }
-keep class org.eclipse.angus.activation.** { *; }
-keep class jakarta.mail.** { *; }
-keep class jakarta.activation.** { *; }
-dontwarn org.eclipse.angus.**
-dontwarn jakarta.mail.**
-dontwarn jakarta.activation.**
# Optional parts of the library that are not on Android.
-dontwarn java.awt.**
-dontwarn javax.security.sasl.**
-dontwarn javax.naming.**

# Tier 2 priv-app Quickstep gesture service (hidden framework APIs supplied at runtime by Android).
-keep class dev.example.bbdroid.quickstep.QuickstepService { *; }
-dontwarn android.view.InputChannel
-dontwarn android.view.InputMonitor
-dontwarn android.view.BatchedInputEventReceiver
-dontwarn android.hardware.input.InputManagerGlobal

# Optional no-root Shizuku + HiddenApiBypass support for live TaskSnapshot previews without root.
-keep class rikka.shizuku.** { *; }
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn org.lsposed.hiddenapibypass.**
