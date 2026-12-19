package me.onvo.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

@Immutable
data class OnvoShapes(
    val none: Shape = RoundedCornerShape(0.dp),
    val small: Shape = RoundedCornerShape(8.dp),
    val medium: Shape = RoundedCornerShape(12.dp),
    val large: Shape = RoundedCornerShape(16.dp),
    val extraLarge: Shape = RoundedCornerShape(24.dp),
    val round: Shape = CircleShape,
    val bottomSheet: Shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    val card: Shape = RoundedCornerShape(16.dp),
    val chip: Shape = RoundedCornerShape(20.dp),
    val input: Shape = RoundedCornerShape(12.dp),
)

val LocalOnvoShapes = staticCompositionLocalOf { OnvoShapes() }
