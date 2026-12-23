@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package me.onvo.ui.navigation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.objcPtr
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.onvo.ui.common.tr
import me.onvo.ui.theme.OnvoColor
import me.onvo.ui.theme.usesNativeLiquidGlass
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIBezierPath
import platform.UIKit.UIColor
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageRenderingMode
import platform.UIKit.UISemanticContentAttributeForceLeftToRight
import platform.UIKit.UISemanticContentAttributeForceRightToLeft
import platform.UIKit.UITabBar
import platform.UIKit.UITabBarAppearance
import platform.UIKit.UITabBarDelegateProtocol
import platform.UIKit.UITabBarItem
import platform.UIKit.UITraitCollection
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIView
import platform.UIKit.setAccessibilityLabel
import platform.darwin.NSObject
import kotlin.math.abs

private const val TAB_AVATAR_SIDE_PT = 28.0
private const val WEB_BASE_URL = "https://onvo.me"

/**
 * Native UIKit `UITabBar` for iOS matching shipping `apps/ios/Sources/Features/Shell/AppShell.swift`:
 * - Transparent `UITabBarAppearance` on iOS 26+ (authentic floating Liquid Glass pill).
 * - Native `UITabBarItem.badgeValue` on Inbox & Notifications.
 * - Full-color 28 pt circular avatar (`UIImageRenderingModeAlwaysOriginal`) on Profile, with
 *   `person.crop.circle` / `person.crop.circle.fill` SF Symbol fallback while loading or absent.
 * - Native RTL direction (`semanticContentAttribute`) and `accessibilityLabel` on every item.
 */
