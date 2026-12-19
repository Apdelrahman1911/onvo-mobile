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
 * RN parity — `components/settings/EditModal.jsx` opened with `{ modal: 'PhoneMail', type: 'phone' }`.
 * Single text field + "Change" button. Posts `/v2/settings/update_phone` with `{ phone }`.
 */
@Composable
fun PhoneEditRoot(
    onBack: () -> Unit,
    user: UserRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // rememberSaveable so the in-progress edit survives process death / config change (compose-ui-ux).
    var phone by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val digitCount = phone.count { it.isDigit() }
    // Inline, layout-stable validation: require a plausible number of digits before enabling submit.
    val phoneValid = digitCount in 7..15

    Box(Modifier.fillMaxSize()) {
        SubScreenScaffold(title = "Edit phone", onBack = onBack) {
            Text(
                "Please enter your correct phone",
                color = OnvoTheme.colors.onSurfaceVariant,
            )
            // RN parity (`components/settings/EditModal.jsx` `EditInput`): a pill input, not a Material
            // floating-label field. Reuses the login screen's LoginPillInput primitive.
            me.onvo.ui.feature.auth.LoginPillInput(
                value = phone,
                onValueChange = { phone = it },
                placeholder = "New phone",
                leadingIcon = null,
                enabled = !loading,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = phoneValid && !loading,
                onClick = {
                    loading = true
                    scope.launch {
                        val msg =
                            when (user.updatePhone(phone.trim())) {
                                is AppResult.Success -> "Your phone has been updated successfully"
                                is AppResult.Failure -> "Couldn't update phone"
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
