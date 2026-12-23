package me.onvo.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

internal actual fun floatsTabBarOverContent(): Boolean = false

@Composable
internal actual fun PlatformOnvoBottomTabBar(
    activeTab: OnvoTab,
    inboxBadge: Int,
    notificationBadge: Int,
    avatarUrl: String?,
    onSelectTab: (OnvoTab) -> Unit,
    modifier: Modifier,
) {
    MaterialOnvoBottomTabBar(
        activeTab = activeTab,
        inboxBadge = inboxBadge,
        notificationBadge = notificationBadge,
        avatarUrl = avatarUrl,
        onSelectTab = onSelectTab,
        modifier = modifier,
    )
}
