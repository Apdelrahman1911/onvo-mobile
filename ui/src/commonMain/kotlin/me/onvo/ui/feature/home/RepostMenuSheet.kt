package me.onvo.ui.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.common.onvoText

/**
 * Repost-tap menu (RN `components/draggable-menus/RepostMenu.jsx`): tapping the repost icon opens
 * THIS sheet (not a direct toggle). Rows, in RN's order:
 *   • Repost / Undo Repost  → [onRepostToggle]
 *   • Quote                 → opens the focused quote composer when the source is public
 *   • View interactions     → [onViewInteractions] (opens the Likes/Reposts sheet)
 *   • Report the post       → [onReport]
 * plus a bordered Cancel pill, mirroring [MorePostActionsSheet].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepostMenuSheet(
    isReposted: Boolean,
    onRepostToggle: () -> Unit,
    onViewInteractions: () -> Unit,
    onReport: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onQuote: (() -> Unit)? = null,
    canRepost: Boolean = true,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // RN parity (`contexts/BottomSheet.js:259-261`): bottom sheets use `colors.background` (#000).
        containerColor = OnvoTheme.colors.background,
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 40.dp),
        ) {
            fun act(action: () -> Unit): () -> Unit = {
                action()
                onDismiss()
            }
            if (canRepost || isReposted) MenuRow(Icons.Filled.Repeat, if (isReposted) onvoText("Undo repost", "إلغاء إعادة النشر") else onvoText("Repost", "إعادة نشر"), onClick = act(onRepostToggle))
            onQuote?.let { MenuRow(Icons.Filled.Edit, onvoText("Quote", "اقتباس"), onClick = act(it)) }
            MenuRow(Icons.AutoMirrored.Filled.ShowChart, onvoText("View interactions", "عرض التفاعلات"), onClick = act(onViewInteractions))
            MenuRow(Icons.Filled.Flag, onvoText("Report the post", "الإبلاغ عن المنشور"), onClick = act(onReport))

            Spacer(Modifier.height(20.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(50),
                // RN parity: Cancel pill uses the light translucent border (rgba(255,255,255,0.1)).
                border = BorderStroke(1.dp, OnvoTheme.colors.threadBorder),
            ) {
                Text(onvoText("Cancel", "إلغاء"), color = OnvoTheme.colors.onSurface)
            }
        }
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val tint = if (enabled) OnvoTheme.colors.onSurfaceVariant else OnvoTheme.colors.onSurfaceVariant.copy(alpha = 0.4f)
    val labelColor: Color = if (enabled) OnvoTheme.colors.onSurface else OnvoTheme.colors.onSurface.copy(alpha = 0.4f)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(15.dp))
        Text(label, fontSize = 16.sp, color = labelColor)
    }
}
