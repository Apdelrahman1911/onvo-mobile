package me.onvo.design.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import me.onvo.core.text.AppLocale
import me.onvo.core.text.Strings
import me.onvo.design.theme.OnvoTheme

/**
 * Words as large as a poster, in lines that stand close to each other. Automatically scales down
 * from [size] until the longest line fits the available width cleanly.
 */
@Composable
fun PosterWords(
    lines: List<String>,
    size: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = OnvoTheme.colors.text,
) {
    val isLatin = AppLocale.hasOnvoLetters(Strings.language.value)
    val baseSize = if (isLatin) size.value else size.value * 0.84f
    val displayType = OnvoTheme.type.display
    val family = displayType.fontFamily
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(modifier.semantics { heading() }) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val chosen =
            remember(lines, baseSize, maxWidthPx, displayType, isLatin) {
                val scales = listOf(1f, 0.92f, 0.84f, 0.76f, 0.68f, 0.6f, 0.52f, 0.44f)
                scales.firstOrNull { scale ->
                    val candidate = baseSize * scale
                    val style =
                        displayType.copy(
                            fontFamily = family,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = candidate.sp,
                            letterSpacing = if (isLatin) (-candidate * 0.042f).sp else 0.sp,
                        )
                    lines.all { line -> measurer.measure(line, style = style, maxLines = 1).size.width <= maxWidthPx + 2f }
                } ?: 0.44f
            }
        val finalSize = baseSize * chosen
        val style =
            displayType.copy(
                fontFamily = family,
                fontWeight = FontWeight.SemiBold,
                fontSize = finalSize.sp,
                lineHeight = (finalSize * if (isLatin) 0.96f else 1.18f).sp,
                letterSpacing = if (isLatin) (-finalSize * 0.042f).sp else 0.sp,
            )
        Column {
            for (line in lines) {
                Text(line, style = style, color = color, maxLines = 1, softWrap = false)
            }
        }
    }
}
