package me.onvo.domain.chats

/**
 * The 12 conversation themes synced across participants (`PUT dms|groups/{id}/theme`).
 * Names match the server wire values in `apps/api/src/modules/dms/themes.ts`.
 */
enum class ChatSkin(
    val wire: String,
) {
    Mono("mono"),
    Lemon("lemon"),
    Tide("tide"),
    Ember("ember"),
    Orchid("orchid"),
    Moss("moss"),
    Dune("dune"),
    Midnight("midnight"),
    Frost("frost"),
    Cherry("cherry"),
    Arcade("arcade"),
    Aurora("aurora"),
    ;

    val isFree: Boolean get() = this == Mono || this == Lemon

    val titleKey: String get() = "inbox.theme.$wire"

    companion object {
        fun of(wire: String?): ChatSkin? = entries.firstOrNull { it.wire.equals(wire, ignoreCase = true) }
    }
}

/** Counts of tagged inbox messages from `GET dms/tags`. */
data class MessageTagCount(
    val tag: String,
    val count: Int,
    val gameTitle: String? = null,
)
