package me.onvo.platform.ads

/**
 * Ads abstraction. Android + iOS use AdMob via platform SDKs; Desktop is no-op.
 * DECISIONS.md B.2 — keep test ad unit IDs centrally configured in `:composeApp`.
 */
interface AdProvider {
    suspend fun showInterstitial(adUnitId: String): AdResult

    suspend fun showRewarded(adUnitId: String): AdResult

    suspend fun showRewardedInterstitial(adUnitId: String): AdResult

    suspend fun showAppOpen(adUnitId: String): AdResult

    fun loadBanner(adUnitId: String): BannerHandle
}

sealed interface AdResult {
    data object Shown : AdResult

    data object Skipped : AdResult

    data object NotAvailable : AdResult

    data class Failed(
        val message: String,
    ) : AdResult
}

interface BannerHandle {
    fun dispose()
}

expect class AdProviderFactory() {
    fun create(): AdProvider
}
