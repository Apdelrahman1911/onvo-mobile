package me.onvo.platform.fingerprint

actual class DeviceFingerprintProvider {
    actual fun rawTraits(): String {
        // M46: do NOT include the OS username (PII) in the fingerprint seed. The generator already
        // appends a first-launch timestamp, so OS traits + that timestamp give a stable, unique
        // per-install id without carrying any user-identifying value.
        val osArch = System.getProperty("os.arch").orEmpty()
        val osName = System.getProperty("os.name").orEmpty()
        val osVersion = System.getProperty("os.version").orEmpty()
        return "desktop|$osName|$osVersion|$osArch"
    }
}
