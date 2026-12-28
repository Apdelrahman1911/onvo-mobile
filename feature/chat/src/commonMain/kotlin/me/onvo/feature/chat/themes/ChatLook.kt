package me.onvo.feature.chat.themes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import me.onvo.design.theme.OnvoColors
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.chats.ChatSkin

enum class ChatPattern { Signs, Waves, Sparks, Petals, Leaves, Ridges, Stars, Facets, Cherries, Pixels, Flow }

/** Every color of a conversation and the background pattern drawn behind it. */
@Immutable
data class ChatLook(
    val mine: List<Color>,
    val onMine: Color,
    val onMineSecondary: Color,
    val theirs: Color,
    val accent: Color,
    val quiet: Color,
    val ground: Color,
    val ink: List<Color> = emptyList(),
    val pattern: ChatPattern? = null,
) {
    val mineBrush: Brush
        get() = if (mine.size <= 1) Brush.verticalGradient(listOf(mine.first(), mine.first())) else Brush.verticalGradient(mine)

    companion object {
        @Composable
        fun of(skin: ChatSkin?): ChatLook {
            val colors = OnvoTheme.colors
            if (skin == null) {
                return ChatLook(
                    mine = listOf(colors.action),
                    onMine = colors.onAction,
                    onMineSecondary = colors.onActionSecondary,
                    theirs = colors.bubble,
                    accent = colors.accent,
                    quiet = colors.textTertiary,
                    ground = colors.canvas,
                )
            }
            val dark = colors.isDark
            fun pick(light: Long, darkHex: Long) = Color(if (dark) darkHex else light)
            fun tone(light: Long, la: Float, darkHex: Long, da: Float) =
                if (dark) Color(darkHex).copy(alpha = da) else Color(light).copy(alpha = la)

            return when (skin) {
                ChatSkin.Mono ->
                    ChatLook(
                        mine = listOf(pick(0xFF161616, 0xFFFFFFFF)),
                        onMine = pick(0xFFFFFFFF, 0xFF111111),
                        onMineSecondary = pick(0xFFFFFFFF, 0xFF111111).copy(alpha = 0.76f),
                        theirs = pick(0xFFEFEFEF, 0xFF1E1E1E),
                        accent = pick(0xFF161616, 0xFFFFFFFF),
                        quiet = colors.textSecondary,
                        ground = pick(0xFFFFFFFF, 0xFF000000),
                    )
                ChatSkin.Lemon ->
                    ChatLook(
                        mine = listOf(OnvoColors.Lemon),
                        onMine = colors.onAction,
                        onMineSecondary = colors.onAction.copy(alpha = 0.76f),
                        theirs = pick(0xFFFFFFFF, 0xFF1E1E1E),
                        accent = colors.accent,
                        quiet = colors.textSecondary,
                        ground = pick(0xFFF4FAE1, 0xFF0A0A0A),
                        ink = listOf(tone(0xFF7D9A2E, 0.34f, 0xFFFFFFFF, 0.11f)),
                        pattern = ChatPattern.Signs,
                    )
                ChatSkin.Tide ->
                    ChatLook(
                        mine = listOf(Color(0xFF2374CC), Color(0xFF0F5AAB)),
                        onMine = Color.White,
                        onMineSecondary = Color.White.copy(alpha = 0.76f),
                        theirs = pick(0xFFFFFFFF, 0xFF17273A),
                        accent = pick(0xFF0F5AAB, 0xFF8CC4FF),
                        quiet = colors.textSecondary,
                        ground = pick(0xFFE3EEF7, 0xFF0A131D),
                        ink = listOf(tone(0xFF2F77B5, 0.22f, 0xFF8CC4FF, 0.12f)),
                        pattern = ChatPattern.Waves,
                    )
                ChatSkin.Ember ->
                    ChatLook(
                        mine = listOf(Color(0xFFCF4519), Color(0xFFAB2B0E)),
                        onMine = Color.White,
                        onMineSecondary = Color.White.copy(alpha = 0.76f),
                        theirs = pick(0xFFFFFFFF, 0xFF2B1A13),
                        accent = pick(0xFFAB2B0E, 0xFFFF9A6B),
                        quiet = colors.textSecondary,
                        ground = pick(0xFFFBEBE1, 0xFF160C08),
                        ink = listOf(tone(0xFFC8481F, 0.42f, 0xFFFF9A6B, 0.34f)),
                        pattern = ChatPattern.Sparks,
                    )
                ChatSkin.Orchid ->
                    ChatLook(
                        mine = listOf(Color(0xFF9A44C0), Color(0xFF7429A0)),
                        onMine = Color.White,
                        onMineSecondary = Color.White.copy(alpha = 0.76f),
                        theirs = pick(0xFFFFFFFF, 0xFF281A2E),
                        accent = pick(0xFF7429A0, 0xFFD9A1F2),
                        quiet = colors.textSecondary,
                        ground = pick(0xFFF5EAF8, 0xFF140B18),
                        ink = listOf(tone(0xFF8B3DB0, 0.18f, 0xFFD9A1F2, 0.12f)),
                        pattern = ChatPattern.Petals,
                    )
                ChatSkin.Moss ->
                    ChatLook(
                        mine = listOf(Color(0xFF5B7532), Color(0xFF435C1F)),
                        onMine = Color.White,
                        onMineSecondary = Color.White.copy(alpha = 0.76f),
                        theirs = pick(0xFFFFFFFF, 0xFF23251C),
                        accent = pick(0xFF435C1F, 0xFFCDD9A6),
                        quiet = colors.textSecondary,
                        ground = pick(0xFFEDF0E2, 0xFF10110C),
                        ink = listOf(tone(0xFF5B7430, 0.28f, 0xFFD5DDBB, 0.12f)),
                        pattern = ChatPattern.Leaves,
                    )
                ChatSkin.Dune ->
                    ChatLook(
                        mine = listOf(Color(0xFF946021), Color(0xFF754612)),
                        onMine = Color.White,
                        onMineSecondary = Color.White.copy(alpha = 0.76f),
                        theirs = pick(0xFFFFFDF9, 0xFF2A2115),
                        accent = pick(0xFF754612, 0xFFE9C48C),
                        quiet = colors.textSecondary,
                        ground = pick(0xFFF7ECD9, 0xFF15100A),
                        ink = listOf(tone(0xFFA5722F, 0.32f, 0xFFE9C48C, 0.16f)),
                        pattern = ChatPattern.Ridges,
                    )
                ChatSkin.Midnight ->
                    ChatLook(
                        mine = listOf(Color(0xFF555CDC), Color(0xFF353BB0)),
                        onMine = Color.White,
                        onMineSecondary = Color.White.copy(alpha = 0.76f),
                        theirs = pick(0xFFFFFFFF, 0xFF1A1D38),
                        accent = pick(0xFF353BB0, 0xFFAEB5FF),
                        quiet = colors.textSecondary,
                        ground = pick(0xFFE5E7F6, 0xFF080A18),
                        ink = listOf(tone(0xFF3E45B5, 0.42f, 0xFFC5CAFF, 0.42f)),
                        pattern = ChatPattern.Stars,
                    )
                ChatSkin.Frost ->
                    ChatLook(
                        mine = listOf(Color(0xFF24788A), Color(0xFF155A69)),
                        onMine = Color.White,
                        onMineSecondary = Color.White.copy(alpha = 0.76f),
                        theirs = pick(0xFFFFFFFF, 0xFF18272B),
                        accent = pick(0xFF155A69, 0xFFA5E3EE),
                        quiet = colors.textSecondary,
                        ground = pick(0xFFE8F1F3, 0xFF0A1113),
                        ink = listOf(tone(0xFF2F7F8F, 0.20f, 0xFFA5E3EE, 0.11f)),
                        pattern = ChatPattern.Facets,
                    )
                ChatSkin.Cherry ->
                    ChatLook(
                        mine = listOf(Color(0xFFD62E57), Color(0xFFAE1540)),
                        onMine = Color.White,
                        onMineSecondary = Color.White.copy(alpha = 0.76f),
                        theirs = pick(0xFFFFFFFF, 0xFF2D181E),
                        accent = pick(0xFFAE1540, 0xFFFF9DB0),
                        quiet = colors.textSecondary,
                        ground = pick(0xFFFCE8EC, 0xFF17090D),
                        ink = listOf(tone(0xFFC7284C, 0.26f, 0xFFFF9DB0, 0.16f)),
                        pattern = ChatPattern.Cherries,
                    )
                ChatSkin.Arcade ->
                    ChatLook(
                        mine = listOf(Color(0xFFFFD429)),
                        onMine = Color(0xFF1A1500),
                        onMineSecondary = Color(0xFF1A1500).copy(alpha = 0.76f),
                        theirs = pick(0xFFFFFFFF, 0xFF25221A),
                        accent = pick(0xFF6E5300, 0xFFFFD84A),
                        quiet = colors.textSecondary,
                        ground = pick(0xFFFFF5D1, 0xFF0D0C08),
                        ink = listOf(tone(0xFF8A6A00, 0.26f, 0xFFFFD84A, 0.15f)),
                        pattern = ChatPattern.Pixels,
                    )
                ChatSkin.Aurora ->
                    ChatLook(
                        mine = listOf(Color(0xFF0B7467), Color(0xFF2F5FD0), Color(0xFF8436C4)),
                        onMine = Color.White,
                        onMineSecondary = Color.White.copy(alpha = 0.76f),
                        theirs = pick(0xFFFFFFFF, 0xFF1A1F2C),
                        accent = pick(0xFF2F5FD0, 0xFF9DB8FF),
                        quiet = colors.textSecondary,
                        ground = pick(0xFFEDF2F6, 0xFF090C13),
                        ink = listOf(
                            tone(0xFF0C7C6E, 0.34f, 0xFF5FE0CC, 0.26f),
                            tone(0xFF2F5FD0, 0.30f, 0xFF86A6FF, 0.24f),
                            tone(0xFF8436C4, 0.32f, 0xFFD79BFF, 0.26f),
                        ),
                        pattern = ChatPattern.Flow,
                    )
            }
        }
    }
}

