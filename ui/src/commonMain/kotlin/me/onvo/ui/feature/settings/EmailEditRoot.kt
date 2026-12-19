package me.onvo.ui.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
import me.onvo.core.result.AppResult
import me.onvo.domain.repository.UserRepository
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.koinInject

/**
 * RN parity — `components/settings/EditModal.jsx` opened with `{ modal: 'PhoneMail', type: 'email' }`.
 * Single text field + "Change" button. Posts `/v2/settings/update_email` with `{ email }`.
 */
@Composable
fun EmailEditRoot(
    onBack: () -> Unit,
    user: UserRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // rememberSaveable so the in-progress edit survives process death / config change (compose-ui-ux:
    // preserving user input is non-negotiable).
    var email by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val trimmedEmail = email.trim()
    // Inline, layout-stable validation (compose-ui-ux): a minimal well-formedness check; the
    // supportingText slot is always present so the field doesn't jump as the error toggles.
    val emailValid = trimmedEmail.contains("@") && trimmedEmail.substringAfterLast("@").contains(".")

    Box(Modifier.fillMaxSize()) {
        SubScreenScaffold(title = "Edit email", onBack = onBack) {
            Text(
                "Please enter your correct email",
                color = OnvoTheme.colors.onSurfaceVariant,
            )
            // RN parity (`components/settings/EditModal.jsx` `EditInput`): a pill input, not a Material
            // floating-label field. Reuses the login screen's LoginPillInput primitive.
            me.onvo.ui.feature.auth.LoginPillInput(
                value = email,
                onValueChange = { email = it },
                placeholder = "New email",
                leadingIcon = null,
                enabled = !loading,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = emailValid && !loading,
                onClick = {
                    loading = true
                    scope.launch {
                        val msg =
                            when (user.updateEmail(email.trim())) {
                                is AppResult.Success -> "Your email has been updated successfully"
                                is AppResult.Failure -> "Couldn't update email"
                            }
                        loading = false
                        snackbarHostState.showSnackbar(msg)
                    }
                },
            ) { Text(if (loading) "Saving…" else "Change") }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(OnvoTheme.spacing.lg),
        )
    }
}
