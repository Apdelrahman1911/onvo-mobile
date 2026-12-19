package me.onvo.platform.ads

import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import me.onvo.platform.AppContextHolder
import me.onvo.platform.system.AndroidActivityHolder

class AndroidAdProvider : AdProvider {
    // M47: the Mobile Ads SDK requires InterstitialAd.load() and .show() to be invoked on the main
    // thread — calling them from an arbitrary caller dispatcher misbehaves/crashes. Marshal the
    // whole load→show sequence onto Dispatchers.Main.
    override suspend fun showInterstitial(adUnitId: String): AdResult = withContext(Dispatchers.Main) {
        val context = AppContextHolder.require()
        // Step 1: load the interstitial.
        val ad =
            suspendCancellableCoroutine<InterstitialAd?> { cont ->
                InterstitialAd.load(
                    context,
                    adUnitId,
                    AdRequest.Builder().build(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(loaded: InterstitialAd) {
                            if (cont.isActive) cont.resume(loaded)
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
            } ?: return@withContext AdResult.Failed("Interstitial failed to load")

        val activity =
            AndroidActivityHolder.current()
                ?: return@withContext AdResult.Failed("No Activity host attached")

        // Step 2: show, suspending until the ad is dismissed.
        suspendCancellableCoroutine<AdResult> { cont ->
            ad.fullScreenContentCallback =
                object : FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        if (cont.isActive) cont.resume(AdResult.Shown)
                    }

                    override fun onAdFailedToShowFullScreenContent(error: com.google.android.gms.ads.AdError) {
                        if (cont.isActive) cont.resume(AdResult.Failed(error.message))
                    }
                }
            ad.show(activity)
        }
    }

    override suspend fun showRewarded(adUnitId: String): AdResult = AdResult.NotAvailable

    override suspend fun showRewardedInterstitial(adUnitId: String): AdResult = AdResult.NotAvailable

    override suspend fun showAppOpen(adUnitId: String): AdResult = AdResult.NotAvailable

    // M47: a real banner needs an `AdView` hosted in the view tree (a Compose `AndroidView`
    // surface), which the current `BannerHandle { dispose() }` abstraction has nowhere to mount.
    // This remains a documented no-op stub until a banner-rendering surface exists — wiring it is
    // feature work, not a correctness fix here.
    override fun loadBanner(adUnitId: String): BannerHandle = object : BannerHandle {
        override fun dispose() = Unit
    }
}

actual class AdProviderFactory {
    actual fun create(): AdProvider = AndroidAdProvider()
}