val LocalChatLook = compositionLocalOf<ChatLook?> { null }

@Composable
fun ProvideChatLook(
    skin: ChatSkin?,
    content: @Composable () -> Unit,
) {
    val look = ChatLook.of(skin)
    CompositionLocalProvider(LocalChatLook provides look, content = content)
}

/** Procedural wallpaper drawn behind a themed chat (11 distinct geometric/organic motifs). */
@Composable
fun ChatGround(
    look: ChatLook,
    modifier: Modifier = Modifier,
    zoom: Float = 1f,
) {
    Box(modifier.background(look.ground)) {
        val pattern = look.pattern ?: return@Box
        val primary = look.ink.firstOrNull() ?: return@Box
        Canvas(Modifier.fillMaxSize()) {
            val step = 54.dp.toPx() * zoom
            val cols = (size.width / step).toInt() + 2
            val rows = (size.height / step).toInt() + 2
            when (pattern) {
                ChatPattern.Flow -> {
                    look.ink.forEachIndexed { i, color ->
                        val cx = size.width * (0.2f + i * 0.3f)
                        val cy = size.height * (0.18f + i * 0.32f)
                        val r = size.maxDimension * 0.45f
                        drawCircle(
                            brush = Brush.radialGradient(listOf(color, Color.Transparent), center = Offset(cx, cy), radius = r),
                            radius = r,
                            center = Offset(cx, cy),
                        )
                    }
                }
                ChatPattern.Waves, ChatPattern.Ridges -> {
                    val stroke = Stroke(1.4.dp.toPx() * zoom)
                    for (r in 0..rows) {
                        val y = r * step * 0.72f
                        for (c in 0..cols) {
                            val x = c * step
                            val dy = sin((c + r) * 0.9) * step * 0.18f
                            drawArc(
                                color = primary,
                                startAngle = 180f,
                                sweepAngle = 180f,
                                useCenter = false,
                                topLeft = Offset(x, y + dy.toFloat()),
                                size = Size(step, step * 0.48f),
                                style = stroke,
                            )
                        }
                    }
                }
                ChatPattern.Pixels -> {
                    val cell = 6.dp.toPx() * zoom
                    for (r in 0..rows) {
                        for (c in 0..cols) {
                            if ((r * 7 + c * 13) % 5 == 0) {
                                drawRect(primary, Offset(c * step, r * step), Size(cell, cell))
                                drawRect(primary, Offset(c * step + cell * 1.4f, r * step + cell * 1.4f), Size(cell, cell))
                            }
                        }
                    }
                }
                else -> {
                    val radius = 5.dp.toPx() * zoom
                    for (r in 0..rows) {
                        for (c in 0..cols) {
                            val x = c * step + if (r % 2 == 0) 0f else step * 0.5f
                            val y = r * step
                            val phase = ((r * 3 + c * 5) % 6) * (PI / 3.0)
                            val dx = (cos(phase) * radius * 0.6f).toFloat()
                            val dy = (sin(phase) * radius * 0.6f).toFloat()
                            drawCircle(primary, radius = radius * (0.55f + ((r + c) % 3) * 0.2f), center = Offset(x + dx, y + dy))
                        }
                    }
                }
            }
        }
    }
}