internal actual fun floatsTabBarOverContent(): Boolean = true

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun PlatformOnvoBottomTabBar(
    activeTab: OnvoTab,
    inboxBadge: Int,
    notificationBadge: Int,
    avatarUrl: String?,
    onSelectTab: (OnvoTab) -> Unit,
    modifier: Modifier,
) {
    val timelineLabel = tr("shell.nav.timeline")
    val discoverLabel = tr("shell.nav.discover")
    val inboxLabel = tr("shell.nav.inbox")
    val notificationsLabel = tr("shell.nav.notifications")
    val profileLabel = tr("shell.nav.profile")
    val selectedColor = OnvoColor.label
    val isDark = OnvoColor.systemBackground.red < 0.5f
    val direction = LocalLayoutDirection.current
    val currentOnSelectTab by rememberUpdatedState(onSelectTab)

    var profileAvatarImage by remember { mutableStateOf<UIImage?>(null) }
    LaunchedEffect(avatarUrl) {
        val raw = avatarUrl?.trim().orEmpty()
        if (raw.isEmpty()) {
            profileAvatarImage = null
            return@LaunchedEffect
        }
        val resolved =
            when {
                raw.startsWith("http://") || raw.startsWith("https://") -> raw
                raw.startsWith("/") -> "$WEB_BASE_URL$raw"
                else -> "$WEB_BASE_URL/$raw"
            }
        val url = NSURL.URLWithString(resolved)
        if (url == null) {
            profileAvatarImage = null
            return@LaunchedEffect
        }
        val loaded =
            withContext(Dispatchers.Default) {
                fun fetchOnce(): UIImage? =
                    NSData.dataWithContentsOfURL(url)
                        ?.let { UIImage.imageWithData(it) }
                        ?.let { renderCircularTabIcon(it, TAB_AVATAR_SIDE_PT) }
                fetchOnce() ?: run {
                    kotlinx.coroutines.delay(400)
                    fetchOnce()
                }
            }
        profileAvatarImage = loaded
    }

    val tabBar = remember { createConfiguredTabBar() }
    val delegate =
        remember(tabBar) {
            OnvoTabBarDelegate { index ->
                OnvoTab.entries.getOrNull(index)?.let { currentOnSelectTab(it) }
            }.also { tabBar.delegate = it }
        }
    val host = remember(tabBar) { OnvoTabBarHost(tabBar) }
    var measuredHeightDp by remember(tabBar) { mutableStateOf(83.dp) }

    DisposableEffect(host) {
        host.onMeasuredHeight = { h -> measuredHeightDp = h.dp }
        onDispose { host.onMeasuredHeight = null }
    }

    val titles = listOf(timelineLabel, discoverLabel, inboxLabel, notificationsLabel, profileLabel)
    val selectedIndex = OnvoTab.entries.indexOf(activeTab).coerceAtLeast(0)
    val inboxBadgeText = if (inboxBadge > 0) formatBadgeCount(inboxBadge) else null
    val notifBadgeText = if (notificationBadge > 0) formatBadgeCount(notificationBadge) else null

    SideEffect {
        // Keep strong reference to delegate in composition.
        if (tabBar.delegate == null) tabBar.delegate = delegate

        val semanticAttr =
            if (direction == LayoutDirection.Rtl) {
                UISemanticContentAttributeForceRightToLeft
            } else {
                UISemanticContentAttributeForceLeftToRight
            }
        if (tabBar.semanticContentAttribute != semanticAttr) {
            tabBar.semanticContentAttribute = semanticAttr
            host.semanticContentAttribute = semanticAttr
        }

        val uiStyle =
            if (isDark) {
                UIUserInterfaceStyle.UIUserInterfaceStyleDark
            } else {
                UIUserInterfaceStyle.UIUserInterfaceStyleLight
            }
        if (tabBar.overrideUserInterfaceStyle != uiStyle) {
            tabBar.overrideUserInterfaceStyle = uiStyle
            host.overrideUserInterfaceStyle = uiStyle
        }

        val tint = selectedColor.toUiColor()
        tabBar.tintColor = tint
        tabBar.unselectedItemTintColor = tint

        val existing = tabBar.items?.filterIsInstance<UITabBarItem>()
        val items =
            if (existing != null && existing.size == 5) {
                existing
            } else {
                // SwiftUI TabView applies .symbolVariant(.fill) to all tab items (filled silhouettes
                // on both selected and unselected tabs). Match Swift Ref 1:1.
                listOf(
                    UITabBarItem(
                        title = timelineLabel,
                        image = UIImage.systemImageNamed("house.fill"),
                        tag = 0L,
                    ).apply {
                        selectedImage = UIImage.systemImageNamed("house.fill")
                        setAccessibilityLabel(timelineLabel)
                    },
                    UITabBarItem(
                        title = discoverLabel,
                        image = UIImage.systemImageNamed("safari.fill"),
                        tag = 1L,
                    ).apply {
                        selectedImage = UIImage.systemImageNamed("safari.fill")
                        setAccessibilityLabel(discoverLabel)
                    },
                    UITabBarItem(
                        title = inboxLabel,
                        image = UIImage.systemImageNamed("tray.fill"),
                        tag = 2L,
                    ).apply {
                        selectedImage = UIImage.systemImageNamed("tray.fill")
                        setAccessibilityLabel(inboxLabel)
                    },
                    UITabBarItem(
                        title = notificationsLabel,
                        image = UIImage.systemImageNamed("bell.fill"),
                        tag = 3L,
                    ).apply {
                        selectedImage = UIImage.systemImageNamed("bell.fill")
                        setAccessibilityLabel(notificationsLabel)
                    },
                    UITabBarItem(
                        title = profileLabel,
                        image = UIImage.systemImageNamed("person.crop.circle.fill"),
                        tag = 4L,
                    ).apply {
                        selectedImage = UIImage.systemImageNamed("person.crop.circle.fill")
                        setAccessibilityLabel(profileLabel)
                    },
                ).also { tabBar.setItems(it) }
            }

        items.forEachIndexed { idx, item ->
            val label = titles[idx]
            if (item.title != label) {
                item.title = label
                item.setAccessibilityLabel(label)
            }
        }
        if (items[2].badgeValue != inboxBadgeText) {
            items[2].badgeValue = inboxBadgeText
        }
        if (items[3].badgeValue != notifBadgeText) {
            items[3].badgeValue = notifBadgeText
        }

        val avatar = profileAvatarImage
        if (avatar != null) {
            if (items[4].image != avatar) {
                items[4].image = avatar
                items[4].selectedImage = avatar
            }
        } else if (items[4].image == null) {
            items[4].image = UIImage.systemImageNamed("person.crop.circle")
            items[4].selectedImage = UIImage.systemImageNamed("person.crop.circle.fill")
        }

        val targetItem = items.getOrNull(selectedIndex)
        if (tabBar.selectedItem != targetItem) {
            tabBar.selectedItem = targetItem
        }
        host.invalidateMeasurement()
    }

    UIKitView(
        factory = { host },
        modifier =
            modifier
                .fillMaxWidth()
                .height(measuredHeightDp),
        properties =
            UIKitInteropProperties(
                interactionMode = UIKitInteropInteractionMode.NonCooperative,
                isNativeAccessibilityEnabled = true,
                placedAsOverlay = true,
            ),
    )
}

