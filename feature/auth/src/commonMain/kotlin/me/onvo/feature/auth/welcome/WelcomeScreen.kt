package me.onvo.feature.auth.welcome

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.persistentListOf
import me.onvo.design.brand.OnvoSign
import me.onvo.design.brand.OnvoWordmark
import me.onvo.design.components.LivingShade
import me.onvo.design.components.LivingShadeTone
import me.onvo.design.components.PosterWords
import me.onvo.design.controls.ButtonKind
import me.onvo.design.controls.ButtonSize
import me.onvo.design.controls.IconButton
import me.onvo.design.controls.IconButtonSurface
import me.onvo.design.controls.MenuEntry
import me.onvo.design.controls.OnvoButton
import me.onvo.design.controls.OnvoMenu
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.media.Avatar
import me.onvo.design.text.tr
import me.onvo.design.theme.LocalReduceMotion
import me.onvo.design.theme.OnvoMotion
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.account.SignInProvider
import me.onvo.feature.auth.parts.AuthColumn
import me.onvo.feature.auth.parts.ProviderButtons
import me.onvo.feature.auth.parts.authSurface
import me.onvo.feature.auth.parts.titleKey
import me.onvo.feature.auth.signin.KnownFace
import me.onvo.feature.auth.signin.SignInIntent
import me.onvo.feature.auth.signin.SignInState

/** What the first page can open outside of the sign-in. */
interface WelcomeLinks {
    /** A page of our site, such as `/terms`. */
    fun page(path: String)

    fun support()
}

/**
 * The first page of the sign-in: pale lemon poster with soft living light (or black with a
 * luminous ONVO sign in dark mode), bold stacked poster words, and a rounded sheet sliding over
 * it with the ways in.
 */
@Composable
fun WelcomeScreen(
    state: SignInState,
    links: WelcomeLinks,
    onIntent: (SignInIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OnvoTheme.colors
    val sheetColor = if (colors.isDark) colors.sheet else authSurface
    val isStill = LocalReduceMotion.current
    val reveal = remember { Animatable(if (isStill) 1f else 0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, OnvoMotion.layout()) }

    Box(modifier.fillMaxSize().background(sheetColor)) {
        PosterGround(
            isDark = colors.isDark,
            reveal = reveal.value,
            modifier = Modifier.fillMaxWidth().heightIn(min = 380.dp).align(Alignment.TopCenter),
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            // Top bar spacing + poster words resting above the rounded sheet
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = true)
                    .heightIn(min = 240.dp)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(top = 64.dp, bottom = 26.dp)
                    .padding(horizontal = OnvoSpacing.page + 4.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                val reason = state.reason
                val headline = tr(reason?.titleKey ?: "auth.slider.games.title")
                Column(
                    Modifier
                        .widthIn(max = AuthColumn)
                        .graphicsLayer {
                            alpha = reveal.value.coerceIn(0f, 1f)
                            translationY = (1f - reveal.value) * 24.dp.toPx()
                        },
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PosterWords(
                        lines = twoLines(headline, onlyIfLong = reason != null),
                        size = if (reason == null) 58.sp else 44.sp,
                        color = colors.text,
                    )
                    Text(
                        text = tr(if (reason == null) "auth.slider.games.desc" else "auth.reason.text"),
                        style = OnvoTheme.type.body,
                        color = colors.textSecondary,
                    )
                }
            }

            // Rounded bottom sheet sliding up over the poster
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(sheetColor),
                contentAlignment = Alignment.TopCenter,
            ) {
                WaysIn(state, links, onIntent)
            }
        }
        Tools(state, links, onIntent)
    }
}

@Composable
private fun PosterGround(
    isDark: Boolean,
    reveal: Float,
    modifier: Modifier = Modifier,
) {
    Box(modifier.clipToBounds()) {
        if (isDark) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color.Black)
                    .drawBehind {
                        drawCircle(
                            brush =
                                Brush.radialGradient(
                                    colors = listOf(Color.White.copy(alpha = 0.2f), Color.White.copy(alpha = 0.06f), Color.Transparent),
                                    center = Offset(size.width * 0.9f, 0f),
                                    radius = 420.dp.toPx(),
                                ),
                        )
                    },
            )
        } else {
            LivingShade(Modifier.matchParentSize(), tone = LivingShadeTone.Poster)
        }
        OnvoSign(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .width(460.dp)
                    .offset(
                        x = ((1f - reveal) * 80f + 160f).dp,
                        y = 44.dp,
                    )
                    .graphicsLayer { rotationZ = -20f + reveal * 8f },
            color = if (isDark) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.55f),
        )
    }
}

