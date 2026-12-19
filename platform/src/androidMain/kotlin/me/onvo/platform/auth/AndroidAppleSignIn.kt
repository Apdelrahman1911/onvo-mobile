package me.onvo.platform.auth

class AndroidAppleSignInLauncher : AppleSignInLauncher {
    override suspend fun launch(): AppleSignInResult = AppleSignInResult.NotSupportedOnPlatform
}

actual class AppleSignInLauncherFactory {
    actual fun create(): AppleSignInLauncher = AndroidAppleSignInLauncher()
}
