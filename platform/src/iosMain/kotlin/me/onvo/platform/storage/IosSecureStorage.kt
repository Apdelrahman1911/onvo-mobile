package me.onvo.platform.storage

import com.russhwolf.settings.ExperimentalSettingsImplementation
import com.russhwolf.settings.KeychainSettings

/** Dedicated Keychain service so clearing secure storage can never touch unrelated items. */
private const val SecureKeychainService = "me.onvo.secure"

/**
 * Keychain-backed secure storage (kSecClassGenericPassword), via multiplatform-settings'
 * [KeychainSettings], scoped to a dedicated service.
 *
 * Replaces the previous plaintext NSUserDefaults scaffold: bearer/session tokens, the device
 * fingerprint and refresh secrets now live in the iOS Keychain (encrypted, not in an
 * unencrypted plist captured by iTunes/iCloud backups), satisfying the [SecureStorage] contract.
 * [clear] only removes items in this service, so it cannot wipe app preferences that
 * multiplatform-settings keeps in NSUserDefaults.
 */
@OptIn(ExperimentalSettingsImplementation::class)
class IosKeychainStorage : SecureStorage {
    private val settings = KeychainSettings(service = SecureKeychainService)

    override fun putString(
        key: String,
        value: String,
    ) = settings.putString(key, value)

    override fun getString(key: String): String? = settings.getStringOrNull(key)

    override fun remove(key: String) = settings.remove(key)

    override fun clear() = settings.clear()

    override fun contains(key: String): Boolean = settings.hasKey(key)
}

actual class SecureStorageFactory {
    actual fun create(): SecureStorage = IosKeychainStorage()
}
