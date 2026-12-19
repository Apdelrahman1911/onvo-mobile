package me.onvo.ui.common

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import me.onvo.ui.theme.OnvoTheme

// RN parity (`components/posts/PostItem.jsx:39-64` `renderTextWithLinks` + `utils/Helps.js`):
// http(s) URLs AND @mentions are rendered in `colors.main` (the accent). URLs open in the
// platform browser; @mentions navigate to the mentioned profile when [onMentionClick] is supplied
// (RN `navigation.navigate('ProfilePage', { id: part.slice(1) })`).
private val LINK_REGEX = Regex("""(https?://\S+)|(@[A-Za-z0-9_]+)""")

/**
 * Ambient handler invoked when a tapped @mention should open the mentioned user's profile. The value
 * is the username with the leading `@` stripped (RN `navigation.navigate('ProfilePage', {id: …})`).
 *
 * This is the @mention parallel to Compose's built-in [androidx.compose.ui.platform.LocalUriHandler]
 * (which [LinkifiedText] already uses for URLs): provided ONCE at the NavHost, it makes mentions
 * clickable in every body-text render — feed, post detail, discovery, profile, and inbox messages —
 * without each call site threading a callback. `null` (the default, e.g. in tests/previews) keeps
 * mentions tinted-but-inert, matching the prior behaviour.
 */
val LocalMentionNavigator = staticCompositionLocalOf<((String) -> Unit)?> { null }

/**
 * Renders [text] with URLs and @mentions highlighted in [OnvoTheme.colors.accent].
 * URLs are tappable via the platform link handler; @mentions are tappable only when
 * [onMentionClick] is provided (otherwise they are merely tinted, matching RN's visual).
 */
@Composable
fun LinkifiedText(
    text: String,
    style: TextStyle = LocalTextStyle.current,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
    onMentionClick: ((String) -> Unit)? = null,
) {
    val accent = OnvoTheme.colors.accent
    val onSurface = OnvoTheme.colors.onSurface
    // Explicit callback wins; otherwise fall back to the ambient navigator so callers that don't
    // thread a handler (the entire feed/detail/inbox today) still get tappable mentions.
    val mentionHandler = onMentionClick ?: LocalMentionNavigator.current
    val annotated: AnnotatedString =
        remember(text, accent, onSurface, mentionHandler) {
            val linkStyles = TextLinkStyles(style = SpanStyle(color = accent))
            buildAnnotatedString {
                var last = 0
                LINK_REGEX.findAll(text).forEach { match ->
                    if (match.range.first > last) {
                        withStyle(SpanStyle(color = onSurface)) {
                            append(text.substring(last, match.range.first))
                        }
                    }
                    val url = match.groups[1]?.value
                    val mention = match.groups[2]?.value
                    // A mention only counts when `@` starts a token — the preceding char is start-of-text
                    // or whitespace. Mirrors RN's split-on-whitespace `startsWith('@')` and avoids tinting
                    // the `@domain` inside an email. Done in code: Kotlin/Native's Regex has no lookbehind.
                    val mentionIsToken =
                        mention != null && (match.range.first == 0 || text[match.range.first - 1].isWhitespace())
                    when {
                        url != null ->
                            withLink(LinkAnnotation.Url(url = url, styles = linkStyles)) { append("\u2066$url\u2069") }
                        mentionIsToken && mentionHandler != null ->
                            withLink(
                                LinkAnnotation.Clickable(tag = "mention", styles = linkStyles) {
                                    mentionHandler(mention!!.removePrefix("@"))
                                },
                            ) { append("\u2066${mention!!}\u2069") }
                        mentionIsToken ->
                            // No navigation handler wired: still tint the mention like RN.
                            withStyle(SpanStyle(color = accent)) { append("\u2066${mention!!}\u2069") }
                        mention != null ->
                            // `@` mid-token (e.g. inside an email) — render as plain text, not a mention.
                            withStyle(SpanStyle(color = onSurface)) { append(mention) }
                    }
                    last = match.range.last + 1
                }
                if (last < text.length) {
                    withStyle(SpanStyle(color = onSurface)) { append(text.substring(last)) }
                }
            }
        }
    Text(
        text = annotated,
        // Paragraphs choose direction from their own first strong character, not the app locale.
        style = style.copy(textDirection = TextDirection.Content),
        modifier = modifier,
        maxLines = maxLines,
        overflow = overflow,
        textAlign = textAlign ?: TextAlign.Start,
    )
}
