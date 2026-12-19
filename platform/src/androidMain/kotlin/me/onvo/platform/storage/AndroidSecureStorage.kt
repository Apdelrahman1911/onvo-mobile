package me.onvo.platform.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import me.onvo.platform.AppContextHolder

private const val PREFS_NAME = "onvo.secure"

class AndroidSecureStorage : SecureStorage {
    // M42: in-memory fallback used only if EncryptedSharedPreferences cannot be created even after
    // wiping a corrupted keystore. Keeps token access from crashing the app; the catch is that the
    // session won't survive a process restart (the user re-authenticates) — far better than a crash
    // at first token read.
    private val memoryFallback = mutableMapOf<String, String>()

    /**
     * Lazily-created encrypted prefs. `EncryptedSharedPreferences.create` / `MasterKey.build` can
     * throw `GeneralSecurityException` / `IOException` / `KeyStoreException` when the Android
     * Keystore master key is corrupted (a known AndroidX security-crypto issue, e.g. after a
     * backup-restore or keystore reset). We catch that, wipe the corrupted prefs file, and retry
     * once; if it still fails we fall back to [memoryFallback] (this stays `null`). (M42)
     */
    private val prefs: SharedPreferences? by lazy {
        val context = AppContextHolder.require()
        try {
            createEncryptedPrefs(context)
        } catch (_: Throwable) {
            // Corrupted keystore/prefs — drop the file and retry with a fresh master key.
            runCatching { context.deleteSharedPreferences(PREFS_NAME) }
            runCatching { createEncryptedPrefs(context) }.getOrNull()
        }
    }

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        val masterKey =
            MasterKey
                .Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override fun putString(
        key: String,
        value: String,
    ) {
        val p = prefs
        if (p != null) p.edit().putString(key, value).apply() else memoryFallback[key] = value
    }

    override fun getString(key: String): String? = prefs?.getString(key, null) ?: memoryFallback[key]

    override fun remove(key: String) {
        prefs?.edit()?.remove(key)?.apply()
        memoryFallback.remove(key)
    }

    override fun clear() {
        prefs?.edit()?.clear()?.apply()
        memoryFallback.clear()
    }

    override fun contains(key: String): Boolean = prefs?.contains(key) ?: memoryFallback.containsKey(key)
}

actual class SecureStorageFactory {
    actual fun create(): SecureStorage = AndroidSecureStorage()
}