@Composable
private fun WaysIn(
    state: SignInState,
    links: WelcomeLinks,
    onIntent: (SignInIntent) -> Unit,
) {
    var showsAll by rememberSaveable { mutableStateOf(false) }
    val face = state.face.takeUnless { showsAll }
    Column(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .widthIn(max = AuthColumn)
            .fillMaxWidth()
            .padding(horizontal = OnvoSpacing.page)
            .padding(top = OnvoSpacing.xl, bottom = OnvoSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(face, transitionSpec = { fadeIn(OnvoMotion.fade()) togetherWith fadeOut(OnvoMotion.fade()) }) { shown ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (shown != null) FaceHeader(shown)
                val waiting = state.registration
                if (waiting != null && shown == null) {
                    WaitingRegistration(waiting.email, onIntent, Modifier.padding(bottom = OnvoSpacing.lg))
                }
                if (shown == null) {
                    AllWays(state, onIntent)
                } else {
                    FaceWays(state, shown, onIntent, { showsAll = true }, Modifier.padding(top = OnvoSpacing.xl))
                }
            }
        }
        if (state.reason == null) {
            OnvoButton(
                title = tr("auth.welcome.browse"),
                onClick = { onIntent(SignInIntent.Leave) },
                kind = ButtonKind.Plain,
                enabled = !state.isAtWork,
                modifier = Modifier.padding(top = OnvoSpacing.md).alpha(0.6f),
            )
        }
        Terms(links, Modifier.padding(vertical = OnvoSpacing.sm))
    }
}

@Composable
private fun FaceHeader(face: KnownFace) {
    Avatar(url = face.avatarUrl, name = face.name, size = 88.dp)
    Text(
        text = tr("auth.login.title"),
        style = OnvoTheme.type.largeTitle,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = OnvoSpacing.lg).semantics { heading() },
    )
    Text(
        text = tr("auth.face.text"),
        style = OnvoTheme.type.body,
        color = OnvoTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun FaceWays(
    state: SignInState,
    face: KnownFace,
    onIntent: (SignInIntent) -> Unit,
    onOther: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
        OnvoButton(
            title = tr("auth.face.continue", "name" to face.name),
            onClick = { onIntent(SignInIntent.ContinueAsFace) },
            size = ButtonSize.Large,
            fullWidth = true,
            isLoading = state.running != null || state.isBusy || state.isChoosingSaved,
        )
        OnvoButton(
            title = tr("auth.face.other"),
            onClick = onOther,
            kind = ButtonKind.Secondary,
            size = ButtonSize.Large,
            fullWidth = true,
            enabled = !state.isAtWork,
        )
    }
}

@Composable
private fun AllWays(
    state: SignInState,
    onIntent: (SignInIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasApple = SignInProvider.Apple in state.ways
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (hasApple) {
            // App Store Guideline 4.8: prominent full-width Sign in with Apple pill first on iOS,
            // followed by Google/X and Email/username.
            ProviderButtons(
                providers = state.ways,
                running = state.running,
                enabled = !state.isAtWork,
                onStart = { onIntent(SignInIntent.Start(it)) },
                lastWay = state.lastWay,
            )
            OnvoButton(
                title = tr("auth.welcome.email"),
                onClick = { onIntent(SignInIntent.StartWithEmail) },
                icon = OnvoIcon.PersonCircle,
                kind = ButtonKind.Secondary,
                size = ButtonSize.Large,
                fullWidth = true,
                enabled = !state.isAtWork,
            )
        } else {
            OnvoButton(
                title = tr("auth.welcome.email"),
                onClick = { onIntent(SignInIntent.StartWithEmail) },
                icon = OnvoIcon.Mail,
                size = ButtonSize.Large,
                fullWidth = true,
                enabled = !state.isAtWork,
            )
            ProviderButtons(
                providers = state.ways,
                running = state.running,
                enabled = !state.isAtWork,
                onStart = { onIntent(SignInIntent.Start(it)) },
                lastWay = state.lastWay,
            )
        }
    }
}

