package me.onvo.platform.system

actual class ActivityProvider {
    /** Desktop has no hostable Activity surface for IAP/Ads. */
    actual fun current(): Any? = null
}
