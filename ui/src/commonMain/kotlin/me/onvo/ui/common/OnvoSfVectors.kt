package me.onvo.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Exact SF Symbol geometric vectors used where Material Icons diverge visually from
 * Apple SF Symbols (`cpu`, `chart.line.uptrend.xyaxis`, `film`, `sportscourt`, `safari`).
 */
internal object OnvoSfVectors {
    private val strokeBrush = SolidColor(Color.Black)

    /** SF Symbol `cpu`: microchip square with inner die and 3 pins per side. */
    val Cpu: ImageVector by lazy {
        ImageVector.Builder(
            name = "SfCpu",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            listOf(
                // Outer chip body
                "M7 5 H17 A2 2 0 0 1 19 7 V17 A2 2 0 0 1 17 19 H7 A2 2 0 0 1 5 17 V7 A2 2 0 0 1 7 5 Z",
                // Inner silicon core
                "M9.5 9.5 H14.5 V14.5 H9.5 Z",
                // Top pins
                "M9 2.5 V5",
                "M12 2.5 V5",
                "M15 2.5 V5",
                // Bottom pins
                "M9 19 V21.5",
                "M12 19 V21.5",
                "M15 19 V21.5",
                // Left pins
                "M2.5 9 H5",
                "M2.5 12 H5",
                "M2.5 15 H5",
                // Right pins
                "M19 9 H21.5",
                "M19 12 H21.5",
                "M19 15 H21.5",
            ).forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    fill = null,
                    stroke = strokeBrush,
                    strokeLineWidth = 1.75f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }

    /** SF Symbol `chart.line.uptrend.xyaxis`: L-shaped X/Y axes + ascending line graph. */
    val ChartLineUptrend: ImageVector by lazy {
        ImageVector.Builder(
            name = "SfChartLineUptrend",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            listOf(
                // Y and X axes
                "M3.5 4.5 V19.5 H20.5",
                // Ascending trend polyline
                "M6.5 15.5 L10.5 11.5 L13.5 14 L19.5 7.5",
                // Arrowhead at peak
                "M16.2 7.5 H19.5 V10.8",
            ).forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    fill = null,
                    stroke = strokeBrush,
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }

    /** SF Symbol `film`: filmstrip rectangle with left/right sprocket columns and center divider. */
    val Film: ImageVector by lazy {
        ImageVector.Builder(
            name = "SfFilm",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            listOf(
                // Outer film frame
                "M4.5 4.5 H19.5 A1.8 1.8 0 0 1 21.3 6.3 V17.7 A1.8 1.8 0 0 1 19.5 19.5 H4.5 A1.8 1.8 0 0 1 2.7 17.7 V6.3 A1.8 1.8 0 0 1 4.5 4.5 Z",
                // Sprocket rail dividers
                "M7 4.5 V19.5",
                "M17 4.5 V19.5",
                // Center frame split
                "M7 12 H17",
                // Left sprockets
                "M2.7 8.5 H7",
                "M2.7 12 H7",
                "M2.7 15.5 H7",
                // Right sprockets
                "M17 8.5 H21.3",
                "M17 12 H21.3",
                "M17 15.5 H21.3",
            ).forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    fill = null,
                    stroke = strokeBrush,
                    strokeLineWidth = 1.75f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }

    /** SF Symbol `sportscourt`: rectangular pitch with center line, center circle, and goal boxes. */
    val Sportscourt: ImageVector by lazy {
        ImageVector.Builder(
            name = "SfSportscourt",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            listOf(
                // Outer court boundary
                "M3.5 5.5 H20.5 A1.5 1.5 0 0 1 22 7 V17 A1.5 1.5 0 0 1 20.5 18.5 H3.5 A1.5 1.5 0 0 1 2 17 V7 A1.5 1.5 0 0 1 3.5 5.5 Z",
                // Midfield line
                "M12 5.5 V18.5",
                // Center circle
                "M12 9.2 A2.8 2.8 0 1 0 12 14.8 A2.8 2.8 0 1 0 12 9.2 Z",
                // Left penalty box
                "M2 9 H5.5 V15 H2",
                // Right penalty box
                "M22 9 H18.5 V15 H22",
            ).forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    fill = null,
                    stroke = strokeBrush,
                    strokeLineWidth = 1.75f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }

    /** SF Symbol `safari`: circular compass bezel with diagonal diamond needle. */
    val SafariCompass: ImageVector by lazy {
        ImageVector.Builder(
            name = "SfSafariCompass",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            listOf(
                // Outer compass ring
                "M12 2.5 A9.5 9.5 0 1 0 12 21.5 A9.5 9.5 0 1 0 12 2.5 Z",
                // Tilted compass diamond needle (NE to SW)
                "M16.2 7.8 L13.8 13.8 L7.8 16.2 L10.2 10.2 Z",
            ).forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    fill = null,
                    stroke = strokeBrush,
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }

    /** SF Symbol `slider.horizontal.3`: 3 horizontal slider tracks with circular thumb knobs. */
    val SliderHorizontal3: ImageVector by lazy {
        ImageVector.Builder(
            name = "SfSliderHorizontal3",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            listOf(
                // Top track + right knob
                "M3.5 6.5 H13",
                "M18 6.5 H20.5",
                "M15.5 4.2 A2.3 2.3 0 1 0 15.5 8.8 A2.3 2.3 0 1 0 15.5 4.2 Z",
                // Middle track + left knob
                "M3.5 12 H6",
                "M11 12 H20.5",
                "M8.5 9.7 A2.3 2.3 0 1 0 8.5 14.3 A2.3 2.3 0 1 0 8.5 9.7 Z",
                // Bottom track + right-center knob
                "M3.5 17.5 H12",
                "M17 17.5 H20.5",
                "M14.5 15.2 A2.3 2.3 0 1 0 14.5 19.8 A2.3 2.3 0 1 0 14.5 15.2 Z",
            ).forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    fill = null,
                    stroke = strokeBrush,
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }

    /** SF Symbol `key` (vertical): circular bow at top, straight shaft down, two teeth on right. */
    val KeyVertical: ImageVector by lazy {
        ImageVector.Builder(
            name = "SfKeyVertical",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            listOf(
                // Circular key bow at top
                "M12 3 A4.5 4.5 0 1 0 12 12 A4.5 4.5 0 1 0 12 3 Z",
                // Vertical shaft
                "M12 12 V21",
                // Bottom tooth
                "M12 19.5 H15.8",
                // Upper tooth
                "M12 16 H14.8",
            ).forEach { path ->
                addPath(
                    pathData = addPathNodes(path),
                    fill = null,
                    stroke = strokeBrush,
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }
}