/** The app was closed while a code was on its way. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaitingRegistration(
    email: String,
    onIntent: (SignInIntent) -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier.fillMaxWidth().background(OnvoTheme.colors.accentSoft, OnvoShape.card).padding(OnvoSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(tr("auth.resume.title"), style = OnvoTheme.type.headline, modifier = Modifier.semantics { heading() })
        Text(tr("auth.resume.text", "email" to email), style = OnvoTheme.type.meta, color = OnvoTheme.colors.textSecondary)
        FlowRow(Modifier.padding(top = OnvoSpacing.sm), horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
            OnvoButton(tr("auth.resume.action"), { onIntent(SignInIntent.Resume) }, kind = ButtonKind.Inverse)
            OnvoButton(tr("auth.resume.discard"), { onIntent(SignInIntent.Discard) }, kind = ButtonKind.Plain)
        }
    }
}

/** Above the poster: wordmark or close button, and the menu with legal/support. */
@Composable
private fun Tools(
    state: SignInState,
    links: WelcomeLinks,
    onIntent: (SignInIntent) -> Unit,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .padding(horizontal = OnvoSpacing.page, vertical = OnvoSpacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.reason != null) {
            IconButton(OnvoIcon.Close, tr("common.close"), { onIntent(SignInIntent.Leave) }, surface = IconButtonSurface.GlassClear)
        } else {
            OnvoWordmark(height = 30.dp, tint = OnvoTheme.colors.text)
        }
        Box {
            IconButton(OnvoIcon.More, tr("auth.menu.title"), { isMenuOpen = true }, surface = IconButtonSurface.GlassClear)
            OnvoMenu(
                isOpen = isMenuOpen,
                onDismiss = { isMenuOpen = false },
                items = persistentListOf(
                    MenuEntry(tr("auth.menu.terms"), OnvoIcon.Document) { links.page("/terms") },
                    MenuEntry(tr("auth.menu.privacy"), OnvoIcon.Shield) { links.page("/privacy") },
                    MenuEntry(tr("auth.menu.support"), OnvoIcon.Support) { links.support() },
                ),
            )
        }
    }
}

@Composable
private fun Terms(
    links: WelcomeLinks,
    modifier: Modifier,
) {
    val source = tr("auth.welcome.terms")
    val link = TextLinkStyles(SpanStyle(color = OnvoTheme.colors.text, textDecoration = TextDecoration.Underline))
    val text = remember(source, link) { linked(source, link, links::page) }
    Text(text, modifier, OnvoTheme.colors.textSecondary, style = OnvoTheme.type.caption, textAlign = TextAlign.Center)
}

/** Reads `[words](/path)`. */
internal fun linked(
    source: String,
    style: TextLinkStyles,
    onOpen: (String) -> Unit,
): AnnotatedString =
    buildAnnotatedString {
        var at = 0
        for (match in markdownLink.findAll(source)) {
            append(source, at, match.range.first)
            val (words, path) = match.destructured
            withLink(LinkAnnotation.Clickable(path, style) { onOpen(path) }) { append(words) }
            at = match.range.last + 1
        }
        append(source, at, source.length)
    }

private val markdownLink = Regex("""\[([^\]]+)]\((/[^)\s]*)\)""")

/** Two short sentences make two lines. Where a language says it in one, split near the middle. */
internal fun twoLines(
    text: String,
    onlyIfLong: Boolean = false,
): List<String> {
    if (onlyIfLong && text.length < 16) return listOf(text)
    val ends = setOf('.', '。', '।', '۔', '、', '，')
    val end = text.indexOfFirst { it in ends }
    if (end in 0 until text.lastIndex) {
        return listOf(text.substring(0, end + 1), text.substring(end + 1).trim())
    }
    val middle = text.length / 2
    val spaces = text.indices.filter { text[it] == ' ' }
    val split = spaces.minByOrNull { kotlin.math.abs(it - middle) } ?: return listOf(text)
    return listOf(text.substring(0, split), text.substring(split + 1))
}
