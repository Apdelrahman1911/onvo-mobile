package me.onvo.feature.share.card

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.onvo.design.theme.OnvoColors

private val Lemon = OnvoColors.Lemon
private val Ink = Color(0xFF0E1208)
private val DeepNight = Color(0xFF0A0A0D)
private val WarmPaper = Color(0xFFF6F3EB)

private val DarkPalette = CardPalette.scene()
private val LightPalette = CardPalette.Light

/** Shared hero text block used across the 22 studio cards. */
@Composable
private fun CardMessageBlock(
    data: ShareCardData,
    textColor: Color,
    mutedColor: Color,
    accentColor: Color,
    textSize: Float = 26f,
    align: TextAlign = TextAlign.Start,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = if (align == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start) {
        if (data.kind == ShareCardData.Kind.Post && !data.question.isNullOrBlank()) {
            CardText(data.question, 14f, mutedColor, weight = FontWeight.SemiBold, maxLines = 3, align = align)
        }
        val lead = data.lead
        if (!lead.isNullOrBlank()) {
            CardText(lead, textSize, textColor, weight = FontWeight.Bold, maxLines = 7, lineHeight = 1.18f, align = align)
        } else {
            CardText(data.handle, 20f, accentColor, weight = FontWeight.Bold, align = align)
        }
    }
}

@Composable
private fun CardBottomBrand(
    data: ShareCardData,
    color: Color,
    muted: Color,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        CardLogo(color, height = 18.dp)
        CardFooter(data, muted)
    }
}

/** 1. Cinema — full-bleed dramatic poster with vignette and bottom typography. */
@Composable
internal fun CinemaCard(data: ShareCardData) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1A1E24), Color(0xFF0A0B0E), Color.Black)))
            .glow(Lemon.copy(alpha = 0.30f), 0.5f, 0.28f, 220.dp),
    ) {
        Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CardLogo(Lemon, height = 19.dp)
                CardText("ONVO", 11f, Color.White.copy(alpha = 0.55f), weight = FontWeight.Bold)
            }
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, DarkPalette, 52.dp, ring = 2.dp)
                    Column {
                        CardName(data, DarkPalette, 17f)
                        CardHandle(data, DarkPalette, size = 13f)
                    }
                }
                CardMessageBlock(data, Color.White, Color.White.copy(alpha = 0.7f), Lemon, textSize = 28f)
                CardFooter(data, Color.White.copy(alpha = 0.6f))
            }
        }
    }
}

/** 2. Aura — warm organic glow halo behind avatar and quote. */
@Composable
internal fun AuraCard(data: ShareCardData) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF12101A))
            .glow(Color(0xFFFF7A59).copy(alpha = 0.55f), 0.35f, 0.32f, 220.dp)
            .glow(Color(0xFFA855F7).copy(alpha = 0.45f), 0.75f, 0.58f, 240.dp)
            .glow(Lemon.copy(alpha = 0.35f), 0.5f, 0.85f, 180.dp),
    ) {
        Column(
            Modifier.fillMaxSize().padding(30.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CardLogo(Color.White, height = 18.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                CardAvatar(data, DarkPalette, 88.dp, ring = 3.dp)
                CardName(data, DarkPalette, 20f)
                CardHandle(data, DarkPalette, size = 14f)
                CardMessageBlock(data, Color.White, Color.White.copy(alpha = 0.78f), Lemon, textSize = 23f, align = TextAlign.Center)
            }
            CardFooter(data, Color.White.copy(alpha = 0.72f))
        }
    }
}

/** 3. Holo (Plus) — holographic trading card with iridescent foil rim. */
@Composable
internal fun HoloCard(data: ShareCardData) {
    val foil = Brush.linearGradient(listOf(Color(0xFF8EF9F3), Color(0xFFE0A4F7), Lemon, Color(0xFF7DD3FC)))
    Box(Modifier.fillMaxSize().background(Color(0xFF0E0E14)).padding(18.dp)) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1A1D2E), Color(0xFF11131F), Color(0xFF1E1729))))
                .border(4.dp, foil, RoundedCornerShape(28.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CardText("HOLO · 01", 11f, Lemon, weight = FontWeight.Bold)
                CardLogo(Color.White, height = 16.dp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                CardAvatar(data, DarkPalette, 84.dp, ring = 3.dp)
                CardName(data, DarkPalette, 19f)
                CardHandle(data, DarkPalette, size = 13f)
                CardMessageBlock(data, Color.White, Color(0xFFC4B5FD), Lemon, textSize = 21f, align = TextAlign.Center)
            }
            CardBottomBrand(data, Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.55f))
        }
    }
}

