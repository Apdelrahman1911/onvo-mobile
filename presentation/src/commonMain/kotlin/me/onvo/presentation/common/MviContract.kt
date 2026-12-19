package me.onvo.presentation.common

/**
 * Per SPEC.md §3 — every screen follows the State/Intent/Effect contract.
 * This file is documentation only; actual contracts are sealed interfaces per feature.
 */
interface MviContract<State, Intent, Effect> {
    interface ScreenContract<State, Intent, Effect> {
        val state: kotlinx.coroutines.flow.StateFlow<State>
        val effect: kotlinx.coroutines.flow.Flow<Effect>

        fun onIntent(intent: Intent)
    }
}
