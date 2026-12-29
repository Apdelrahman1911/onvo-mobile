package me.onvo.design.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import platform.Foundation.NSLock
import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIAccessibilityIsReduceTransparencyEnabled
import platform.UIKit.UIAccessibilityReduceTransparencyStatusDidChangeNotification

private object IosGlassAccessibility {
    private val _quality = MutableStateFlow(current())
    val quality: StateFlow<GlassQuality> = _quality.asStateFlow()

    init {
        NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIAccessibilityReduceTransparencyStatusDidChangeNotification,
            `object` = null,
            queue = null,
        ) { _ ->
            _quality.value = current()
        }
    }

    private fun current(): GlassQuality =
        if (UIAccessibilityIsReduceTransparencyEnabled()) GlassQuality.Solid else GlassQuality.Lens
}

@Composable
internal actual fun systemGlassQuality(): GlassQuality {
    val quality by IosGlassAccessibility.quality.collectAsState()
    return quality
}

internal actual fun DrawScope.canDrawEffects(): Boolean = true

internal actual val supportsDropShadow: Boolean = true

internal actual val layersAreCopies: Boolean = true

private val lens by lazy { RuntimeEffect.makeForShader(GLASS_SHADER) }

private data class IosGlassCacheKey(
    val quality: GlassQuality,
    val widthPx: Int,
    val heightPx: Int,
    val marginPx: Int,
    val r0: Int,
    val r1: Int,
    val r2: Int,
    val r3: Int,
    val blurDeci: Int,
    val bandDeci: Int,
    val bendDeci: Int,
    val dispersionMilli: Int,
    val tone: GlassTone,
)

private object IosGlassEffectCache {
    private const val MAX_ENTRIES = 16
    private val lock = NSLock()
    private val effects = LinkedHashMap<IosGlassCacheKey, RenderEffect>(MAX_ENTRIES + 2)
    private val blurs = LinkedHashMap<Int, ImageFilter>(8)

    fun blur(sigma: Float): ImageFilter {
        val bucket = (sigma * 10f).roundToInt()
        lock.lock()
        try {
            blurs[bucket]?.let { return it }
            val created = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
            if (blurs.size >= 8) {
                blurs.keys.firstOrNull()?.let { blurs.remove(it) }
            }
            blurs[bucket] = created
            return created
        } finally {
            lock.unlock()
        }
    }

    fun getOrPut(
        key: IosGlassCacheKey,
        create: () -> RenderEffect,
    ): RenderEffect {
        lock.lock()
        try {
            effects[key]?.let { existing ->
                effects.remove(key)
                effects[key] = existing
                return existing
            }
            val created = create()
            if (effects.size >= MAX_ENTRIES) {
                effects.keys.firstOrNull()?.let { effects.remove(it) }
            }
            effects[key] = created
            return created
        } finally {
            lock.unlock()
        }
    }
}

internal actual fun createGlassEffect(
    quality: GlassQuality,
    spec: GlassEffectSpec,
): RenderEffect? {
    if (quality == GlassQuality.Solid) return null
    val key =
        IosGlassCacheKey(
            quality = quality,
            widthPx = spec.width.roundToInt(),
            heightPx = spec.height.roundToInt(),
            marginPx = spec.margin.roundToInt(),
            r0 = (spec.radii.getOrElse(0) { 0f } * 4f).roundToInt(),
            r1 = (spec.radii.getOrElse(1) { 0f } * 4f).roundToInt(),
            r2 = (spec.radii.getOrElse(2) { 0f } * 4f).roundToInt(),
            r3 = (spec.radii.getOrElse(3) { 0f } * 4f).roundToInt(),
            blurDeci = (spec.blur * 10f).roundToInt(),
            bandDeci = (spec.band * 10f).roundToInt(),
            bendDeci = (spec.bend * 10f).roundToInt(),
            dispersionMilli = (spec.dispersion * 1000f).roundToInt(),
            tone = spec.tone,
        )
    return IosGlassEffectCache.getOrPut(key) {
        val sigma = spec.blur * 0.57735f + 0.5f
        val blurred = IosGlassEffectCache.blur(sigma)
        if (quality == GlassQuality.Blur) {
            val matrix = spec.tone.matrix().also { for (row in 0..3) it[row * 5 + 4] /= 255f }
            ImageFilter.makeColorFilter(ColorFilter.makeMatrix(ColorMatrix(matrix)), blurred, null).asComposeRenderEffect()
        } else {
            val builder = RuntimeShaderBuilder(lens)
            spec.uniforms { name, values ->
                when (values.size) {
                    1 -> builder.uniform(name, values[0])
                    2 -> builder.uniform(name, values[0], values[1])
                    else -> builder.uniform(name, values[0], values[1], values[2], values[3])
                }
            }
            ImageFilter.makeRuntimeShader(builder, arrayOf("content"), arrayOf(blurred)).asComposeRenderEffect()
        }
    }
}
