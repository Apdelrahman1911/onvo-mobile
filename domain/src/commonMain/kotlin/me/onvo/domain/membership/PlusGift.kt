package me.onvo.domain.membership

import kotlin.time.Instant
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult
import me.onvo.domain.people.Author

/** ONVO Plus that somebody gifted to this member. */
data class ReceivedGift(
    val order: String,
    val months: Int,
    val sender: Author? = null,
    val endsAt: Instant? = null,
    val seen: Boolean = false,
) {
    fun isOver(now: Instant): Boolean = endsAt?.let { it <= now } ?: false
}

/** Status of a gift order for the buyer. */
data class GiftOrder(
    val order: String,
    val state: String,
) {
    val isDelivered: Boolean get() = state == "active"
}

/** Whether somebody can currently receive a Plus gift from this store. */
data class GiftOffer(
    val available: Boolean,
)

interface GiftsRepository {
    suspend fun offer(
        account: String,
        store: String,
    ): AppResult<GiftOffer, AppError>

    suspend fun reserve(
        months: Int,
        account: String,
        requestId: String,
        store: String,
    ): AppResult<String, AppError>

    suspend fun deliver(
        order: String,
        signedReceiptOrToken: String,
        store: String,
    ): AppResult<GiftOrder, AppError>

    suspend fun pending(): AppResult<List<ReceivedGift>, AppError>

    suspend fun gift(order: String): AppResult<ReceivedGift, AppError>

    suspend fun seen(order: String): EmptyResult<AppError>
}
