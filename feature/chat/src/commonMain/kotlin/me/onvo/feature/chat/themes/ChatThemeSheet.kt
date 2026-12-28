package me.onvo.feature.chat.themes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.onvo.design.controls.ButtonSize
import me.onvo.design.controls.OnvoButton
import me.onvo.design.controls.OnvoSheet
import me.onvo.design.controls.SheetHeader
import me.onvo.design.controls.pressable
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.chats.ChatSkin

/** Theme picker sheet for direct and group chats (Standard + 12 skins). */
@Composable
fun ChatThemeSheet(
    saved: ChatSkin?,
    hasPlus: Boolean,
    onPreview: (ChatSkin?) -> Unit,
    onApply: (ChatSkin?) -> Unit,
    onUpgrade: () -> Unit,
    onDismiss: () -> Unit,
) {
    var chosen by remember(saved) { mutableStateOf(saved) }
    val needsPlus = !hasPlus && chosen != saved && chosen?.isFree == false
    val choices: List<ChatSkin?> = remember { listOf(null) + ChatSkin.entries }

    OnvoSheet(onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            SheetHeader(tr("inbox.theme.title"), onClose = onDismiss)
            LazyRow(
                contentPadding = PaddingValues(horizontal = OnvoSpacing.page, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(choices, key = { it?.wire ?: "standard" }) { skin ->
                    ThemeTile(
                        skin = skin,
                        isSelected = chosen == skin,
                        onClick = {
                            chosen = skin
                            onPreview(skin)
                        },
                    )
                }
            }
            Text(
                tr("inbox.theme.everybody"),
                style = OnvoTheme.type.meta,
                color = OnvoTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = OnvoSpacing.page, vertical = OnvoSpacing.md),
            )
            OnvoButton(
                title = tr(if (needsPlus) "membership.action.explorePlus" else "inbox.theme.set"),
                onClick = {
                    if (needsPlus) {
                        onUpgrade()
                    } else {
                        onApply(chosen)
                        onDismiss()
                    }
                },
                size = ButtonSize.Large,
                fullWidth = true,
                enabled = chosen != saved,
                modifier = Modifier.padding(horizontal = OnvoSpacing.page).padding(bottom = OnvoSpacing.lg),
            )
        }
    }
}

@Composable
private fun ThemeTile(
    skin: ChatSkin?,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val look = ChatLook.of(skin)
    val colors = OnvoTheme.colors
    Column(
        Modifier.width(88.dp).pressable(onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            Modifier
                .size(width = 88.dp, height = 122.dp)
                .border(2.dp, if (isSelected) colors.text else Color.Transparent, OnvoShape.xxl)
                .padding(3.dp)
                .clip(OnvoShape.xl)
                .border(1.dp, colors.hairline, OnvoShape.xl),
        ) {
            ChatGround(look, Modifier.fillMaxSize(), zoom = 0.56f)
            Column(Modifier.fillMaxSize().padding(9.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.width(38.dp).height(16.dp).background(look.theirs, CircleShape))
                Box(Modifier.width(26.dp).height(16.dp).background(look.theirs, CircleShape))
                Spacer(Modifier.weight(1f))
                Box(Modifier.align(Alignment.End).width(46.dp).height(16.dp).background(look.mineBrush, CircleShape))
                Box(Modifier.align(Alignment.End).width(32.dp).height(16.dp).background(look.mineBrush, CircleShape))
            }
        }
        Text(
            text = tr(skin?.titleKey ?: "inbox.theme.none"),
            style = OnvoTheme.type.caption.copy(fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal),
            color = if (isSelected) colors.text else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
