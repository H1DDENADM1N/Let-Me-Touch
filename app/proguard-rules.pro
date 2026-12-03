-keep class com.letmetouch.ModuleMain { *; }

# Entry points and AIDL/provider classes invoked by LSPosed or the Android framework.
-keep class io.github.libxposed.service.** { *; }
-dontwarn io.github.libxposed.**