/** 4. Lock — simulated phone lock-screen notification banner. */
@Composable
internal fun LockCard(data: ShareCardData) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1D2432), Color(0xFF0E131D))))
            .glow(Lemon.copy(alpha = 0.25f), 0.5f, 0.25f, 220.dp),
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 40.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CardText("9:41", 64f, Color.White, weight = FontWeight.Bold)
                CardText("ONVO", 13f, Color.White.copy(alpha = 0.65f), weight = FontWeight.SemiBold)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(24.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, DarkPalette, 40.dp)
                    Column(Modifier.weight(1f)) {
                        CardName(data, DarkPalette, 15f)
                        CardHandle(data, DarkPalette, size = 12f)
                    }
                    CardText("now", 11f, Color.White.copy(alpha = 0.55f))
                }
                CardMessageBlock(data, Color.White, Color.White.copy(alpha = 0.72f), Lemon, textSize = 18f)
            }
            CardBottomBrand(data, Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.5f))
        }
    }
}

/** 5. Magazine (Plus) — bold editorial cover masthead. */
@Composable
internal fun MagazineCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(Color(0xFF161616))) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                CardText("ONVO", 56f, Lemon, weight = FontWeight.Black)
                Box(Modifier.fillMaxWidth().height(2.dp).background(Lemon.copy(alpha = 0.7f)))
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CardAvatar(data, DarkPalette, 72.dp, ring = 2.dp, shape = RoundedCornerShape(16.dp))
                CardMessageBlock(data, Color.White, Lemon, Lemon, textSize = 27f)
                CardName(data, DarkPalette, 16f)
                CardHandle(data, DarkPalette, size = 13f)
            }
            CardBottomBrand(data, Lemon, Color.White.copy(alpha = 0.65f))
        }
    }
}

/** 6. Glass — frosted card floating over melted gradients. */
@Composable
internal fun GlassCard(data: ShareCardData) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0E130F))
            .glow(Lemon.copy(alpha = 0.42f), 0.22f, 0.25f, 230.dp)
            .glow(Color(0xFF22D3EE).copy(alpha = 0.35f), 0.82f, 0.75f, 220.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            CardLogo(Color.White, height = 18.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White.copy(alpha = 0.13f))
                    .border(1.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(28.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, DarkPalette, 46.dp, ring = 1.5.dp)
                    Column {
                        CardName(data, DarkPalette, 16f)
                        CardHandle(data, DarkPalette, size = 13f)
                    }
                }
                CardMessageBlock(data, Color.White, Color.White.copy(alpha = 0.72f), Lemon, textSize = 22f)
            }
            CardFooter(data, Color.White.copy(alpha = 0.7f))
        }
    }
}

/** 7. Arcade (Plus) — retro CRT scanline screen with neon pixel frame. */
@Composable
internal fun ArcadeCard(data: ShareCardData) {
    val arcadeGreen = Color(0xFF4ADE80)
    val arcadePink = Color(0xFFF472B6)
    Box(Modifier.fillMaxSize().background(Color(0xFF080514))) {
        Canvas(Modifier.fillMaxSize()) {
            var y = 0f
            while (y < size.height) {
                drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
                y += 8f
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(20.dp)
                .border(3.dp, arcadePink, RoundedCornerShape(8.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                CardText("1UP  99990", 13f, arcadeGreen, weight = FontWeight.Bold)
                CardText("♥♥♥", 13f, arcadePink, weight = FontWeight.Bold)
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, DarkPalette, 50.dp, shape = RoundedCornerShape(6.dp), ring = 2.dp)
                    Column {
                        CardName(data, DarkPalette, 16f)
                        CardHandle(data, DarkPalette, size = 12f)
                    }
                }
                CardMessageBlock(data, Color.White, arcadeGreen, Lemon, textSize = 22f)
            }
            CardBottomBrand(data, Lemon, arcadeGreen)
        }
    }
}

