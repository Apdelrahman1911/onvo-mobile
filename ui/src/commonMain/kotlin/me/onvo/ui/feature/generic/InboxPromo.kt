package me.onvo.ui.feature.generic

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme

/** The existing filter/upgrade entry point stays secondary to incoming questions. */
@Composable
fun InboxPromo(
    isPlus: Boolean,
    rulesCount: Int,
    onUpgradeClicked: () -> Unit,
    onEditRulesClicked: () -> Unit,
    onCreateRulesClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val action = when {
        !isPlus -> onvoText("Upgrade", "ترقية")
        rulesCount > 0 -> onvoText("Edit", "تعديل")
        else -> onvoText("Set up", "إعداد")
    }
    val onClick = when {
        !isPlus -> onUpgradeClicked
        rulesCount > 0 -> onEditRulesClicked
        else -> onCreateRulesClicked
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(onClickLabel = action, role = Role.Button, onClick = onClick)
            .padding(horizontal = OnvoTheme.spacing.lg, vertical = OnvoTheme.spacing.md),
        horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.xxs)) {
            Text(onvoText("Message filters", "فلاتر الرسائل"), style = OnvoTheme.typography.labelLarge,
                color = OnvoTheme.colors.onSurfaceVariant)
            Text(
                when {
                    !isPlus -> onvoText("Control your inbox with onvo Plus", "تحكّم في صندوق الوارد مع onvo Plus")
                    rulesCount > 0 -> onvoText("$rulesCount active filters", "الفلاتر النشطة: $rulesCount")
                    else -> onvoText("Choose which messages reach you", "اختر الرسائل التي تصلك")
                },
                style = OnvoTheme.typography.bodySmall, color = OnvoTheme.colors.onSurfaceVariant,
            )
        }
        Text(action, color = OnvoTheme.colors.accent, style = OnvoTheme.typography.labelLarge)
    }
}
