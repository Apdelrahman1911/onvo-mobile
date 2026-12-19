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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import me.onvo.presentation.feature.auth.login.LoginContract
import me.onvo.presentation.feature.auth.login.LoginViewModel
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.common.onvoText
import me.onvo.ui.common.resolve
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.viewmodel.koinViewModel

/**
 * RN parity: `modals/Login.jsx` (screen=0, LoginBody) — preview header with
 * avatar/name/handle + password input + Sign in button + Forgot password link.
 */
@Composable
fun LoginPasswordRoot(
    candidateId: String,
    username: String?,
    fullname: String?,
    avatarUrl: String?,
    emailOrPhone: String?,
    onBack: () -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateForgotPassword: () -> Unit,
    viewModel: LoginViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            LoginContract.Effect.NavigateToHome -> onNavigateHome()
            LoginContract.Effect.NavigateToForgotPassword -> onNavigateForgotPassword()
            is LoginContract.Effect.ShowError -> {
                val text = effect.message.resolve()
                scope.launch { snackbarHostState.showSnackbar(text) }
            }
            else -> Unit
        }
    }

    LaunchedEffect(candidateId) {
        // Step-2 entry: ensure the ViewModel's identifier value matches the candidate id we received
        // so error messaging can show the right context if the user retries.
        viewModel.onIntent(LoginContract.Intent.IdentifierChanged(candidateId))
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(OnvoTheme.colors.background),
    ) {
        AuthForm(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(OnvoTheme.spacing.xl),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = onvoText("Back", "رجوع"),
                        tint = OnvoTheme.colors.onSurface,
                    )
                }
            }
            Spacer(Modifier.height(OnvoTheme.spacing.md))

            // RN parity (`modals/Login.jsx:33-34`): `welcomeStyle` is 20sp/100
            // brand-purple, subhead is 14sp/100 mainColor opacity 0.5.
            Text(
                onvoText("Welcome back", "مرحبًا بعودتك"),
                fontSize = 20.sp,
                fontWeight = FontWeight.W100,
                // RN parity (`modals/Login.jsx:196-200`): welcome heading is mainColor (white), not purple.
                color = OnvoTheme.colors.onSurface,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                onvoText("Please enter your password", "أدخل كلمة المرور"),
                fontSize = 14.sp,
                fontWeight = FontWeight.W100,
                // RN parity (`Login.jsx:34`): subhead is the same white at 50% opacity.
                color = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
            )
            Spacer(Modifier.height(30.dp))

            // RN parity (task #99, audit rows #8 + #9): `modals/Login.jsx:36-41`
            // renders a 60dp circular avatar + a 2-line column with
            //  - line 1 (`userInfo` + bold): `data.fullname` — 16sp left-aligned, NO verified glyph
            //  - line 2 (`userInfo` + opacity 0.5 + fontSize 14): raw `data.username || data.email || data.phone` — NO `@` prefix
            // Both lines use `colors.mainColor` (= `onSurface` in dark mode).
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = null,
                    modifier =
                        Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(OnvoTheme.colors.surface),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        fullname.orEmpty(),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = OnvoTheme.colors.onSurface,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        // RN: `data.username || data.email || data.phone` — RAW,
                        // no `@` prefix (audit row #9 — previous KMP impl
                        // prepended `@` which doesn't match RN).
                        username ?: emailOrPhone.orEmpty(),
                        fontSize = 14.sp,
                        color = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
                    )
                }
            }

            Spacer(Modifier.height(30.dp))

            // RN parity (task #99, audit row #11): `LoginButtons.jsx#LoginInput`
            // with `allowLight={true}` renders a 50dp `inputContainer` with
            // `borderRadius:20` over `colors.inputBack`, leading 24dp tinted
            // password icon, `secureTextEntry` toggled by a trailing eye
            // button (`LoginButtons.jsx:116-120`). KMP previously used a
            // Material OutlinedTextField with no eye affordance — replaced
            // here with a custom `BasicTextField` styled to match the RN
            // pill exactly, plus an eye toggle on the right.
            PasswordPillInput(
                value = state.password,
                onValueChange = { viewModel.onIntent(LoginContract.Intent.PasswordChanged(it)) },
                isPasswordVisible = state.isPasswordVisible,
                onToggleVisibility = {
                    viewModel.onIntent(LoginContract.Intent.TogglePasswordVisibility)
                },
                enabled = !state.isLoading,
            )

            // Spacer pushes the footer to the bottom — RN `modals/Login.jsx:165`
            // wraps the footer in a `SafeAreaView` anchored below the body.
            Spacer(Modifier.weight(1f))

            // RN parity (task #99, audit row #10): `modals/Login.jsx:165-177`
            // footer Row: Forgot link bottom-LEFT at 16sp mainColor +
            // primary action right (the LoginButton itself stays in the
            // existing flow above — we keep Sign in there per current MVI
            // wiring and surface only the Forgot link in the bottom-left
            // footer slot to match RN's left-pinned position).
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = OnvoTheme.spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    onvoText("Forgot password?", "نسيت كلمة المرور؟"),
                    fontSize = 16.sp,
                    color = OnvoTheme.colors.onSurface,
                    modifier =
                        Modifier
                            .clickable(enabled = !state.isLoading) {
                                viewModel.onIntent(LoginContract.Intent.ForgotPasswordClicked)
                            },
                )
                val canSubmit = state.password.length >= 6 && !state.isLoading
                Button(
                    onClick = {
                        viewModel.onIntent(LoginContract.Intent.PasswordSubmitClicked(candidateId))
                    },
                    enabled = canSubmit,
                    // RN parity (`modals/Login.jsx#loginButton`): a 35dp rounded-50 WHITE pill, black text.
                    shape = RoundedCornerShape(50),
                    colors =
                        androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = androidx.compose.ui.graphics.Color.White,
                            contentColor = androidx.compose.ui.graphics.Color.Black,
                        ),
                    contentPadding =
                        androidx.compose.foundation.layout
                            .PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.height(35.dp),
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = androidx.compose.ui.graphics.Color.Black,
                        )
                    } else {
                        Text(onvoText("Sign in", "تسجيل الدخول"), style = OnvoTheme.typography.button)
                    }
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
 * RN parity (`LoginButtons.jsx#LoginInput` with `allowLight={true}`):
 *  - 50dp tall, full-width, 20dp rounded-rectangle, `colors.inputBack` bg
 *  - 24dp leading password icon, 15dp from edge (omitted here until the
 *    `login_password` PNG is wired through `LocalLoginIcons` — TODO #99 follow-up)
 *  - 14sp white text input
 *  - Trailing 24dp eye toggle (`login_eye_open` / `login_eye_closed` PNGs;
 *    Unicode `eye` / `eye-slash` glyph as the safe fallback until the PNG
 *    bundle exposes them on `LoginIcons`).
 */
@Composable
internal fun PasswordPillInput(
    value: String,
    onValueChange: (String) -> Unit,
    isPasswordVisible: Boolean,
    onToggleVisibility: () -> Unit,
    enabled: Boolean,
    placeholder: String = onvoText("Password", "كلمة المرور"),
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
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // RN parity (`LoginButtons.jsx#LoginInput`): 24dp leading password icon.
            Icon(
                Icons.Filled.Key,
                contentDescription = null,
                tint = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier =
                    Modifier
                        .weight(1f)
                        .height(50.dp),
                singleLine = true,
                enabled = enabled,
                textStyle =
                    LocalTextStyle.current.copy(
                        color = OnvoTheme.colors.onSurface,
                        fontSize = 14.sp,
                    ),
                cursorBrush = SolidColor(OnvoTheme.colors.onSurface),
                visualTransformation =
                    if (isPasswordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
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
            // Trailing show/hide eye toggle (RN `LoginButtons.jsx:116-120`).
            IconButton(onClick = onToggleVisibility, enabled = enabled) {
                Icon(
                    if (isPasswordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (isPasswordVisible) onvoText("Hide password", "إخفاء كلمة المرور") else onvoText("Show password", "إظهار كلمة المرور"),
                    tint = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
