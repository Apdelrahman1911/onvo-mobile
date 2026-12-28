package me.onvo.design.badges

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BadgeRuleTest {
    @Test
    fun `resolves business, crew, and affiliation badges cleanly`() {
        val business =
            BadgeMark.marks(
                isVerified = true,
                membership = null,
                creatorStyle = null,
                badges = emptyList(),
                isBusiness = true,
                affiliation = null,
            )
        assertTrue(business.isNotEmpty())
        assertEquals(BadgeArtwork.Business, business.first().artwork)

        val crew =
            BadgeMark.marks(
                isVerified = false,
                membership = "plus",
                creatorStyle = null,
                badges = listOf("crew"),
                isBusiness = false,
                affiliation = BadgeAffiliation("b1", "acme", "Acme", "https://cdn.onvo.me/acme.png"),
            )
        assertEquals(BadgeArtwork.Crew, crew.first().artwork)
        assertEquals("acme", crew.last().business?.username)
    }
}
