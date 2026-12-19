package me.onvo.platform.fingerprint

import android.os.Build
import android.provider.Settings
import me.onvo.platform.AppContextHolder

actual class DeviceFingerprintProvider {
    @Suppress("HardwareIds")
    actual fun rawTraits(): String {
        val context = AppContextHolder.require()
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        return buildString {
            append("android|")
            append(Build.MANUFACTURER).append('|')
            append(Build.MODEL).append('|')
            append(Build.DEVICE).append('|')
            append(Build.HARDWARE).append('|')
            append(Build.VERSION.SDK_INT).append('|')
            append(androidId)
        }
    }
}
