package me.onvo.ui.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.onvo.domain.feature.auth.LoginCandidate
import me.onvo.domain.settings.ThemePreference
import me.onvo.presentation.feature.auth.login.LoginContract
import me.onvo.presentation.feature.auth.login.LoginViewModel
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.common.onvoText
import me.onvo.ui.common.resolve
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.viewmodel.koinViewModel

/**
 * RN parity: `components/login/MainLogView.jsx` — identifier-only input, social
 * buttons, Continue. On Continue, the ViewModel calls `/v2/auth/check`; on
 * success it emits [LoginContract.Effect.NavigateToPassword] with a resolved
 * [LoginCandidate], which the navigator turns into a push to LoginPassword.
 */
@Composable
fun LoginRoot(
    onNavigateHome: () -> Unit,
    onNavigateSignup: () -> Unit,
    onNavigateForgotPassword: () -> Unit,
    onNavigateToPassword: (LoginCandidate) -> Unit,
    onOpenTerms: () -> Unit = {},
    viewModel: LoginViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            LoginContract.Effect.NavigateToHome -> onNavigateHome()
            LoginContract.Effect.NavigateToSignup -> onNavigateSignup()
            LoginContract.Effect.NavigateToForgotPassword -> onNavigateForgotPassword()
            is LoginContract.Effect.NavigateToPassword -> onNavigateToPassword(effect.candidate)
            is LoginContract.Effect.ShowError -> {
                val text = effect.message.resolve()
                scope.launch { snackbarHostState.showSnackbar(text) }
            }
            LoginContract.Effect.Hapt -> Unit
        }
    }

    // Keep the welcome video's foreground readable in either app appearance.
    // Reuse the existing dark palette; the saved user preference is unchanged.
    OnvoTheme(themePreference = ThemePreference.Dark) {
        LoginIdentifierScreen(
            state = state,
            onIntent = viewModel::onIntent,
            snackbarHostState = snackbarHostState,
            onOpenTerms = onOpenTerms,
        )
    }
}

