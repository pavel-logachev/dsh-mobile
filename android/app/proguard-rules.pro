# Use AGP's optimized defaults and each library's bundled consumer rules.
# No broad keep rules or TLS verification bypasses. Add narrow rules only when
# a release-build failure demonstrates a reflection requirement.

# Keep JNI entrypoints for the bundled tinyasr on-device speech engine.
-keep class dev.dshmobile.app.voice.TinyAsrNative {
    native <methods>;
}
