package me.onvo.ui.feature.profile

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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.common.onvoText

/**
 * Profile overflow sheet.
 *
 * RN parity (`components/draggable-menus/MoreProfile.jsx` opened from
 * `profileHeaderNavigation.jsx`): "Share profile", "Report {name}", "Block {name}"
 * rows (26dp 50%-opacity icon + 16sp label) + a bordered Cancel pill. Report/Block
 * are suppressed for the viewer's own profile; the self profile instead leads with
 * "Edit profile" (RN's self-profile gear → the profile editor).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileMoreSheet(
    title: String,
    isSelf: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onReport: () -> Unit,
    onBlock: () -> Unit,
    isBlocked: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = OnvoTheme.colors.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 40.dp),
        ) {
            Text(title, style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurface, modifier = Modifier.padding(bottom = 12.dp))
            // RN's self profile opens the editor from a gear; KMP surfaces it as the first item of
            // the profile action sheet (this ModalBottomSheet) for the self user.
            if (isSelf) {
                ProfileActionItem(Icons.Filled.Edit, onvoText("Edit profile", "تعديل البروفايل")) {
                    onEdit()
                    onDismiss()
                }
            }
            ProfileActionItem(Icons.Filled.IosShare, onvoText("Share profile", "مشاركة البروفايل")) {
                onShare()
                onDismiss()
            }
            if (!isSelf) {
                ProfileActionItem(Icons.Filled.Flag, onvoText("Report $title", "الإبلاغ عن $title")) {
                    onReport()
                    onDismiss()
                }
                ProfileActionItem(Icons.Filled.Block, if (isBlocked) onvoText("Unblock $title", "إلغاء حظر $title") else onvoText("Block $title", "حظر $title")) {
                    onBlock()
                    onDismiss()
                }
            }
            Spacer(Modifier.height(20.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, OnvoTheme.colors.border),
            ) {
                Text(onvoText("Cancel", "إلغاء"), color = OnvoTheme.colors.onSurface)
            }
        }
    }
}

@Composable
private fun ProfileActionItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(15.dp))
        Text(label, fontSize = 16.sp, color = OnvoTheme.colors.onSurface)
    }
}
