package me.onvo.ui.navigation

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nativra.ui.ExperimentalNativraUiApi
import io.github.nativra.ui.navigation.AdaptiveNavigationBar
import io.github.nativra.ui.navigation.UIKitTabBarConfiguration
import io.github.nativra.ui.navigation.UIKitUITabBarItem
import io.github.nativra.ui.uikit.UIKitImage
import me.onvo.ui.common.tr
import me.onvo.ui.image.OnvoAsyncImage
import me.onvo.ui.theme.OnvoColor
import me.onvo.ui.theme.OnvoFont

/**
 * Extra bottom scroll clearance reserved for the floating iOS Liquid Glass `UITabBar` overlay
 * (`96.dp` on iOS when the tab bar is shown so lists scroll edge-to-edge behind the pill while
 * letting the last card clear it; `0.dp` on Android/Desktop where the Material bar sits below).
 */
val LocalTabBarOverlayBottomPadding = compositionLocalOf<Dp> { 0.dp }

/** Whether the current platform floats the tab bar transparently over edge-to-edge content. */
internal expect fun floatsTabBarOverContent(): Boolean

/**
 * The 5 canonical iOS signed-in tabs (`apps/ios/Sources/Features/Shell/AppShell.swift`):
 * Timeline · Discover · Inbox · Notifications · Profile.
 */
enum class OnvoTab(
    val route: OnvoRoute,
) {
    Timeline(me.onvo.ui.navigation.Timeline),
    Discover(me.onvo.ui.navigation.Discover),
    Inbox(me.onvo.ui.navigation.Inbox),
    Notifications(me.onvo.ui.navigation.Notifications),
    Profile(ProfileTab),
}

/**
 * Native 5-tab bar matching shipping `apps/ios/Sources/Features/Shell/AppShell.swift`:
 * - **iOS**: native UIKit `UITabBar` (Liquid Glass automatically on iOS 26+) with native
 *   `UITabBarItem.badgeValue` on Inbox & Notifications and a full-color 28 pt circular avatar
 *   `UIImage` (`alwaysOriginal`) on Profile (with `person.crop.circle` SF Symbol fallback).
 * - **Android / Desktop**: Nativra [AdaptiveNavigationBar] Material 3 `NavigationBar` with
 *   `BadgedBox` badges and 28 dp circular Profile avatar.
 */
