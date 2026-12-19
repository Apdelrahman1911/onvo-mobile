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
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeOff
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

/**
 * Shared post-overflow bottom sheet.
 *
 * RN parity (`components/draggable-menus/MorePostActions.jsx`): a list of
 * 50dp-tall rows (26dp `mainSecound`-tinted icon + 15dp gap + 16sp `mainColor`
 * label) inside a `paddingHorizontal:20` container, closed by a bordered,
 * 50dp-tall, fully-rounded "Cancel" pill at the bottom. The default (non-owner)
 * sheet shows Reply → Report → Hide → Mute; owners additionally get Edit/Delete.
 *
 * Every action is an optional callback so each surface (Home, Discovery,
 * Thread, Profile feed) supplies only the rows that apply. Rows render in RN's
 * canonical order. Selecting a row fires the action and dismisses the sheet.
 *
 * Note: RN's sheet "Block" row (`handleBlock`) is a *mute* of the post's sender
 * (message-scoped) — exposed here as [onMuteClicked]/[isMuted]. The account-level
 * block (by userId) is a separate [onBlockClicked] used from profile overflow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MorePostActionsSheet(
    authorUsername: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onReplyClicked: (() -> Unit)? = null,
    onEditClicked: (() -> Unit)? = null,
    onReportClicked: (() -> Unit)? = null,
    onDeleteClicked: (() -> Unit)? = null,
    onHideClicked: (() -> Unit)? = null,
    onMuteClicked: (() -> Unit)? = null,
    isMuted: Boolean = false,
    onBlockClicked: (() -> Unit)? = null,
    onCopyLinkClicked: (() -> Unit)? = null,
    onAudienceClicked: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // RN parity (`contexts/BottomSheet.js:259-261`): every bottom sheet uses
        // `colors.background` (#000), not the #151517 surface.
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

            onReplyClicked?.let { ActionRow(Icons.AutoMirrored.Filled.Reply, "Reply to post", onClick = act(it)) }
            onAudienceClicked?.let { ActionRow(Icons.Filled.VisibilityOff, me.onvo.ui.common.onvoText("Post audience", "خصوصية المنشور"), onClick = act(it)) }
            onEditClicked?.let { ActionRow(Icons.Filled.Edit, "Edit", onClick = act(it)) }
            onReportClicked?.let { ActionRow(Icons.Filled.Flag, "Report post", onClick = act(it)) }
            onDeleteClicked?.let {
                ActionRow(Icons.Filled.Delete, "Delete post", labelColor = OnvoTheme.colors.error, onClick = act(it))
            }
            onHideClicked?.let { ActionRow(Icons.Filled.VisibilityOff, "Hide", onClick = act(it)) }
            onMuteClicked?.let {
                ActionRow(
                    Icons.Filled.VolumeOff,
                    if (isMuted) "Unmute @$authorUsername" else "Mute @$authorUsername",
                    onClick = act(it),
                )
            }
            onBlockClicked?.let { ActionRow(Icons.Filled.Block, "Block @$authorUsername", onClick = act(it)) }
            onCopyLinkClicked?.let { ActionRow(Icons.Filled.Link, "Copy link", onClick = act(it)) }

            // RN parity (`MorePostActions.jsx:131-133, 144-154`): bordered, fully
            // rounded Cancel pill, 50dp tall, 20dp top margin.
            Spacer(Modifier.height(20.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(50),
                // RN parity: Cancel pill uses the light translucent border (rgba(255,255,255,0.1)).
                border = BorderStroke(1.dp, OnvoTheme.colors.threadBorder),
            ) {
                Text("Cancel", color = OnvoTheme.colors.onSurface)
            }
        }
    }
}

/**
 * One 50dp action row — RN `MorePostActions.jsx` `styles.button` (`flexDirection:
 * row`, `height:50`, `marginBottom:5`) with a 26dp icon and 16sp label.
 */
@Composable
private fun ActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    iconTint: Color = OnvoTheme.colors.onSurfaceVariant,
    labelColor: Color = OnvoTheme.colors.onSurface,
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
            tint = iconTint,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(15.dp))
        Text(label, fontSize = 16.sp, color = labelColor)
    }
}
