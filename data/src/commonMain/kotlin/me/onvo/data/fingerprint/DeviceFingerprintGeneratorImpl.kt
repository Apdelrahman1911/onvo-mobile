package me.onvo.data.fingerprint

import me.onvo.data.http.StorageKeys
import me.onvo.platform.fingerprint.DeviceFingerprintGenerator
import me.onvo.platform.fingerprint.DeviceFingerprintProvider
import me.onvo.platform.storage.SecureStorage

/**
 * Reads / writes the fingerprint into [SecureStorage]. First call generates a new
 * one by hashing platform traits + a fresh timestamp.
 */
class DeviceFingerprintGeneratorImpl(
    private val provider: DeviceFingerprintProvider,
    private val secureStorage: SecureStorage,
    private val hash: (String) -> String,
) : DeviceFingerprintGenerator {
    override suspend fun getOrCreate(): String {
        secureStorage.getString(StorageKeys.DEVICE_FINGERPRINT)?.let { return it }
        val seed =
            provider.rawTraits() + "|" +
                me.onvo.data.http
                    .currentEpochMillis()
        val fp = hash(seed)
        secureStorage.putString(StorageKeys.DEVICE_FINGERPRINT, fp)
        return fp
    }
}
