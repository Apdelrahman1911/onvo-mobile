package me.onvo.platform

import kotlin.experimental.ExperimentalNativeApi
import platform.UIKit.UIDevice

@OptIn(ExperimentalNativeApi::class)
actual fun providePlatformInfo(): PlatformInfo = PlatformInfo(
    name = "iOS",
    version = UIDevice.currentDevice.systemVersion,
    deviceModel = UIDevice.currentDevice.model,
    isDebug = Platform.isDebugBinary,
)
