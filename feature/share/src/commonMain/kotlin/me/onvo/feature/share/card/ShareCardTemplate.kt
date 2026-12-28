package me.onvo.feature.share.card

/**
 * The 22 looks of a shared picture, in the exact order offered upstream (`ShareDesign`).
 * Free looks are open to everyone; Plus looks can be previewed and unlocked with ONVO Plus.
 */
internal enum class ShareCardTemplate(
    val wire: String,
    val isPremium: Boolean = false,
) {
    Cinema("cinema"),
    Aura("aura"),
    Holo("holo", isPremium = true),
    Lock("lock"),
    Magazine("magazine", isPremium = true),
    Glass("glass"),
    Arcade("arcade", isPremium = true),
    Receipt("receipt"),
    Cartridge("cartridge", isPremium = true),
    Pass("pass"),
    Neon("neon", isPremium = true),
    Chat("chat"),
    Comic("comic", isPremium = true),
    Sticker("sticker"),
    Duotone("duotone", isPremium = true),
    Popup("popup", isPremium = true),
    Board("board", isPremium = true),
    Night("night"),
    Paper("paper"),
    Album("album", isPremium = true),
    Print("print", isPremium = true),
    Lemon("lemon", isPremium = true),
    ;

    val titleKey: String get() = "share.design.$wire"

    companion object {
        val free: Set<ShareCardTemplate> =
            setOf(Cinema, Aura, Lock, Glass, Receipt, Pass, Chat, Sticker, Night, Paper)

        fun allFor(
            kind: ShareCardData.Kind,
            hasArt: Boolean = true,
        ): List<ShareCardTemplate> {
            val first =
                when (kind) {
                    ShareCardData.Kind.Post -> if (hasArt) listOf(Cinema, Glass) else listOf(Glass, Night)
                    ShareCardData.Kind.Question -> listOf(Chat, Glass)
                    ShareCardData.Kind.Profile -> listOf(Pass, Cinema)
                }
            val isWords = kind == ShareCardData.Kind.Post || kind == ShareCardData.Kind.Question
            return first + entries.filter { template ->
                if (template in first) return@filter false
                when (template) {
                    Pass -> !isWords
                    Chat -> isWords
                    Cinema, Album, Print, Magazine -> hasArt || !isWords
                    else -> true
                }
            }
        }
    }
}
