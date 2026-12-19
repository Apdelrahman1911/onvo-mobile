package me.onvo.ui.feature.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.ImmutableList
import me.onvo.domain.feature.profile.SocialLink
import me.onvo.domain.feature.profile.SocialLinkKind
import me.onvo.ui.theme.OnvoTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Bundle of 24×24 PNG handles for every [SocialLinkKind] the profile header
 * can render. Wired by `:composeApp` because `:ui` cannot import generated
 * `Res` (same pattern as [me.onvo.ui.navigation.DrawerIcons]).
 *
 * When [LocalSocialIcons] is `null` (default — previews, tests), the row
 * renders a tinted placeholder glyph so the layout shape is still correct.
 */
data class SocialIcons(
    val twitter: DrawableResource,
    val instagram: DrawableResource,
    val tiktok: DrawableResource,
    val youtube: DrawableResource,
    val snapchat: DrawableResource,
    val facebook: DrawableResource,
    val linkedIn: DrawableResource,
    val github: DrawableResource,
    val reddit: DrawableResource,
    val pinterest: DrawableResource,
    val spotify: DrawableResource,
    val soundcloud: DrawableResource,
    val whatsapp: DrawableResource,
    val gmail: DrawableResource,
    val anghami: DrawableResource,
    val behance: DrawableResource,
    /** Discord uses the placeholder glyph — adjust when a dedicated PNG lands. */
)

val LocalSocialIcons = staticCompositionLocalOf<SocialIcons?> { null }

/** Resolve the matching PNG for a given [SocialLinkKind], or null if no asset exists. */
@Composable
internal fun SocialIcons?.resolve(kind: SocialLinkKind): DrawableResource? = when (kind) {
    SocialLinkKind.Twitter -> this?.twitter
    SocialLinkKind.Instagram -> this?.instagram
    SocialLinkKind.TikTok -> this?.tiktok
    SocialLinkKind.YouTube -> this?.youtube
    SocialLinkKind.Snapchat -> this?.snapchat
    SocialLinkKind.Facebook -> this?.facebook
    SocialLinkKind.LinkedIn -> this?.linkedIn
    SocialLinkKind.GitHub -> this?.github
    SocialLinkKind.Reddit -> this?.reddit
    SocialLinkKind.Pinterest -> this?.pinterest
    SocialLinkKind.Spotify -> this?.spotify
    SocialLinkKind.SoundCloud -> this?.soundcloud
    SocialLinkKind.WhatsApp -> this?.whatsapp
    SocialLinkKind.Email -> this?.gmail
    SocialLinkKind.Anghami -> this?.anghami
    SocialLinkKind.Behance -> this?.behance
    // RN's source SocialIcons.jsx doesn't ship a dedicated Discord PNG in this port yet — render the
    // placeholder glyph until that asset lands. Website is intentionally icon-less (RN has none).
    SocialLinkKind.Discord,
    SocialLinkKind.Website,
    -> null
}

/**
 * RN parity (`components/profile/SocialIcons.jsx:7-62`): Row of 24dp brand-tinted
 * icons rendered below the verified-name + username block of the profile header.
 * Tapping each icon emits a [me.onvo.presentation.feature.profile.ProfileContract.Intent.SocialLinkClicked]
 * carrying the URL — the screen resolves the effect to a platform browser launch.
 *
 * When [links] is empty the row collapses (RN sets `display:none`).
 */
@Composable
fun SocialLinksRow(
    links: ImmutableList<SocialLink>,
    onClick: (SocialLink) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (links.isEmpty()) return
    val icons = LocalSocialIcons.current
    // RN parity (`SocialIcons.jsx` buttonsContainer: justifyContent + alignItems 'center', marginTop
    // 20; each iconContainer marginHorizontal 7.5 → 15dp between icons): a CENTRED row. RN itself is a
    // plain centred View that would clip a long link list off-screen; here the row stays centred while
    // the icons fit AND scrolls horizontally once there are more than fit — so no link is unreachable.
    // `widthIn(min = viewport width)` forces the scrolling Row to span the full width, so the
    // `CenterHorizontally` arrangement centres the icons while they fit and the Row only grows (and
    // becomes scrollable) once their combined width overflows.
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(top = 20.dp),
    ) {
        val viewportWidth = maxWidth
        Row(
            modifier =
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .widthIn(min = viewportWidth),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(15.dp, Alignment.CenterHorizontally),
        ) {
            links.forEach { link ->
                val resource = icons.resolve(link.kind)
                Box(
                    modifier =
                        Modifier
                            .size(24.dp)
                            .minimumInteractiveComponentSize()
                            .clickable(onClickLabel = "Open ${link.kind.name}", role = Role.Button) { onClick(link) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (resource != null) {
                        Image(
                            painter = painterResource(resource),
                            contentDescription = link.kind.name,
                            modifier = Modifier.size(24.dp),
                            colorFilter = ColorFilter.tint(OnvoTheme.colors.onSurface),
                        )
                    } else {
                        // Placeholder glyph — RN treats unknown providers identically. Renders the
                        // first character of the kind in the brand-purple as a fallback.
                        Text(
                            text = link.kind.name.take(1),
                            color = OnvoTheme.colors.accent,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
    }
}