/** 8. Receipt — crisp thermal paper receipt with itemized footer. */
@Composable
internal fun ReceiptCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(Color(0xFFE5E5E0)).padding(22.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFFFAF9F5))
                .border(1.dp, Color.Black.copy(alpha = 0.1f), RoundedCornerShape(6.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CardLogo(Ink, height = 18.dp)
                CardText("--------------------------------", 12f, Ink.copy(alpha = 0.35f))
                CardText(data.handle.uppercase(), 13f, Ink.copy(alpha = 0.7f), weight = FontWeight.Bold)
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CardMessageBlock(data, Ink, Ink.copy(alpha = 0.6f), Ink, textSize = 21f)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CardText("--------------------------------", 12f, Ink.copy(alpha = 0.35f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    CardText("TOTAL", 12f, Ink, weight = FontWeight.Bold)
                    CardText("100% REAL", 12f, Ink, weight = FontWeight.Bold)
                }
                CardFooter(data, Ink.copy(alpha = 0.55f))
            }
        }
    }
}

/** 9. Cartridge (Plus) — molded handheld game cartridge shell. */
@Composable
internal fun CartridgeCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(Color(0xFF1F2329)).padding(18.dp)) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF2E333B))
                .border(2.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(3) { Box(Modifier.fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = 0.25f), CircleShape)) }
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ink)
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, DarkPalette, 46.dp, ring = 2.dp)
                    Column {
                        CardName(data, DarkPalette, 16f)
                        CardHandle(data, DarkPalette, size = 12f)
                    }
                }
                CardMessageBlock(data, Color.White, Lemon, Lemon, textSize = 22f)
                CardBottomBrand(data, Lemon, Color.White.copy(alpha = 0.6f))
            }
        }
    }
}

/** 10. Pass — VIP boarding pass / ticket stub. */
@Composable
internal fun PassCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(DeepNight).padding(22.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(26.dp))
                .background(Lemon)
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CardText("ALL ACCESS PASS", 12f, Ink, weight = FontWeight.Black)
                CardLogo(Ink, height = 16.dp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CardAvatar(data, LightPalette, 74.dp, ring = 2.dp)
                CardName(data, LightPalette, 22f)
                CardHandle(data, LightPalette, size = 14f)
                CardMessageBlock(data, Ink, Ink.copy(alpha = 0.65f), Ink, textSize = 20f)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.copy(alpha = 0.22f)))
                CardFooter(data, Ink)
            }
        }
    }
}

/** 11. Neon (Plus) — glowing neon signage tubes on dark brick night. */
@Composable
internal fun NeonCard(data: ShareCardData) {
    val neonCyan = Color(0xFF22D3EE)
    val neonPink = Color(0xFFFF2E93)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0612))
            .glow(neonPink.copy(alpha = 0.35f), 0.25f, 0.25f, 220.dp)
            .glow(neonCyan.copy(alpha = 0.32f), 0.78f, 0.78f, 220.dp)
            .padding(20.dp),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .border(2.5.dp, Brush.linearGradient(listOf(neonPink, neonCyan)), RoundedCornerShape(24.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            CardLogo(neonCyan, height = 19.dp)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, DarkPalette, 52.dp, ring = 2.dp)
                    Column {
                        CardName(data, DarkPalette, 17f)
                        CardHandle(data, DarkPalette, size = 13f)
                    }
                }
                CardMessageBlock(data, Color.White, neonCyan, neonPink, textSize = 24f)
            }
            CardFooter(data, neonPink)
        }
    }
}

