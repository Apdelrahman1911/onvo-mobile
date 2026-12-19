package me.onvo.core.dispatcher

import kotlinx.coroutines.CoroutineScope

/**
 * Application-lifetime coroutine scope for operations that MUST survive UI navigation —
 * e.g. destructive account mutations (delete account, change password) and media uploads
 * (story/drawing) launched from modal screens.
 *
 * Wrapping the [CoroutineScope] in a class lets it be injected by type from `:ui` composables
 * (which cannot see a bare `CoroutineScope` qualifier defined in `:composeApp`). It is NOT tied
 * to a composition or a ViewModel, so dismissing the screen does not cancel the in-flight work.
 *
 * This is a targeted fix for the repository-direct-in-composable pattern; the long-term fix is
 * to run these mutations in a real ViewModel's `viewModelScope` (see the MVI-lift refactor).
 */
class AppCoroutineScope(
    val scope: CoroutineScope,
)