private fun createConfiguredTabBar(): UITabBar =
    UITabBar().apply {
        opaque = false
        backgroundColor = UIColor.clearColor
        translucent = true
        if (usesNativeLiquidGlass()) {
            val appearance = UITabBarAppearance().apply { configureWithTransparentBackground() }
            standardAppearance = appearance
            scrollEdgeAppearance = appearance.copy() as? UITabBarAppearance
        }
    }

private fun renderCircularTabIcon(
    source: UIImage,
    side: Double,
): UIImage {
    val (srcW, srcH) = source.size.useContents { width to height }
    val safeW = if (srcW > 0.0) srcW else side
    val safeH = if (srcH > 0.0) srcH else side
    val scale = maxOf(side / safeW, side / safeH)
    val drawW = safeW * scale
    val drawH = safeH * scale
    val x = (side - drawW) / 2.0
    val y = (side - drawH) / 2.0

    val format =
        UIGraphicsImageRendererFormat.defaultFormat().apply {
            opaque = false
        }
    val renderer = UIGraphicsImageRenderer(size = CGSizeMake(side, side), format = format)
    val rendered =
        renderer.imageWithActions { _ ->
            UIBezierPath.bezierPathWithOvalInRect(CGRectMake(0.0, 0.0, side, side)).addClip()
            source.drawInRect(CGRectMake(x, y, drawW, drawH))
        }
    return rendered.imageWithRenderingMode(UIImageRenderingMode.UIImageRenderingModeAlwaysOriginal)
}

private fun Color.toUiColor(): UIColor =
    UIColor(
        red = red.toDouble(),
        green = green.toDouble(),
        blue = blue.toDouble(),
        alpha = alpha.toDouble(),
    )

private class OnvoTabBarHost(
    private val bar: UITabBar,
) : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    private var lastHeight = 0.0
    var onMeasuredHeight: ((Double) -> Unit)? = null

    init {
        opaque = false
        backgroundColor = UIColor.clearColor
        clipsToBounds = false
        bar.opaque = false
        bar.backgroundColor = UIColor.clearColor
        bar.translatesAutoresizingMaskIntoConstraints = true
        addSubview(bar)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        bar.setFrame(bounds)
        if (superview == null) return
        val proposed = bounds.useContents { CGSizeMake(size.width, size.height) }
        if (proposed.useContents { width <= 0.0 }) return
        val fitted = bar.sizeThatFits(proposed).useContents { height }
        val bottomInset = safeAreaInsets.useContents { bottom }
        // UITabBar on iOS 26 returns its intrinsic pill height (~62 pt) or bar height (~49 pt);
        // ensure the host spans down to the physical screen edge so the floating pill sits inside
        // safeAreaInsets.bottom at the exact same vertical position as SwiftUI's TabView.
        val desired = maxOf(fitted, 49.0 + bottomInset)
        if (desired > 0.0 && abs(desired - lastHeight) >= 0.5) {
            lastHeight = desired
            onMeasuredHeight?.invoke(desired)
            bar.setFrame(bounds)
            bar.layoutIfNeeded()
        }
    }

    override fun didMoveToWindow() {
        super.didMoveToWindow()
        if (window != null) invalidateMeasurement()
    }

    override fun safeAreaInsetsDidChange() {
        super.safeAreaInsetsDidChange()
        invalidateMeasurement()
    }

    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        invalidateMeasurement()
    }

    fun invalidateMeasurement() {
        bar.invalidateIntrinsicContentSize()
        bar.setNeedsLayout()
        setNeedsLayout()
    }
}

private class OnvoTabBarDelegate(
    private val onSelect: (Int) -> Unit,
) : NSObject(), UITabBarDelegateProtocol {
    override fun tabBar(
        tabBar: UITabBar,
        didSelectItem: UITabBarItem,
    ) {
        if (tabBar.delegate?.objcPtr() != objcPtr()) return
        val idx =
            tabBar.items.orEmpty().indexOfFirst { item ->
                item is UITabBarItem && item.objcPtr() == didSelectItem.objcPtr()
            }
        if (idx < 0) return
        tabBar.selectedItem = didSelectItem
        onSelect(idx)
    }
}