/** 12. Chat — two-bubble Q&A / conversation layout. */
@Composable
internal fun ChatCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(Color(0xFF101318)).padding(24.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                CardAvatar(data, DarkPalette, 42.dp)
                Column {
                    CardName(data, DarkPalette, 16f)
                    CardHandle(data, DarkPalette, size = 12f)
                }
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!data.question.isNullOrBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                        CardGuestAvatar(data, 28.dp)
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp))
                                .background(Color(0xFF232833))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            CardText(data.question, 17f, Color.White, maxLines = 5)
                        }
                    }
                }
                val answer = data.headline ?: data.lead
                if (!answer.isNullOrBlank()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                                .background(Lemon)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            CardText(answer, 19f, Ink, weight = FontWeight.Bold, maxLines = 6)
                        }
                    }
                }
            }
            CardBottomBrand(data, Color.White, Color.White.copy(alpha = 0.58f))
        }
    }
}

/** 13. Comic (Plus) — bold ink outlines, yellow pop panel, and speech box. */
@Composable
internal fun ComicCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(Color(0xFFFFD84D)).padding(20.dp)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.White, RoundedCornerShape(14.dp))
                .border(4.dp, Ink, RoundedCornerShape(14.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                CardAvatar(data, LightPalette, 50.dp, ring = 3.dp)
                Column {
                    CardName(data, LightPalette, 17f)
                    CardHandle(data, LightPalette, size = 13f)
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Lemon, RoundedCornerShape(18.dp))
                    .border(3.dp, Ink, RoundedCornerShape(18.dp))
                    .padding(18.dp),
            ) {
                CardMessageBlock(data, Ink, Ink.copy(alpha = 0.72f), Ink, textSize = 23f)
            }
            CardBottomBrand(data, Ink, Ink)
        }
    }
}

/** 14. Sticker — chunky die-cut white sticker silhouette. */
@Composable
internal fun StickerCard(data: ShareCardData) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF141417))
            .glow(Lemon.copy(alpha = 0.28f), 0.5f, 0.5f, 220.dp)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
            CardLogo(Lemon, height = 18.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .rotate(-2f)
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color.White)
                    .border(6.dp, Color.White, RoundedCornerShape(30.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, LightPalette, 46.dp, ring = 2.dp)
                    Column {
                        CardName(data, LightPalette, 16f)
                        CardHandle(data, LightPalette, size = 12f)
                    }
                }
                CardMessageBlock(data, Ink, Ink.copy(alpha = 0.62f), Ink, textSize = 22f)
            }
            CardFooter(data, Color.White.copy(alpha = 0.7f))
        }
    }
}

/** 15. Duotone (Plus) — stark black ink and vibrant ONVO lime contrast. */
@Composable
internal fun DuotoneCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(Ink)) {
        Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.SpaceBetween) {
            CardLogo(Lemon, height = 22.dp)
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                CardAvatar(data, DarkPalette, 66.dp, ring = 3.dp)
                CardMessageBlock(data, Lemon, Lemon.copy(alpha = 0.72f), Lemon, textSize = 30f)
                CardName(data, DarkPalette, 17f)
            }
            CardFooter(data, Lemon.copy(alpha = 0.8f))
        }
    }
}

/** 16. Popup (Plus) — classic desktop dialog window with chrome dots. */
@Composable
internal fun PopupCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(Color(0xFF1A2A3A)).padding(22.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFECEBE4))
                .border(2.dp, Ink, RoundedCornerShape(12.dp)),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFD6D4CA))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).background(Color(0xFFFF5F56), CircleShape))
                Box(Modifier.size(10.dp).background(Color(0xFFFFBD2E), CircleShape))
                Box(Modifier.size(10.dp).background(Color(0xFF27C93F), CircleShape))
                Spacer(Modifier.weight(1f))
                CardText("onvo.exe", 12f, Ink, weight = FontWeight.Bold)
            }
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, LightPalette, 44.dp, shape = RoundedCornerShape(8.dp))
                    Column {
                        CardName(data, LightPalette, 16f)
                        CardHandle(data, LightPalette, size = 12f)
                    }
                }
                CardMessageBlock(data, Ink, Ink.copy(alpha = 0.65f), Ink, textSize = 21f)
                CardBottomBrand(data, Ink, Ink.copy(alpha = 0.6f))
            }
        }
    }
}

