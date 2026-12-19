package me.onvo.platform

/**
 * Platform identification + capability metadata. Per SPEC.md §12 — sparing
 * use of expect/actual.
 */
data class PlatformInfo(
    val name: String, // "Android" | "iOS" | "Desktop"
    val version: String, // OS version string
    val deviceModel: String, // Pixel 8, iPhone 15, Windows 11, etc.
    val isDebug: Boolean,
)

expect fun providePlatformInfo(): PlatformInfo
