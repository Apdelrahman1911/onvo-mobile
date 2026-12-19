package me.onvo.data.settings

import com.russhwolf.settings.Settings

/**
 * Non-secure KV store backed by [multiplatform-settings].
 * Used for: language, theme, lastSeenUserId, FCM token cache, etc.
 */
class KvStore(
    private val settings: Settings,
) {
    fun putString(
        key: String,
        value: String,
    ) = settings.putString(key, value)

    fun getString(
        key: String,
        default: String? = null,
    ): String? = settings.getStringOrNull(key) ?: default

    fun putInt(
        key: String,
        value: Int,
    ) = settings.putInt(key, value)

    fun getInt(
        key: String,
        default: Int = 0,
    ): Int = settings.getInt(key, default)

    fun putBoolean(
        key: String,
        value: Boolean,
    ) = settings.putBoolean(key, value)

    fun getBoolean(
        key: String,
        default: Boolean = false,
    ): Boolean = settings.getBoolean(key, default)

    fun remove(key: String) = settings.remove(key)
}

object KvKeys {
    const val LANGUAGE = "lang"
    const val THEME = "theme"
    const val LAST_USER_ID = "lastUserId"
    const val FCM_TOKEN = "notiToken"
    const val LAUNCH_COUNT = "launchCount"
}