/** 17. Board (Plus) — stadium LED dot-matrix marquee. */
@Composable
internal fun BoardCard(data: ShareCardData) {
    val amber = Color(0xFFFFB020)
    Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0A)).padding(24.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                CardText("LIVE BOARD", 12f, amber, weight = FontWeight.Bold)
                CardLogo(amber, height = 16.dp)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF14120E), RoundedCornerShape(16.dp))
                    .border(2.dp, amber.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CardMessageBlock(data, amber, amber.copy(alpha = 0.7f), amber, textSize = 25f)
                CardText(data.handle.uppercase(), 14f, Lemon, weight = FontWeight.Bold)
            }
            CardFooter(data, amber.copy(alpha = 0.72f))
        }
    }
}

/** 18. Night — pure minimal dark statement card. */
@Composable
internal fun NightCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(DeepNight).padding(28.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            CardLogo(Color.White, height = 18.dp)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, DarkPalette, 48.dp)
                    Column {
                        CardName(data, DarkPalette, 17f)
                        CardHandle(data, DarkPalette, size = 13f)
                    }
                }
                CardMessageBlock(data, Color.White, Color.White.copy(alpha = 0.65f), Lemon, textSize = 25f)
            }
            CardFooter(data, Color.White.copy(alpha = 0.55f))
        }
    }
}

/** 19. Paper — clean warm ivory editorial sheet. */
@Composable
internal fun PaperCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(WarmPaper).padding(28.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            CardLogo(Ink, height = 18.dp)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, LightPalette, 48.dp)
                    Column {
                        CardName(data, LightPalette, 17f)
                        CardHandle(data, LightPalette, size = 13f)
                    }
                }
                CardMessageBlock(data, Ink, Ink.copy(alpha = 0.6f), Ink, textSize = 25f)
            }
            CardFooter(data, Ink.copy(alpha = 0.55f))
        }
    }
}

/** 20. Album (Plus) — vinyl sleeve square cover with track credits. */
@Composable
internal fun AlbumCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(Color(0xFF141418)).padding(26.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                CardText("SIDE A · 33 RPM", 11f, Color.White.copy(alpha = 0.6f), weight = FontWeight.Bold)
                CardLogo(Color.White, height = 16.dp)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF282436), Color(0xFF191D2A))))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CardAvatar(data, DarkPalette, 72.dp, shape = RoundedCornerShape(12.dp))
                CardMessageBlock(data, Color.White, Color.White.copy(alpha = 0.7f), Lemon, textSize = 23f)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CardName(data, DarkPalette, 16f)
                CardFooter(data, Color.White.copy(alpha = 0.6f))
            }
        }
    }
}

/** 21. Print (Plus) — instant photo print with wide white bottom caption margin. */
@Composable
internal fun PrintCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(Color(0xFF1B1B1F)).padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFF232730), Color(0xFF111317))))
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                CardLogo(Lemon, height = 16.dp)
                CardMessageBlock(data, Color.White, Color.White.copy(alpha = 0.72f), Lemon, textSize = 23f)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, LightPalette, 36.dp)
                    Column {
                        CardName(data, LightPalette, 15f)
                        CardHandle(data, LightPalette, size = 12f)
                    }
                }
                CardFooter(data, Ink.copy(alpha = 0.55f))
            }
        }
    }
}

/** 22. Lemon (Plus) — signature ONVO Lemon statement poster. */
@Composable
internal fun LemonCard(data: ShareCardData) {
    Box(Modifier.fillMaxSize().background(Lemon).padding(28.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            CardLogo(Ink, height = 22.dp)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardAvatar(data, LightPalette, 54.dp, ring = 2.dp)
                    Column {
                        CardName(data, LightPalette, 18f)
                        CardHandle(data, LightPalette, size = 13f)
                    }
                }
                CardMessageBlock(data, Ink, Ink.copy(alpha = 0.68f), Ink, textSize = 28f)
            }
            CardFooter(data, Ink.copy(alpha = 0.75f))
        }
    }
}
