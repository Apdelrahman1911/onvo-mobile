package me.onvo.presentation.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import me.onvo.core.dispatcher.DispatcherProvider

/**
 * MVI contract for the Settings root list.
 *
 * RN parity (`screens/Settings/Main.jsx`): the root surface is *purely a
 * navigation menu*. RN has no theme picker (the app is dark-only) and no
 * inline logout (logout lives in the drawer per `components/global/leftMenu.jsx:40-64`).
 * Both were stripped from the KMP contract as part of task #135 to keep the
 * surface honest.
 *
 * [DispatcherProvider] is retained on the constructor so future asynchronous
 * intents (e.g. timeline preferences when #129 lands) can dispatch off the
 * main thread without re-shaping the dependency graph.
 */
interface SettingsContract {
    data object State

    sealed interface Intent {
        data object ProfileClicked : Intent

        data object AccountClicked : Intent

        data object SafetyClicked : Intent

        data object InboxRulesClicked : Intent

        data object NotificationPrefsClicked : Intent
    }

    sealed interface Effect {
        data object NavigateToProfileEdit : Effect

        data object NavigateToAccount : Effect

        data object NavigateToSafety : Effect

        data object NavigateToInboxRules : Effect

        data object NavigateToNotificationPrefs : Effect
    }
}

class SettingsViewModel(
    @Suppress("unused") private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _effect = Channel<SettingsContract.Effect>(Channel.BUFFERED)
    val effect: Flow<SettingsContract.Effect> = _effect.receiveAsFlow()

    fun onIntent(intent: SettingsContract.Intent) {
        when (intent) {
            SettingsContract.Intent.ProfileClicked -> sendEffect(SettingsContract.Effect.NavigateToProfileEdit)
            SettingsContract.Intent.AccountClicked -> sendEffect(SettingsContract.Effect.NavigateToAccount)
            SettingsContract.Intent.SafetyClicked -> sendEffect(SettingsContract.Effect.NavigateToSafety)
            SettingsContract.Intent.InboxRulesClicked -> sendEffect(SettingsContract.Effect.NavigateToInboxRules)
            SettingsContract.Intent.NotificationPrefsClicked -> sendEffect(SettingsContract.Effect.NavigateToNotificationPrefs)
        }
    }

    private fun sendEffect(e: SettingsContract.Effect) {
        viewModelScope.launch { _effect.send(e) }
    }
}
