package me.onvo.ui.common

import me.onvo.core.ui.UiText

/**
 * Resolves [UiText] to a [String]. NON-composable so it's callable from coroutine
 * callbacks (e.g., inside an `ObserveAsEvents` handler before calling `showSnackbar`).
 *
 * For the scaffolding phase, Resource entries return a humanized version of the key
 * itself (e.g. `login_button_label` → "login button label"). Full Compose Resources
 * wiring happens once strings.xml is populated.
 */
fun UiText.resolve(): String = when (this) {
    is UiText.DynamicString -> value
    is UiText.Resource -> {
        val base = messages[resourceKey] ?: "Something went wrong. Please try again."
        if (args.isEmpty()) base else args.joinToString(prefix = "$base (", postfix = ")")
    }
}

private val messages = mapOf(
    "error_invalid_credentials" to "Check your username and password, then try again.",
    "error_account_locked" to "This account is currently unavailable.",
    "error_session_expired" to "Please sign in again.",
    "error_no_connection" to "Couldn't connect. Check your connection and try again.",
    "error_timeout" to "The request took too long. Please try again.",
    "error_server" to "The server couldn't complete this request. Please try again.",
    "error_generic" to "Something went wrong. Please try again.",
    "error_user_not_found" to "Couldn't load this profile. Please try again.",
    "error_send_failed" to "Couldn't send. Your draft is still here—try again.",
    "error_report_failed" to "Couldn't submit this report. Please try again.",
    "error_signup_failed" to "Couldn't create the account. Check your details and try again.",
    "error_reset_failed" to "Couldn't reset the password. Check the code and try again.",
)
