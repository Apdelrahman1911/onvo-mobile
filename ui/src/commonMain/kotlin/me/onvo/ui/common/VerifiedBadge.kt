package me.onvo.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nativra.cupertino.icons.CupertinoIcon
import io.github.nativra.cupertino.icons.CupertinoIcons
import me.onvo.ui.theme.OnvoColor

/**
 * Solid scalloped verified seal matching iOS `Image(systemName: "checkmark.seal.fill")`.
 */
@Composable
fun VerifiedBadge(
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
    decorative: Boolean = false,
    color: Color = OnvoColor.verified,
) {
    CupertinoIcon(
        iconCode = CupertinoIcons.checkmarkSealFill,
        size = size,
        tint = color,
        contentDescription = if (decorative) null else tr("premium.feature.verified"),
        modifier = modifier,
    )
}
