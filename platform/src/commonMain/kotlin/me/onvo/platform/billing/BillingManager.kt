package me.onvo.platform.billing

import kotlinx.coroutines.flow.StateFlow

/**
 * Product IDs configured in App Store Connect (`me.onvo.ONVO.*`) and Google Play Console
 * (`onvo_plus` subscription with base plans `monthly` and `annual`).
 */
object OnvoProductIds {
    const val MONTHLY = "me.onvo.ONVO.Monthly"
    const val ANNUAL = "me.onvo.ONVO.Annual"
    val ALL: List<String> = listOf(MONTHLY, ANNUAL)

    const val GOOGLE_SUBSCRIPTION_ID = "onvo_plus"
    const val GOOGLE_BASE_PLAN_MONTHLY = "monthly"
    const val GOOGLE_BASE_PLAN_ANNUAL = "annual"

    val APPLE_GIFTS: Map<Int, String> =
        mapOf(
            1 to "me.onvo.ONVO.Gift.Plus.1",
            3 to "me.onvo.ONVO.Gift.Plus.3",
            6 to "me.onvo.ONVO.Gift.Plus.6",
            12 to "me.onvo.ONVO.Gift.Plus.12",
        )

    val GOOGLE_GIFTS: Map<Int, String> =
        mapOf(
            1 to "onvo_plus_gift_1",
            3 to "onvo_plus_gift_3",
            6 to "onvo_plus_gift_6",
            12 to "onvo_plus_gift_12",
        )

    fun appleGiftMonths(productId: String): Int? = APPLE_GIFTS.entries.firstOrNull { it.value == productId }?.key

    fun googleGiftMonths(productId: String): Int? = GOOGLE_GIFTS.entries.firstOrNull { it.value == productId }?.key
}

data class GiftBillingProduct(
    val months: Int,
    val productId: String,
    val displayPrice: String,
    val priceMicros: Long = 0L,
) {
    /** Savings percent compared to the shortest gift length (rounded down, omitted below 5%). */
    fun savingPercent(overShortest: GiftBillingProduct?): Int? {
        val base = overShortest ?: return null
        if (base.months >= months || base.months <= 0 || base.priceMicros <= 0L || priceMicros <= 0L) return null
        val full = (base.priceMicros.toDouble() / base.months) * months
        val pct = ((full - priceMicros) / full) * 100.0
        return if (pct >= 5.0) pct.toInt() else null
    }
}

enum class BillingPeriod {
    Monthly,
    Annual,
}

enum class BillingEnvironment {
    Production,
    Sandbox,
    Xcode,
    GooglePlay,
    Unknown,
}

enum class BillingPlatform {
    AppStore,
    GooglePlay,
    None,
}

data class BillingProduct(
    val id: String,
    val displayName: String,
    val productDescription: String,
    val displayPrice: String,
    val period: BillingPeriod,
    val offerToken: String? = null,
)

sealed interface BillingPurchaseResult {
    data class Success(
        val productId: String,
        val jwsRepresentation: String,
    ) : BillingPurchaseResult

    data object Pending : BillingPurchaseResult

    data object Cancelled : BillingPurchaseResult

    data object NotSupported : BillingPurchaseResult

    data class Failed(
        val message: String,
    ) : BillingPurchaseResult
}

/**
 * Formats an ONVO user ID (or passes through a pre-built UUID such as a guest purchase token
 * `6F6E766F-6775-4573-...`) into the UUID expected by Apple (`appAccountToken`) and Google Play
 * (`obfuscatedAccountId`) in `apps/api/src/modules/subscriptions/apple.client.ts`.
 */
fun billingAccountTokenUuid(userId: String?): String? {
    val raw = userId?.trim().orEmpty()
    if (raw.isEmpty()) return null
    if (UUID_PATTERN.matches(raw)) return raw.uppercase()
    val numeric = raw.toULongOrNull() ?: return null
    val hex = numeric.toString(16).padStart(12, '0').takeLast(12)
    return "00000000-0000-0000-0000-$hex"
}

private val UUID_PATTERN = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

/**
 * App-scoped subscription billing abstraction.
 * - iOS: StoreKit 2 Swift host (`StoreKitBridge.swift`) listening to `Transaction.updates` from
 *   launch, sending verified JWS to `POST /v3/subscriptions/apple` BEFORE calling `transaction.finish()`.
 * - Android: Google Play Billing v7 (`BillingClient`) querying `onvo_plus` (`monthly` / `annual`),
 *   sending purchase tokens to `POST /v3/subscriptions/google` (server verifies and acknowledges).
 * - Desktop: status-only stub (`isAvailable = false`).
 */
interface BillingManager {
    val isAvailable: Boolean
    val platform: BillingPlatform
    val products: StateFlow<List<BillingProduct>>
    val giftProducts: StateFlow<List<GiftBillingProduct>>
    val entitled: StateFlow<Boolean>
    val loadFailed: StateFlow<Boolean>
    val entitlementEnvironment: StateFlow<BillingEnvironment?>

    val storeCode: String
        get() =
            when (platform) {
                BillingPlatform.AppStore -> "apple"
                BillingPlatform.GooglePlay -> "google"
                BillingPlatform.None -> "web"
            }

    /**
     * Installs the backend purchase verification callback:
     * - iOS: `POST /v3/subscriptions/apple` with `signed_transaction` (JWS)
     * - Android: `POST /v3/subscriptions/google` with `purchase_token`
     */
    fun setJwsVerifier(verifier: suspend (tokenOrJws: String) -> Boolean)

    suspend fun loadProducts()

    suspend fun loadGiftProducts() = Unit

    suspend fun purchase(
        productId: String,
        userId: String?,
    ): BillingPurchaseResult

    suspend fun purchaseGift(
        months: Int,
        orderId: String,
    ): BillingPurchaseResult = BillingPurchaseResult.NotSupported

    suspend fun restore(): Boolean

    suspend fun showManageSubscriptions()

    suspend fun reconcilePendingEntitlements()
}

expect class BillingManagerFactory() {
    fun create(): BillingManager
}
