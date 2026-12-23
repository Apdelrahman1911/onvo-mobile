@file:OptIn(io.github.nativra.ui.ExperimentalNativraUiApi::class)

package me.onvo.ui.theme

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.nativra.ui.tabs.AdaptiveTabItem
import io.github.nativra.ui.tabs.AdaptiveTabRow

/**
 * Shared iOS-styled segmented picker backed by Nativra [AdaptiveTabRow].
 *
 * Uses native `UISegmentedControl` (~32 pt compact height) on iOS and a high-contrast Material
 * fallback on Android/Desktop:
 * - Light mode: `tertiarySystemFill` track + crisp `#FFFFFF` selected pill
 * - Dark mode: `tertiarySystemFill` track + lifted `#545458` selected pill (matching UIKit dark
 *   `UISegmentedControl` thumb contrast so the active segment never blends into the track)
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
    AdaptiveTabRow(
        selectedTabIndex = selectedTabIndex,
        tabs = tabs,
        onTabSelected = onTabSelected,
        equalWidth = equalWidth,
        containerColor = OnvoColor.tertiarySystemFill,
        indicatorColor = indicatorColor,
        selectedContentColor = OnvoColor.label,
        unselectedContentColor = OnvoColor.secondaryLabel,
        modifier = modifier.height(34.dp),
    )
}
