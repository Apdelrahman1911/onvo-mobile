@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package me.onvo.ui.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme

/**
 * A moderation warning never composes hidden text or media. Only the explicit Show button reveals
 * it. Callers key the gate by message identity/content so newly edited content requires consent again.
 */
@Composable
fun FlaggedContentGate(
    flagged: Boolean,
    flaggedReason: String?,
    modifier: Modifier = Modifier,
    contentKey: Any? = null,
    content: @Composable () -> Unit,
) {
    if (!flagged) {
        content()
        return
    }
    val colors = OnvoTheme.colors
    val spacing = OnvoTheme.spacing
    val title = onvoText("Content warning", "تنبيه محتوى")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        ModerationVisibility(flagged, flaggedReason, contentKey, controls = { revealed, toggle ->
            if (revealed) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Icon(Icons.Outlined.VisibilityOff, null, tint = colors.warning, modifier = Modifier.size(20.dp))
                        Text(title, color = colors.onSurfaceVariant, style = OnvoTheme.typography.bodySmall)
                    }
                    TextButton(onClick = toggle, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(onvoText("Hide content", "إخفاء المحتوى"), color = colors.onSurface, style = OnvoTheme.typography.labelLarge)
                    }
                }
            } else {
                val shape = RoundedCornerShape(14.dp)
                Column(Modifier.fillMaxWidth().clip(shape).background(colors.surface).border(1.dp, colors.border, shape)
                    .padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        Icon(Icons.Outlined.VisibilityOff, null, tint = colors.warning, modifier = Modifier.size(20.dp))
                        Text(title, style = OnvoTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = colors.onSurface)
                    }
                    val reason = when (moderationReason(flaggedReason)) {
                        ModerationReason.Harassment -> onvoText("May contain harassment or bullying.", "قد يتضمن مضايقات أو تنمّرًا.")
                        ModerationReason.Hate -> onvoText("May contain hate speech.", "قد يتضمن خطاب كراهية.")
                        ModerationReason.Sexual -> onvoText("May contain sexual content.", "قد يتضمن محتوى جنسيًا.")
                        ModerationReason.Violence -> onvoText("May contain violence.", "قد يتضمن مشاهد أو عبارات عنيفة.")
                        ModerationReason.SelfHarm -> onvoText("May contain references to self-harm.", "قد يتضمن إشارات إلى إيذاء النفس.")
                        null -> null
                    }
                    Text(reason ?: onvoText("This content may be harmful. You can choose to view it.", "قد يكون هذا المحتوى مؤذيًا. يمكنك اختيار عرضه."),
                        style = OnvoTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    OutlinedButton(onClick = toggle, modifier = Modifier.heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, colors.mediumBorder)) {
                        Text(onvoText("Show content", "عرض المحتوى"), color = colors.onSurface, style = OnvoTheme.typography.labelLarge)
                    }
                }
            }
        }, content = content)
    }
}

/** Kept separate from drawing/layout so tests can verify that hidden content never composes. */
@Composable
internal fun ModerationVisibility(
    flagged: Boolean,
    reason: String?,
    contentKey: Any?,
    controls: @Composable (revealed: Boolean, toggle: () -> Unit) -> Unit,
    content: @Composable () -> Unit,
) {
    if (!flagged) {
        content()
        return
    }
    var revealed by remember(contentKey, reason) { mutableStateOf(false) }
    val next = !revealed
    controls(revealed) { revealed = next }
    if (revealed) content()
}

internal enum class ModerationReason { Harassment, Hate, Sexual, Violence, SelfHarm }

/** Unknown/raw moderation codes never become user-facing copy. */
internal fun moderationReason(raw: String?): ModerationReason? = when (
    raw?.trim()?.lowercase()?.replace(Regex("[\\s-]+"), "_")
) {
    "harassment", "bullying" -> ModerationReason.Harassment
    "hate", "hate_speech" -> ModerationReason.Hate
    "sexual", "nudity" -> ModerationReason.Sexual
    "violence" -> ModerationReason.Violence
    "self_harm" -> ModerationReason.SelfHarm
    else -> null
}
