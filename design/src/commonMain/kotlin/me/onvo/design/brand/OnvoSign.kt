package me.onvo.design.brand

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import me.onvo.design.theme.OnvoTheme

private const val SIGN_PATH =
    "M11 36H20L36.8 59.8L50.65 38.5A20 20 0 1 1 51.5 61.9L56.8 56.6A12.6 12.6 0 1 0 56.8 42.6L39.5 69H34ZM32 30H40V38H32Z"

private val parsedSign: Path by lazy {
    PathParser().parsePathString(SIGN_PATH).toPath().apply { fillType = PathFillType.EvenOdd }
}

/** The sign of ONVO as a vector mark, on its 81 by 42 canvas. Reads the same in RTL and LTR. */
@Composable
fun OnvoSign(
    modifier: Modifier = Modifier,
    color: Color = OnvoTheme.colors.text,
) {
    Canvas(modifier.aspectRatio(81f / 42f)) {
        val factor = size.width / 81f
        scale(factor, factor, pivot = Offset.Zero) {
            translate(-8.75f, -29f) {
                drawPath(parsedSign, color)
            }
        }
    }
}
