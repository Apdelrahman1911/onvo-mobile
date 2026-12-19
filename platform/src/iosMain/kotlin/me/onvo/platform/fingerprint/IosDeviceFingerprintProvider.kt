package me.onvo.platform.fingerprint

import platform.UIKit.UIDevice

actual class DeviceFingerprintProvider {
    actual fun rawTraits(): String {
        val d = UIDevice.currentDevice
        val vendorId = d.identifierForVendor?.UUIDString.orEmpty()
        return "ios|${d.systemName}|${d.systemVersion}|${d.model}|$vendorId"
    }
}
