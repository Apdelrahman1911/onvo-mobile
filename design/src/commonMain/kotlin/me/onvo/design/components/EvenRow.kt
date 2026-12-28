package me.onvo.design.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt
import me.onvo.design.theme.OnvoSpacing

/**
 * Buttons in equal parts next to each other, or stacked vertically as soon as one of them would
 * shrink past 0.86 of its natural width.
 */
@Composable
fun EvenRow(
    modifier: Modifier = Modifier,
    spacing: Dp = OnvoSpacing.md,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        if (measurables.isEmpty()) return@Layout layout(0, 0) {}
        val gap = spacing.roundToPx()
        val count = measurables.size
        val maxWidth = constraints.maxWidth
        val idealWidths = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val widest = idealWidths.maxOrNull() ?: 0
        val part = ((maxWidth - gap * (count - 1)) / count).coerceAtLeast(0)
        val fitsInRow = widest * 0.86f <= part + 0.5f

        if (fitsInRow) {
            val childConstraints = constraints.copy(minWidth = part, maxWidth = part, minHeight = 0)
            val placeables = measurables.map { it.measure(childConstraints) }
            val height = placeables.maxOfOrNull { it.height } ?: 0
            layout(maxWidth, height) {
                var x = 0
                for (placeable in placeables) {
                    placeable.placeRelative(x, (height - placeable.height) / 2)
                    x += part + gap
                }
            }
        } else {
            val childConstraints = constraints.copy(minWidth = maxWidth, maxWidth = maxWidth, minHeight = 0)
            val placeables = measurables.map { it.measure(childConstraints) }
            val height = placeables.sumOf { it.height } + gap * (count - 1)
            layout(maxWidth, height) {
                var y = 0
                for (placeable in placeables) {
                    placeable.placeRelative(0, y)
                    y += placeable.height + gap
                }
            }
        }
    }
}
