package me.onvo.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.onvo.ui.theme.OnvoTheme

/**
 * Shared "Coming Soon!" empty/placeholder state.
 *
 * RN parity (`loaders/CommingSoon.jsx`): a vertically + horizontally centered
 * column with a 30sp `mainColor` "Coming Soon!" headline and a 16sp `mainColor`
 * description beneath it at 50% opacity, 20dp gap, `textAlign:center`, wrapped in
 * a `paddingHorizontal:50` container that fills its parent.
 *
 * Used wherever a feature is intentionally deferred-in-both apps (e.g. the
 * Profile Collections / Posts tabs — `components/profile/ProfileBody.jsx:135-148`).
 */
@Composable
fun ComingSoon(
    description: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 50.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.material3.Text(
            "Coming Soon!",
            fontSize = 30.sp,
            color = OnvoTheme.colors.onSurface,
        )
        androidx.compose.material3.Text(
            description,
            fontSize = 16.sp,
            color = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp),
        )
    }
}
