package me.onvo.ui.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardCapitalization
import me.onvo.ui.common.onvoText
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.onvo.presentation.feature.auth.reset.ResetPasswordContract
import me.onvo.presentation.feature.auth.reset.ResetPasswordViewModel
import me.onvo.presentation.feature.auth.signup.SignupContract
import me.onvo.presentation.feature.auth.signup.SignupViewModel
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SignupRoot(
    onNavigateHome: () -> Unit,
    onNavigateLogin: () -> Unit,
    viewModel: SignupViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val emailTaken = onvoText("This email is already in use.", "البريد الإلكتروني مستخدم بالفعل.")
    val usernameTaken = onvoText("This username is already in use.", "اسم المستخدم مستخدم بالفعل.")
    val failed = onvoText("Couldn’t create the account. Check your details.", "تعذّر إنشاء الحساب. تحقق من معلوماتك.")
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            SignupContract.Effect.NavigateToHome -> onNavigateHome()
            SignupContract.Effect.NavigateToLogin -> onNavigateLogin()
            is SignupContract.Effect.ShowError -> {
                val text = when ((effect.message as? me.onvo.core.ui.UiText.Resource)?.resourceKey) {
                    "error_email_taken" -> emailTaken
                    "error_username_taken" -> usernameTaken
                    else -> failed
                }
                scope.launch { snackbarHostState.showSnackbar(text) }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(OnvoTheme.colors.background)) {
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(OnvoTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
        ) {
            Spacer(Modifier.height(OnvoTheme.spacing.huge))
            Text(onvoText("Create account", "إنشاء حساب"), style = OnvoTheme.typography.displaySmall, color = OnvoTheme.colors.onSurface)
            Text(
                onvoText("Use 2–30 letters, numbers or underscores for your username and at least 8 characters for your password.", "استخدم من ٢ إلى ٣٠ حرفًا إنجليزيًا أو رقمًا أو شرطة سفلية لاسم المستخدم، و٨ أحرف على الأقل لكلمة المرور."),
                style = OnvoTheme.typography.bodyMedium,
                color = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
            )
            Spacer(Modifier.height(OnvoTheme.spacing.lg))
            val loginIcons = LocalLoginIcons.current
            var pwVisible by remember { mutableStateOf(false) }
            var confirmVisible by remember { mutableStateOf(false) }
            LoginPillInput(
                value = state.email,
                onValueChange = { viewModel.onIntent(SignupContract.Intent.EmailChanged(it)) },
                placeholder = onvoText("Email", "البريد الإلكتروني"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                leadingIcon = loginIcons?.userIcon,
                enabled = !state.isLoading,
            )
            LoginPillInput(
                value = state.username,
                onValueChange = { viewModel.onIntent(SignupContract.Intent.UsernameChanged(it.filterNot(Char::isWhitespace))) },
                placeholder = onvoText("Username", "اسم المستخدم"),
                leadingIcon = loginIcons?.userIcon,
                enabled = !state.isLoading,
            )
            LoginPillInput(
                value = state.name,
                onValueChange = { viewModel.onIntent(SignupContract.Intent.NameChanged(it)) },
                placeholder = onvoText("Display name (optional)", "الاسم المعروض (اختياري)"),
                leadingIcon = loginIcons?.userIcon,
                enabled = !state.isLoading,
            )
            PasswordPillInput(
                value = state.password,
                onValueChange = { viewModel.onIntent(SignupContract.Intent.PasswordChanged(it)) },
                isPasswordVisible = pwVisible,
                onToggleVisibility = { pwVisible = !pwVisible },
                enabled = !state.isLoading,
                placeholder = onvoText("Password", "كلمة المرور"),
            )
            PasswordPillInput(
                value = state.confirmPassword,
                onValueChange = { viewModel.onIntent(SignupContract.Intent.ConfirmPasswordChanged(it)) },
                isPasswordVisible = confirmVisible,
                onToggleVisibility = { confirmVisible = !confirmVisible },
                enabled = !state.isLoading,
                placeholder = onvoText("Confirm password", "تأكيد كلمة المرور"),
            )
            Spacer(Modifier.height(OnvoTheme.spacing.md))
            Button(
                onClick = { viewModel.onIntent(SignupContract.Intent.SubmitClicked) },
                enabled = state.canSubmit && !state.isLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(onvoText("Sign up", "إنشاء حساب"), style = OnvoTheme.typography.button)
            }
            TextButton(onClick = { viewModel.onIntent(SignupContract.Intent.BackToLogin) }) {
                Text(onvoText("Already have an account? Sign in", "لديك حساب؟ سجّل الدخول"), color = OnvoTheme.colors.accent)
            }
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun ResetPasswordRoot(
    onNavigateLogin: () -> Unit,
    viewModel: ResetPasswordViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resent = onvoText("Check your email for a new code.", "تحقق من بريدك الإلكتروني لاستلام الرمز الجديد.")
    val resetFailed = onvoText("Check your details and reset code, then try again.", "تأكد من معلوماتك ورمز الاستعادة وحاول مرة أخرى.")
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            ResetPasswordContract.Effect.NavigateToLogin -> onNavigateLogin()
            ResetPasswordContract.Effect.CodeResent ->
                scope.launch { snackbarHostState.showSnackbar(resent) }
            is ResetPasswordContract.Effect.ShowError -> {
                val text = resetFailed
                scope.launch { snackbarHostState.showSnackbar(text) }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(OnvoTheme.colors.background)) {
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(OnvoTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
        ) {
            Spacer(Modifier.height(OnvoTheme.spacing.huge))
            Text(
                when (state.step) {
                    ResetPasswordContract.Step.RequestIdentifier -> onvoText("Reset password", "إعادة تعيين كلمة المرور")
                    ResetPasswordContract.Step.SubmitCode -> onvoText("Enter your reset code", "أدخل رمز الاستعادة")
                    ResetPasswordContract.Step.ChangePassword -> onvoText("Choose a new password", "اختر كلمة مرور جديدة")
                    ResetPasswordContract.Step.Done -> onvoText("Password updated", "تم تحديث كلمة المرور")
                },
                style = OnvoTheme.typography.displaySmall,
                color = OnvoTheme.colors.onSurface,
            )
            Spacer(Modifier.height(OnvoTheme.spacing.lg))
            when (state.step) {
                ResetPasswordContract.Step.RequestIdentifier ->
                    OutlinedTextField(
                        state.identifier,
                        { viewModel.onIntent(ResetPasswordContract.Intent.IdentifierChanged(it)) },
                        label = { Text(onvoText("Email or username", "البريد الإلكتروني أو اسم المستخدم")) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                ResetPasswordContract.Step.SubmitCode -> {
                    Text(
                        onvoText("Enter the 8 letters and numbers from your email.", "أدخل الرمز المكوّن من ٨ أحرف وأرقام المرسل إلى بريدك الإلكتروني."),
                        style = OnvoTheme.typography.bodySmall,
                        color = OnvoTheme.colors.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = OnvoTheme.spacing.sm),
                    )
                    ResetCodeInput(
                        code = state.code,
                        onCodeChange = { viewModel.onIntent(ResetPasswordContract.Intent.CodeChanged(it)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = { viewModel.onIntent(ResetPasswordContract.Intent.ResendCodeClicked) },
                        enabled = !state.isLoading,
                    ) {
                        Text(
                            onvoText("Resend code", "إعادة إرسال الرمز"),
                            color = OnvoTheme.colors.onSurface,
                            fontSize = 16.sp,
                        )
                    }
                }
                ResetPasswordContract.Step.ChangePassword -> {
                    OutlinedTextField(
                        state.newPassword,
                        { viewModel.onIntent(ResetPasswordContract.Intent.NewPasswordChanged(it)) },
                        label = { Text(onvoText("New password (at least 8 characters)", "كلمة المرور الجديدة (٨ أحرف على الأقل)")) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    OutlinedTextField(
                        state.confirmPassword,
                        { viewModel.onIntent(ResetPasswordContract.Intent.ConfirmPasswordChanged(it)) },
                        label = { Text(onvoText("Confirm new password", "تأكيد كلمة المرور الجديدة")) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = state.confirmPassword.isNotEmpty() && state.confirmPassword != state.newPassword,
                    )
                }
                ResetPasswordContract.Step.Done ->
                    Text(
                        onvoText("Sign in with your new password.", "سجّل الدخول بكلمة المرور الجديدة."),
                        color = OnvoTheme.colors.success,
                    )
            }
            Spacer(Modifier.height(OnvoTheme.spacing.md))
            Button(
                onClick = { viewModel.onIntent(ResetPasswordContract.Intent.Next) },
                enabled = !state.isLoading && state.canContinue,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.step == ResetPasswordContract.Step.Done) onvoText("Back to sign in", "العودة لتسجيل الدخول") else onvoText("Continue", "متابعة"))
            }
            if (state.step != ResetPasswordContract.Step.Done) TextButton(enabled = !state.isLoading, onClick = { viewModel.onIntent(ResetPasswordContract.Intent.Back) }) {
                Text(if (state.step == ResetPasswordContract.Step.RequestIdentifier) onvoText("Cancel", "إلغاء") else onvoText("Back", "رجوع"), color = OnvoTheme.colors.accent)
            }
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun ResetCodeInput(
    code: String,
    onCodeChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderShape = RoundedCornerShape(50)
    val textColor = OnvoTheme.colors.onSurface
    val borderColor = OnvoTheme.colors.border
    Box(
        modifier
            .height(50.dp)
            .background(androidx.compose.ui.graphics.Color.Transparent, borderShape)
            .border(width = 1.dp, color = borderColor, shape = borderShape),
        contentAlignment = Alignment.Center,
    ) {
        BasicTextField(
            value = code,
            onValueChange = onCodeChange,
            singleLine = true,
            textStyle =
                TextStyle(
                    color = textColor,
                    fontSize = 20.sp,
                    letterSpacing = 5.sp,
                    textAlign = TextAlign.Center,
                ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
            cursorBrush = SolidColor(textColor),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(PaddingValues(horizontal = 12.dp)),
        )
    }
}
