package me.onvo.platform.system

/**
 * Holder for the currently-foregrounded host UI surface (Android Activity, iOS
 * UIViewController, Desktop frame). Platform services that require an Activity
 * (AdMob fullscreen ads, biometric prompt) consume this.
 *
 * On Desktop this is always null — callers should branch accordingly.
 */
expect class ActivityProvider() {
    /**
     * Opaque platform handle. Callers cast inside platform-specific code. Returns
     * null when no host is currently attached (e.g. activity destroyed, app backgrounded).
     */
    fun current(): Any?
}
