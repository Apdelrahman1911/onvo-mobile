package me.onvo.domain.membership

import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** What a year saves against twelve months. */
data class YearlySavings(
    val amount: Double,
    val percent: Int,
)

/**
 * Pure membership billing helpers matching `MembershipMath` in iOS `Membership.swift`:
 * - Member account token (`00000000-0000-0000-0000-<12-hex-uid>`)
 * - Guest purchase token (`6F6E766F-6775-4573-<random>`)
 * - Yearly savings calculation
 */
object MembershipMath {
    private const val GUEST_MARK = "6F6E766F-6775-4573-"

    /** The member ID as Apple carries it. The server accepts only this exact shape. */
    fun accountToken(userId: String?): String? {
        val raw = userId?.trim().orEmpty()
        val id = raw.toULongOrNull() ?: return null
        if (id == 0UL || id > 0xffff_ffff_ffffUL) return null
        val hex = id.toString(16).padStart(12, '0')
        return "00000000-0000-0000-0000-$hex"
    }

    /**
     * Who buys without an account. It names nobody: "onvo", "gu" and random digits. The server
     * knows the shape and gives such a purchase to the first account that brings it.
     */
    @OptIn(ExperimentalUuidApi::class)
    fun guestToken(): String {
        val tail = Uuid.random().toString().uppercase().drop(GUEST_MARK.length)
        return GUEST_MARK + tail
    }

    fun isGuest(buyer: String?): Boolean = buyer?.startsWith(GUEST_MARK, ignoreCase = true) == true

    /** What a year saves against twelve months. Null when there is nothing to show. */
    fun yearlySavings(
        monthly: Double,
        annual: Double,
    ): YearlySavings? {
        val year = monthly * 12.0
        if (year <= 0.0 || annual >= year) return null
        val percent = (((year - annual) / year) * 100.0).roundToInt()
        return if (percent > 0) YearlySavings(amount = year - annual, percent = percent) else null
    }
}

/** The facts about one App Store transaction that decide what happens to it. */
data class AppleReceipt(
    val id: ULong,
    val plan: MembershipPlan,
    /** `appAccountToken`: the ONVO member UUID, a guest token, or null on very old builds. */
    val buyer: String?,
    val expires: Instant?,
    /** Refunded, revoked, or replaced by an upgrade. */
    val ended: Boolean,
    val store: Store,
) {
    enum class Store { Production, Sandbox, Xcode }

    fun isCurrent(at: Instant): Boolean = !ended && (expires?.let { it > at } == true)
}

/**
 * Pure StoreKit / guest purchase decision rules matching iOS `MembershipRules.swift`
 * (`c29499e7` — subscribe to Plus without an account and claim purchase on sign-in).
 */
object MembershipRules {
    sealed interface Gate {
        data object Buy : Gate

        /** Apple already charges this member and the server does not know yet. Link it, never sell again. */
        data object Link : Gate

        /** An unpaid web checkout is open. Cancel this order, load the status, then ask again. */
        data class CancelOrder(
            val order: String,
        ) : Gate

        data object AlreadyMember : Gate

        data object Unavailable : Gate

        /** A web payment for this account may still go through. */
        data object WebPayment : Gate

        /** Plus is billed on the web. Creator can be bought here once it ends. */
        data class WebPlan(
            val until: Instant?,
        ) : Gate

        /** This Apple Account pays for another ONVO account right now. */
        data object OtherAccount : Gate

        /** It did in the past, and the server would refuse the new purchase after Apple charged for it. */
        data object OtherAccountBefore : Gate
    }

    fun gate(
        plan: MembershipPlan,
        status: MembershipStatus,
        history: List<AppleReceipt>,
        member: String,
        guestOwner: String? = null,
        now: Instant = Clock.System.now(),
    ): Gate {
        val tier = status.tier
        if (tier != null) {
            if (!(tier == Membership.Plus && plan.tier == Membership.Creator)) return Gate.AlreadyMember
            if (status.source != BillingSource.AppStore) return Gate.WebPlan(status.currentPeriodEnd)
        } else if (
            history.any {
                it.isCurrent(now) && (it.buyer.equals(member, ignoreCase = true) || MembershipMath.isGuest(it.buyer))
            }
        ) {
            return Gate.Link
        }
        if (plan !in status.sellableApplePlans) return Gate.Unavailable
        if (status.payment != null) return Gate.WebPayment
        if (status.checkoutState == "open") {
            return status.checkoutOrder?.let(Gate::CancelOrder) ?: Gate.WebPayment
        }
        val others =
            history.filter { receipt ->
                if (MembershipMath.isGuest(receipt.buyer)) {
                    guestOwner != null && !guestOwner.equals(member, ignoreCase = true)
                } else {
                    receipt.buyer != null && !receipt.buyer.equals(member, ignoreCase = true)
                }
            }
        if (others.any { it.isCurrent(now) }) return Gate.OtherAccount
        return if (others.isEmpty() || status.appleRelink) Gate.Buy else Gate.OtherAccountBefore
    }

    enum class Handling {
        Send,

        /** The server has it, or there is nothing left to grant. */
        Finish,

        /** Bought for another ONVO account. Neither post it nor finish it. */
        Leave,
    }

    fun handling(
        receipt: AppleReceipt,
        status: MembershipStatus?,
        accepted: Set<ULong>,
        member: String,
        now: Instant = Clock.System.now(),
    ): Handling {
        val expires = receipt.expires
        if (!receipt.isCurrent(now) || expires == null) return Handling.Finish
        // What somebody bought before they had an account comes along with them.
        if (receipt.buyer != null && !receipt.buyer.equals(member, ignoreCase = true) && !MembershipMath.isGuest(receipt.buyer)) {
            return Handling.Leave
        }
        if (receipt.id in accepted) return Handling.Finish
        if (
            status != null &&
            status.plusActive &&
            status.source == BillingSource.AppStore &&
            status.plan == receipt.plan &&
            status.currentPeriodEnd != null &&
            status.currentPeriodEnd + 1.seconds >= expires
        ) {
            return Handling.Finish
        }
        return Handling.Send
    }

    sealed interface Answer {
        data object Granted : Answer

        data object OtherAccount : Answer

        data object TestPurchase : Answer

        data object CheckStatus : Answer

        data object Rejected : Answer

        data object SignedOut : Answer

        data class Retry(
            val afterSeconds: Int?,
        ) : Answer
    }

    fun answer(
        status: MembershipStatus,
        receipt: AppleReceipt,
    ): Answer {
        val tier = status.tier ?: return Answer.Rejected
        return if (tier == Membership.Plus && receipt.plan.tier == Membership.Creator) Answer.Retry(null) else Answer.Granted
    }

    fun answer(
        httpStatus: Int,
        receipt: AppleReceipt,
        attempt: Int,
    ): Answer = when {
        httpStatus == 401 -> Answer.SignedOut
        httpStatus == 403 -> Answer.OtherAccount
        httpStatus == 409 -> Answer.CheckStatus
        httpStatus == 429 -> Answer.Retry(if (attempt < 4) 60 else null)
        httpStatus == 400 && receipt.store != AppleReceipt.Store.Production -> Answer.TestPurchase
        httpStatus in 400 until 500 -> Answer.Rejected
        else -> Answer.Retry(RETRY_BACKOFF.getOrNull(attempt))
    }

    private val RETRY_BACKOFF = listOf(2, 5, 15, 60)
}
