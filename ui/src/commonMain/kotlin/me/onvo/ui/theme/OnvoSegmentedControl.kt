@file:OptIn(io.github.nativra.ui.ExperimentalNativraUiApi::class)

package me.onvo.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nativra.ui.tabs.AdaptiveTabItem
import me.onvo.ui.navigation.floatsTabBarOverContent

/**
 * Shared iOS-styled segmented picker mirroring iOS 26 capsule `PickerStyle.segmented`:
 * - Compact 32 pt pill height with zero vertical label clipping
 * - Light mode: `tertiarySystemFill` track + crisp `#FFFFFF` lifted pill
 * - Dark mode: `tertiarySystemFill` track + lifted `#545458` pill matching UIKit dark contrast
 */
@Composable
fun OnvoSegmentedControl(
    selectedTabIndex: Int,
    tabs: List<AdaptiveTabItem>,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    equalWidth: Boolean = true,
) {
    val isDark = LocalOnvoIsDark.current
    val indicatorColor = if (isDark) Color(0xFF545458) else Color.White

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(OnvoColor.tertiarySystemFill)
                .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, item ->
            val selected = index == selectedTabIndex
            val minPillHeight = if (floatsTabBarOverContent()) 30.dp else 36.dp
            Box(
                modifier =
                    Modifier
                        .then(if (equalWidth) Modifier.weight(1f) else Modifier)
                        .heightIn(min = minPillHeight)
                        .then(
                            if (selected) {
                                Modifier
                                    .shadow(elevation = if (isDark) 1.dp else 2.dp, shape = CircleShape)
                                    .background(indicatorColor, CircleShape)
                            } else {
                                Modifier
                            },
                        )
                        .clip(CircleShape)
                        .clickable(role = Role.Tab) { onTabSelected(index) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = item.label.orEmpty(),
                    style =
                        OnvoFont.footnote.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                    color = if (selected) OnvoColor.label else OnvoColor.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
