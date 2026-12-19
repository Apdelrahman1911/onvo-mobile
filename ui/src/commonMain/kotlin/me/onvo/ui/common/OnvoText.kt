package me.onvo.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/** Uses the app's selected language/direction, including its system-language choice. */
@Composable
fun onvoText(english: String, arabic: String): String =
    if (LocalLayoutDirection.current == LayoutDirection.Rtl) arabic else english
