package me.onvo.ui.feature.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Keep the original bottom-aligned login layout, with scroll room when the IME opens. */
@Composable
internal fun AuthForm(modifier: Modifier = Modifier, verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
        val available = maxHeight
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = available),
            verticalArrangement = verticalArrangement, content = content)
    }
}
