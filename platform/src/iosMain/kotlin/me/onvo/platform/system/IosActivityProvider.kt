@file:OptIn(ExperimentalForeignApi::class)

package me.onvo.platform.system

import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow

actual class ActivityProvider {
    actual fun current(): Any? {
        val keyWindow =
            UIApplication.sharedApplication
                .connectedScenes
                .mapNotNull { it as? platform.UIKit.UIWindowScene }
                .flatMap { it.windows }
                .filterIsInstance<UIWindow>()
                .firstOrNull { it.isKeyWindow() }
                ?: UIApplication.sharedApplication.keyWindow
        return keyWindow?.rootViewController as? UIViewController
    }
}