@Composable
private fun LoginIdentifierScreen(
    state: LoginContract.State,
    onIntent: (LoginContract.Intent) -> Unit,
    snackbarHostState: SnackbarHostState,
    onOpenTerms: () -> Unit = {},
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(OnvoTheme.colors.background),
    ) {
        // RN parity (`screens/signed-out/MainScreen.jsx`): looping `final.mp4`
        // backdrop with a 70% black overlay. KMP renders a static frame from
        // the same video (extracted at t=2s) since Compose Desktop has no
        // native video composable.
        val loginIcons = LocalLoginIcons.current
        if (loginIcons != null) {
            androidx.compose.foundation.Image(
                painter =
                    org.jetbrains.compose.resources
                        .painterResource(loginIcons.backdrop),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
            LoginMotionBackground(Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().background(
                    androidx.compose.ui.graphics.Color.Black
                        .copy(alpha = 0.7f),
                ),
            )
        }
        AuthForm(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(OnvoTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
        ) {
            // RN parity (`MainScreen.jsx:37-46`): the ONVO logo is pinned near the TOP (marginTop 80),
            // and the login cluster below is anchored to the BOTTOM via the weight spacer after the logo.
            Spacer(Modifier.height(OnvoTheme.spacing.xl))
            // RN parity (`components/login/MainLogView.jsx`): centered ONVO
            // wordmark image, ≈80dp wide. Falls back to text only when the
            // CompositionLocal isn't wired (tests / previews).
            if (loginIcons != null) {
                androidx.compose.foundation.Image(
                    painter =
                        org.jetbrains.compose.resources
                            .painterResource(loginIcons.logoWord),
                    contentDescription = "ONVO",
                    modifier =
                        Modifier
                            .width(120.dp)
                            .height(36.dp)
                            .align(Alignment.CenterHorizontally),
                )
            } else {
                Text(
                    text = "ONVO",
                    style = OnvoTheme.typography.displayLarge,
                    color = OnvoTheme.colors.onSurface,
                )
            }
            // Push the welcome text + input + social buttons + footer to the bottom of the screen
            // (RN `middleContainer { position:absolute, bottom:0 }`).
            Spacer(Modifier.weight(1f))

            // RN parity (task #95): `MainLogView.jsx:32-34,97-116` renders a
            // 14sp white `topText` (onvoText("ELEVATE YOUR WORLD", "ارتقِ بعالمك") — `translations/login.js#titleHead`)
            // above a 30sp `mainText` (onvoText("Discover, Connect, Grow", "اكتشف، تواصل، أنشئ عالمك") — `translations/login.js#header`).
            // Both centered, fontFamily 'main'. These are the visual anchor of the
            // welcome screen — KMP was missing them entirely. Strings inlined
            // until the translation registry is wired through `:ui`.
            Text(
                text = onvoText("ELEVATE YOUR WORLD", "ارتقِ بعالمك"),
                fontSize = 14.sp,
                fontWeight = FontWeight.W200,
                color = OnvoTheme.colors.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = onvoText("Discover, Connect, Grow", "اكتشف، تواصل، أنشئ عالمك"),
                fontSize = 30.sp,
                color = OnvoTheme.colors.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(OnvoTheme.spacing.lg))

            // RN parity (task #96, audit §16.1 rows #3 + #4):
            // `LoginButtons.jsx#LoginInput` is a 50dp filled pill with
            // `borderRadius:20`, `colors.inputBack` bg, leading 22dp tinted
            // user icon at 15dp from start, centered placeholder. KMP
            // previously used a Material `OutlinedTextField` with a floating
            // label — replaced with the same `BasicTextField`-in-`Box`
            // primitive used by `LoginPasswordRoot.PasswordPillInput`.
            LoginPillInput(
                value = state.identifier,
                onValueChange = { onIntent(LoginContract.Intent.IdentifierChanged(it)) },
                placeholder = onvoText("Email, phone, or username", "البريد أو الهاتف أو اسم المستخدم"),
                leadingIcon = loginIcons?.userIcon,
                enabled = !state.isLoading,
            )

            val canContinue = state.identifier.trim().length >= 3 && !state.isLoading
            // RN parity verified from RN-web screenshot + `LoginButtons.jsx`:
            // 50dp height, full-width, 20dp rounded-rectangle, white bg, black text,
            // onvoText("Continue", "متابعة") left + right-arrow icon at far right.
            Button(
                onClick = { onIntent(LoginContract.Intent.ContinueClicked) },
                enabled = canContinue,
                shape =
                    androidx.compose.foundation.shape
                        .RoundedCornerShape(20.dp),
                colors =
                    androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = androidx.compose.ui.graphics.Color.White,
                        contentColor = androidx.compose.ui.graphics.Color.Black,
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp),
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.height(20.dp),
                        color = OnvoTheme.colors.onPrimary,
                    )
                } else {
                    // RN parity (`LoginButtons.jsx:56`): onvoText("Continue", "متابعة") centered + a right-arrow glyph
                    // pinned to the far end (tinted to the button's black content color).
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(onvoText("Continue", "متابعة"), style = OnvoTheme.typography.button)
                        loginIcons?.continueArrow?.let { arrow ->
                            androidx.compose.foundation.Image(
                                painter =
                                    org.jetbrains.compose.resources
                                        .painterResource(arrow),
                                contentDescription = null,
                                colorFilter =
                                    androidx.compose.ui.graphics.ColorFilter
                                        .tint(androidx.compose.ui.graphics.Color.Black),
                                modifier =
                                    Modifier
                                        .align(Alignment.CenterEnd)
                                        .size(18.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(OnvoTheme.spacing.md))
            Text(
                onvoText("or", "أو"),
                // RN parity: the "or" separator is white @50%, not the #555 muted placeholder grey.
                color = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(OnvoTheme.spacing.md))

            // RN parity verified from RN-web screenshot + `LoginButtons.jsx#PlatformLogin`:
            // each OAuth provider is a full-width 50dp pill button, 20dp rounded
            // rectangle, white bg, black text, 24dp brand icon at left (15dp from
            // left edge), text centered. 20dp spacing between them.
            OAuthPillButton(
                icon = loginIcons?.google,
                label = onvoText("Continue with Google", "متابعة باستخدام جوجل"),
                enabled = !state.isLoading,
                onClick = { onIntent(LoginContract.Intent.GoogleClicked) },
            )
            OAuthPillButton(
                icon = loginIcons?.apple,
                label = onvoText("Continue with Apple", "متابعة باستخدام آبل"),
                enabled = !state.isLoading,
                onClick = { onIntent(LoginContract.Intent.AppleClicked) },
            )
            OAuthPillButton(
                icon = loginIcons?.twitter,
                label = onvoText("Continue with X", "متابعة باستخدام إكس"),
                enabled = !state.isLoading,
                onClick = { onIntent(LoginContract.Intent.TwitterClicked) },
            )

            Spacer(Modifier.height(OnvoTheme.spacing.md))

            // RN parity (task #95, audit row #5): `MainLogView.jsx:81-90` renders
            // "Don't have an account? <Sign up>" then "You agree to our <Terms> by signing up."
            // Both are 14sp/300, `rgba(255,255,255,0.5)` body; the inline `Sign up`
            // / `Terms` link is full-opacity #fff (NOT accent purple — audit row #5
            // explicitly flags the previous accent color as wrong).
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        onvoText("Don't have an account? ", "ليس لديك حساب؟ "),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.W300,
                        color = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
                    )
                    Text(
                        onvoText("Sign up", "إنشاء حساب"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.W400,
                        color = OnvoTheme.colors.onSurface,
                        modifier =
                            Modifier.clickable {
                                onIntent(LoginContract.Intent.SignupClicked)
                            },
                    )
                }
                Spacer(Modifier.height(4.dp))
                // Terms link footer (audit row #2). Tap on "Terms" opens the
                // hosted terms page in RN (`utils/calls/auth.js#openTerms`).
                // KMP routes through a no-op `ForgotPasswordClicked` for now —
                // a dedicated Effect.OpenTerms can be added once the in-app
                // browser surface is reachable from this screen.
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        onvoText("You agree to our ", "بإنشاء حسابك، توافق على "),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.W300,
                        color = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
                    )
                    Text(
                        onvoText("Terms", "الشروط"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.W400,
                        color = OnvoTheme.colors.onSurface,
                        // RN `openTerms` opens the hosted terms page in an in-app
                        // WebView; routed through the signed-out Browser destination.
                        modifier = Modifier.clickable(onClick = onOpenTerms),
                    )
                    Text(
                        onvoText(" by signing up.", "."),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.W300,
                        color = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/**
 * RN parity (`components/login/LoginButtons.jsx#LoginInput` with
 * `allowLight={true}`, task #96, audit §16.1 rows #3 + #4):
 *  - 50dp tall, full-width, 20dp rounded-rectangle, `colors.inputBack` bg
 *  - 22dp leading user icon positioned 15dp from start (tinted `mainSecound`
 *    in RN; KMP uses [OnvoColors.onSurfaceVariant])
 *  - 14sp white text input, single-line
 *  - Centered placeholder when value is empty (RN aligns left because of
 *    `paddingLeft:55`, but the visible result is "starts after the icon" —
 *    KMP mirrors that with `padding(start = 55.dp)` on the field when an icon
 *    is present, falling back to `start = 15.dp` when it's not)
 *
 * Distinct from `LoginPasswordRoot.PasswordPillInput` because that one has a
 * trailing eye toggle + visualTransformation; this is the plain identifier
 * variant.
 */
@Composable
internal fun LoginPillInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: org.jetbrains.compose.resources.DrawableResource?,
    enabled: Boolean,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions =
        androidx.compose.foundation.text.KeyboardOptions.Default,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(OnvoTheme.colors.inputBack),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (leadingIcon != null) {
            androidx.compose.foundation.Image(
                painter =
                    org.jetbrains.compose.resources
                        .painterResource(leadingIcon),
                contentDescription = null,
                // Black user glyph on a transparent dark pill (inputBack is null in dark) — tint a
                // muted white so the leading icon is visible, matching the placeholder's dimness.
                colorFilter =
                    androidx.compose.ui.graphics.ColorFilter
                        .tint(OnvoTheme.colors.onSurface.copy(alpha = 0.5f)),
                modifier =
                    Modifier
                        .padding(start = 15.dp)
                        .size(OnvoTheme.iconSizes.social),
            )
        }
        val leadingPad = if (leadingIcon != null) 55.dp else 15.dp
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(start = leadingPad, end = 15.dp),
            singleLine = true,
            enabled = enabled,
            keyboardOptions = keyboardOptions,
            textStyle =
                LocalTextStyle.current.copy(
                    color = OnvoTheme.colors.onSurface,
                    fontSize = 14.sp,
                ),
            cursorBrush = SolidColor(OnvoTheme.colors.onSurface),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            fontSize = 14.sp,
                            color = OnvoTheme.colors.onSurface.copy(alpha = 0.35f),
                        )
                    }
                    inner()
                }
            },
        )
    }
}

/**
 * RN parity (`components/login/LoginButtons.jsx#PlatformLogin`): full-width
 * 50dp button, 20dp rounded-rectangle, white bg, black text, 24dp brand icon
 * at left (positioned 15dp from edge), text label centered.
 */
@Composable
private fun OAuthPillButton(
    icon: org.jetbrains.compose.resources.DrawableResource?,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(
                    androidx.compose.foundation.shape
                        .RoundedCornerShape(20.dp),
                ).background(androidx.compose.ui.graphics.Color.White)
                .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            androidx.compose.foundation.Image(
                painter =
                    org.jetbrains.compose.resources
                        .painterResource(icon),
                contentDescription = null,
                modifier =
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 15.dp)
                        .size(24.dp),
            )
        }
        Text(
            label,
            color = androidx.compose.ui.graphics.Color.Black,
            style = OnvoTheme.typography.button,
        )
    }
}
