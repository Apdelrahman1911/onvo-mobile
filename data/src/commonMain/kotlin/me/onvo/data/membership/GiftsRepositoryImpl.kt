package me.onvo.data.membership

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult
import me.onvo.core.result.map
import me.onvo.data.api.Api
import me.onvo.data.api.JsonRow
import me.onvo.data.api.jsonBody
import me.onvo.data.people.author
import me.onvo.domain.membership.GiftOffer
import me.onvo.domain.membership.GiftOrder
import me.onvo.domain.membership.GiftsRepository
import me.onvo.domain.membership.ReceivedGift

class GiftsRepositoryImpl(
    private val api: Api,
) : GiftsRepository {
    override suspend fun offer(
        account: String,
        store: String,
    ): AppResult<GiftOffer, AppError> =
        api.get("subscriptions/gifts/offer/$account", "store" to store) { GiftOffer(it.flag("available", or = false)) }

    override suspend fun reserve(
        months: Int,
        account: String,
        requestId: String,
        store: String,
    ): AppResult<String, AppError> = api.post(
        "subscriptions/gifts/$store",
        jsonBody("recipient_id" to account, "months" to months, "request_id" to requestId.lowercase()),
    ) { it.text("order") ?: it.missing("order") }

    override suspend fun deliver(
        order: String,
        signedReceiptOrToken: String,
        store: String,
    ): AppResult<GiftOrder, AppError> {
        val body =
            if (store == "apple") {
                jsonBody("signed_transaction" to signedReceiptOrToken)
            } else {
                jsonBody("purchase_token" to signedReceiptOrToken)
            }
        return api.post("subscriptions/gifts/${order.lowercase()}/$store", body) { it.giftOrder() }
    }

    override suspend fun pending(): AppResult<ImmutableList<ReceivedGift>, AppError> =
        api.list("subscriptions/gifts/pending") { it.receivedGift() }.map { it.toImmutableList() }

    override suspend fun gift(order: String): AppResult<ReceivedGift, AppError> =
        api.get("subscriptions/gifts/$order") { it.receivedGift() }

    override suspend fun seen(order: String): EmptyResult<AppError> =
        api.post("subscriptions/gifts/$order/seen", jsonBody())
}

internal fun JsonRow.receivedGift(): ReceivedGift = ReceivedGift(
    order = text("order") ?: missing("order"),
    months = int("months") ?: missing("months"),
    sender = row("sender")?.author(),
    endsAt = date("ends_at"),
    seen = flag("seen", or = false),
)

internal fun JsonRow.giftOrder(): GiftOrder = GiftOrder(
    order = text("order") ?: missing("order"),
    state = text("state").orEmpty(),
)
