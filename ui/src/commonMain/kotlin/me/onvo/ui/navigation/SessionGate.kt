package me.onvo.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import me.onvo.domain.feature.auth.AuthState

/** Read the current session on the first frame, even before lifecycle collection starts. */
@Composable
fun SessionGate(
    state: StateFlow<AuthState>,
    signedOut: @Composable () -> Unit,
    restoring: @Composable (failed: Boolean) -> Unit,
    signedIn: @Composable (AuthState.Authenticated) -> Unit,
) {
    val current by state.collectAsStateWithLifecycle()
    when (val session = current) {
        AuthState.Anonymous -> signedOut()
        AuthState.Refreshing -> restoring(false)
        AuthState.RestoreFailed -> restoring(true)
        is AuthState.Authenticated -> signedIn(session)
    }
}
