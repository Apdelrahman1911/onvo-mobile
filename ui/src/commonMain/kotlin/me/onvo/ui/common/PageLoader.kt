package me.onvo.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.onvo.ui.theme.OnvoTheme

/** RN `loaders/PageLoager.jsx` equivalent — centred spinner in brand colour. */
@Composable
fun PageLoader(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(OnvoTheme.colors.background),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(36.dp),
            // RN parity (`modals/Login.jsx:158`, RN loaders): ActivityIndicator uses
            // `colors.mainColor` (white), not the brand purple.
            color = OnvoTheme.colors.onSurface,
            strokeWidth = 3.dp,
        )
    }
}
