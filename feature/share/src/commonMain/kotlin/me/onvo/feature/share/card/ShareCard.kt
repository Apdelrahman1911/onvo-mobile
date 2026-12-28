package me.onvo.feature.share.card

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt

/** Every card is drawn on 360 by 640 points. Three times this is a story of 1080 by 1920. */
private const val WIDTH = 360
private const val HEIGHT = 640
internal const val CARD_ASPECT = WIDTH.toFloat() / HEIGHT
private const val EXPORT_SCALE = 3f

/** Takes the picture of the card that is on screen. */
@Stable
internal class CardCamera(
    internal val layer: GraphicsLayer,
) {
    /** 1080 by 1920. */
    suspend fun picture(): ImageBitmap = layer.toImageBitmap()
}

@Composable
internal fun rememberCardCamera(): CardCamera {
    val layer = rememberGraphicsLayer()
    return remember(layer) { CardCamera(layer) }
}

/**
 * One card, independent of the theme and the text size of the phone.
 *
 * With a [camera] it is laid out in the size of the export and only shown smaller, so that the
 * picture is as sharp as the photos in it.
 */
@Composable
internal fun ShareCard(
    template: ShareCardTemplate,
    data: ShareCardData,
    modifier: Modifier = Modifier,
    camera: CardCamera? = null,
) {
    BoxWithConstraints(modifier.aspectRatio(CARD_ASPECT).clipToBounds(), Alignment.TopStart) {
        val width = constraints.maxWidth
        val points = if (camera == null) width / WIDTH.toFloat() else EXPORT_SCALE
        CompositionLocalProvider(
            LocalDensity provides Density(points, fontScale = 1f),
            LocalLayoutDirection provides if (data.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
        ) {
            Box(Modifier.shownAs(width, points).let { if (camera == null) it else it.seenBy(camera) }, propagateMinConstraints = true) {
                Look(template, data)
            }
        }
    }
}

/** Measures the card with its own points and scales it to [width] pixels. */
private fun Modifier.shownAs(
    width: Int,
    points: Float,
): Modifier = layout { card, _ ->
    val size = IntSize((WIDTH * points).roundToInt(), (HEIGHT * points).roundToInt())
    val inside = card.measure(Constraints.fixed(size.width, size.height))
    val scale = width.toFloat() / size.width
    layout(width, (size.height * scale).roundToInt()) {
        inside.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

private fun Modifier.seenBy(camera: CardCamera): Modifier = drawWithContent {
    camera.layer.record(size = IntSize(size.width.roundToInt(), size.height.roundToInt())) { this@drawWithContent.drawContent() }
    drawLayer(camera.layer)
}

@Composable
private fun Look(
    template: ShareCardTemplate,
    data: ShareCardData,
) = when (template) {
    ShareCardTemplate.Cinema -> CinemaCard(data)
    ShareCardTemplate.Aura -> AuraCard(data)
    ShareCardTemplate.Holo -> HoloCard(data)
    ShareCardTemplate.Lock -> LockCard(data)
    ShareCardTemplate.Magazine -> MagazineCard(data)
    ShareCardTemplate.Glass -> GlassCard(data)
    ShareCardTemplate.Arcade -> ArcadeCard(data)
    ShareCardTemplate.Receipt -> ReceiptCard(data)
    ShareCardTemplate.Cartridge -> CartridgeCard(data)
    ShareCardTemplate.Pass -> PassCard(data)
    ShareCardTemplate.Neon -> NeonCard(data)
    ShareCardTemplate.Chat -> ChatCard(data)
    ShareCardTemplate.Comic -> ComicCard(data)
    ShareCardTemplate.Sticker -> StickerCard(data)
    ShareCardTemplate.Duotone -> DuotoneCard(data)
    ShareCardTemplate.Popup -> PopupCard(data)
    ShareCardTemplate.Board -> BoardCard(data)
    ShareCardTemplate.Night -> NightCard(data)
    ShareCardTemplate.Paper -> PaperCard(data)
    ShareCardTemplate.Album -> AlbumCard(data)
    ShareCardTemplate.Print -> PrintCard(data)
    ShareCardTemplate.Lemon -> LemonCard(data)
}
