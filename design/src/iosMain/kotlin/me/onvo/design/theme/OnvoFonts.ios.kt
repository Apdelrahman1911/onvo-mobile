package me.onvo.design.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import me.onvo.core.text.AppLocale
import me.onvo.design.resources.Res
import me.onvo.design.resources.arabic
import me.onvo.design.resources.gellix_bold
import me.onvo.design.resources.gellix_extrabold
import me.onvo.design.resources.gellix_medium
import me.onvo.design.resources.gellix_regular
import me.onvo.design.resources.gellix_semibold
import org.jetbrains.compose.resources.Font

@Composable
internal actual fun rememberOnvoFamily(language: String): FontFamily = when {
    AppLocale.usesArabicFont(language) -> {
        val arabic = Font(Res.font.arabic)
        remember(arabic) { FontFamily(arabic) }
    }
    !AppLocale.hasOnvoLetters(language) -> FontFamily.Default
    else -> {
        val regular = Font(Res.font.gellix_regular, FontWeight.Normal)
        val medium = Font(Res.font.gellix_medium, FontWeight.Medium)
        val semibold = Font(Res.font.gellix_semibold, FontWeight.SemiBold)
        val bold = Font(Res.font.gellix_bold, FontWeight.Bold)
        val extrabold = Font(Res.font.gellix_extrabold, FontWeight.ExtraBold)
        remember(regular, medium, semibold, bold, extrabold) {
            FontFamily(regular, medium, semibold, bold, extrabold)
        }
    }
}
