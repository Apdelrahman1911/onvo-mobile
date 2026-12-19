package me.onvo.platform.storage

/**
 * Platform-secure key-value storage:
 * - Android: EncryptedSharedPreferences (NOT persisted across reinstalls).
 * - iOS: Keychain (persists across reinstalls).
 * - Desktop: encrypted file in user-config dir.
 *
 * Per SPEC.md §12. Used for: bearer token, device fingerprint, refresh secrets.
 */
interface SecureStorage {
    fun putString(
        key: String,
        value: String,
    )

    fun getString(key: String): String?

    fun remove(key: String)

    fun clear()

    fun contains(key: String): Boolean
}

expect class SecureStorageFactory() {
    fun create(): SecureStorage
}
