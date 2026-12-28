package me.onvo.feature.auth.recovery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.onvo.design.controls.SheetHeader
import me.onvo.design.controls.pressable
import me.onvo.design.icons.Icon
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.feature.auth.parts.AuthColumn

/**
 * "Can't sign in?" A forgotten password gets a code by mail. Who does not know their account at
 * all writes to support.
 */
@Composable
fun SignInHelpSheet(
    onForgotPassword: () -> Unit,
    onFindAccount: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().background(OnvoTheme.colors.sheet)) {
        SheetHeader(tr("auth.help.title"), onClose = onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = AuthColumn)
                .padding(horizontal = OnvoSpacing.page)
                .padding(top = OnvoSpacing.sm, bottom = OnvoSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HelpWayRow(
                icon = OnvoIcon.Key,
                title = tr("auth.help.password"),
                subtitle = tr("auth.help.password.text"),
                onClick = {
                    onDismiss()
                    onForgotPassword()
                },
            )
            HelpWayRow(
                icon = OnvoIcon.Mail,
                title = tr("auth.help.account"),
                subtitle = tr("auth.help.account.text"),
                onClick = {
                    onDismiss()
                    onFindAccount()
                },
            )
        }
    }
}

@Composable
private fun HelpWayRow(
    icon: OnvoIcon,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = OnvoTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.cardRaised, OnvoShape.xxl)
            .pressable(onClick = onClick, shape = OnvoShape.xxl)
            .padding(OnvoSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).background(colors.fill, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, size = 24.dp, tint = colors.text)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = OnvoTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = colors.text)
            Text(subtitle, style = OnvoTheme.type.meta, color = colors.textSecondary)
        }
        Icon(OnvoIcon.ChevronRight, null, size = 18.dp, tint = colors.textTertiary)
    }
}