@Composable
fun OnvoBottomTabBar(
    activeTab: OnvoTab,
    inboxBadge: Int,
    notificationBadge: Int,
    avatarUrl: String?,
    onSelectTab: (OnvoTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    PlatformOnvoBottomTabBar(
        activeTab = activeTab,
        inboxBadge = inboxBadge,
        notificationBadge = notificationBadge,
        avatarUrl = avatarUrl,
        onSelectTab = onSelectTab,
        modifier = modifier,
    )
}

@Composable
internal expect fun PlatformOnvoBottomTabBar(
    activeTab: OnvoTab,
    inboxBadge: Int,
    notificationBadge: Int,
    avatarUrl: String?,
    onSelectTab: (OnvoTab) -> Unit,
    modifier: Modifier,
)

@OptIn(ExperimentalNativraUiApi::class)
@Composable
internal fun MaterialOnvoBottomTabBar(
    activeTab: OnvoTab,
    inboxBadge: Int,
    notificationBadge: Int,
    avatarUrl: String?,
    onSelectTab: (OnvoTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val timelineLabel = tr("shell.nav.timeline")
    val discoverLabel = tr("shell.nav.discover")
    val inboxLabel = tr("shell.nav.inbox")
    val notificationsLabel = tr("shell.nav.notifications")
    val profileLabel = tr("shell.nav.profile")
    val hasAvatar = !avatarUrl.isNullOrBlank()

    val iosItems =
        listOf(
            UIKitUITabBarItem(
                title = timelineLabel,
                image = UIKitImage.SystemName("house"),
                selectedImage = UIKitImage.SystemName("house.fill"),
            ),
            UIKitUITabBarItem(
                title = discoverLabel,
                image = UIKitImage.SystemName("safari"),
                selectedImage = UIKitImage.SystemName("safari.fill"),
            ),
            UIKitUITabBarItem(
                title = inboxLabel,
                image = UIKitImage.SystemName("tray"),
                selectedImage = UIKitImage.SystemName("tray.fill"),
            ),
            UIKitUITabBarItem(
                title = notificationsLabel,
                image = UIKitImage.SystemName("bell"),
                selectedImage = UIKitImage.SystemName("bell.fill"),
            ),
            UIKitUITabBarItem(
                title = profileLabel,
                image = UIKitImage.SystemName("person.crop.circle"),
                selectedImage = UIKitImage.SystemName("person.crop.circle.fill"),
            ),
        )

    AdaptiveNavigationBar(
        modifier = modifier.fillMaxWidth(),
        containerColor = OnvoColor.systemBackground,
        contentColor = OnvoColor.label,
        iosItems = iosItems,
        iosSelectedIndex = OnvoTab.entries.indexOf(activeTab),
        iosOnItemSelected = { index ->
            OnvoTab.entries.getOrNull(index)?.let(onSelectTab)
        },
        iosConfiguration =
            UIKitTabBarConfiguration(
                selectedItemColor = OnvoColor.label,
                isTranslucent = true,
            ),
    ) {
        OnvoTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val label =
                when (tab) {
                    OnvoTab.Timeline -> timelineLabel
                    OnvoTab.Discover -> discoverLabel
                    OnvoTab.Inbox -> inboxLabel
                    OnvoTab.Notifications -> notificationsLabel
                    OnvoTab.Profile -> profileLabel
                }
            val badgeCount =
                when (tab) {
                    OnvoTab.Inbox -> inboxBadge
                    OnvoTab.Notifications -> notificationBadge
                    else -> 0
                }

            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                colors =
                    NavigationBarItemDefaults.colors(
                        selectedIconColor = OnvoColor.label,
                        selectedTextColor = OnvoColor.label,
                        unselectedIconColor = OnvoColor.secondaryLabel,
                        unselectedTextColor = OnvoColor.secondaryLabel,
                        indicatorColor = Color.Transparent,
                    ),
                label = {
                    Text(
                        text = label,
                        style = OnvoFont.caption2.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                icon = {
                    val iconContent: @Composable () -> Unit = {
                        if (tab == OnvoTab.Profile && hasAvatar) {
                            ProfileTabAvatar(
                                avatarUrl = avatarUrl,
                                contentDescription = label,
                                selected = selected,
                            )
                        } else {
                            val vector =
                                when (tab) {
                                    OnvoTab.Timeline ->
                                        if (selected) Icons.Rounded.Home else Icons.Outlined.Home
                                    OnvoTab.Discover ->
                                        if (selected) Icons.Rounded.Explore else Icons.Outlined.Explore
                                    OnvoTab.Inbox ->
                                        if (selected) Icons.Rounded.Inbox else Icons.Outlined.Inbox
                                    OnvoTab.Notifications ->
                                        if (selected) Icons.Rounded.Notifications else Icons.Outlined.Notifications
                                    OnvoTab.Profile ->
                                        if (selected) Icons.Rounded.AccountCircle else Icons.Outlined.AccountCircle
                                }
                            Icon(
                                imageVector = vector,
                                contentDescription = label,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    if (badgeCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(
                                    containerColor = OnvoColor.red,
                                    contentColor = Color.White,
                                ) {
                                    Text(formatBadgeCount(badgeCount))
                                }
                            },
                        ) {
                            iconContent()
                        }
                    } else {
                        iconContent()
                    }
                },
            )
        }
    }
}

@Composable
internal fun ProfileTabAvatar(
    avatarUrl: String?,
    contentDescription: String?,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val ringModifier =
        if (selected) {
            Modifier.border(width = 1.5.dp, color = OnvoColor.label, shape = CircleShape)
        } else {
            Modifier
        }
    val fallbackIcon = if (selected) Icons.Rounded.AccountCircle else Icons.Outlined.AccountCircle
    val fallbackTint = if (selected) OnvoColor.label else OnvoColor.secondaryLabel
    Box(
        modifier =
            modifier
                .size(28.dp)
                .clip(CircleShape)
                .then(ringModifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = fallbackIcon,
            contentDescription = contentDescription,
            tint = fallbackTint,
            modifier = Modifier.size(24.dp),
        )
        OnvoAsyncImage(
            url = avatarUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            placeholder = Color.Transparent,
            modifier = Modifier.matchParentSize().clip(CircleShape),
        )
    }
}

internal fun formatBadgeCount(count: Int): String = if (count > 99) "99+" else count.toString()
