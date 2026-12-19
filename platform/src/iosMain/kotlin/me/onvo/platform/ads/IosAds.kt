package me.onvo.platform.ads

/** AdMob iOS uses Google Mobile Ads SDK via CocoaPods. Phase 10 wires real impl. */
class IosAdProvider : AdProvider {
    override suspend fun showInterstitial(adUnitId: String): AdResult = AdResult.NotAvailable

    override suspend fun showRewarded(adUnitId: String): AdResult = AdResult.NotAvailable

    override suspend fun showRewardedInterstitial(adUnitId: String): AdResult = AdResult.NotAvailable

    override suspend fun showAppOpen(adUnitId: String): AdResult = AdResult.NotAvailable

    override fun loadBanner(adUnitId: String): BannerHandle = object : BannerHandle {
        override fun dispose() = Unit
    }
}

actual class AdProviderFactory {
    actual fun create(): AdProvider = IosAdProvider()
}
