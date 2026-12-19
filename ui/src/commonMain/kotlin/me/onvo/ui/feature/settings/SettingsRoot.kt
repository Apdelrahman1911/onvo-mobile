package me.onvo.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.onvo.domain.repository.ThemeRepository
import me.onvo.domain.settings.ThemePreference
import me.onvo.presentation.feature.settings.SettingsContract
import me.onvo.presentation.feature.settings.SettingsViewModel
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.theme.contentCard
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SettingsRoot(
    onNavigateProfile: () -> Unit,
    onNavigateAccount: () -> Unit,
    onNavigateSafety: () -> Unit,
    onNavigateInbox: () -> Unit,
    onNavigateNotifications: () -> Unit,
    onBack: () -> Unit = {},
    viewModel: SettingsViewModel = koinViewModel(),
    themeRepository: ThemeRepository = koinInject(),
) {
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            SettingsContract.Effect.NavigateToProfileEdit -> onNavigateProfile()
            SettingsContract.Effect.NavigateToAccount -> onNavigateAccount()
            SettingsContract.Effect.NavigateToSafety -> onNavigateSafety()
            SettingsContract.Effect.NavigateToInboxRules -> onNavigateInbox()
            SettingsContract.Effect.NavigateToNotificationPrefs -> onNavigateNotifications()
        }
    }

    val scope = rememberCoroutineScope()
    val icons = LocalSettingsIcons.current
    val currentTheme by themeRepository.current.collectAsStateWithLifecycle(initialValue = ThemePreference.System)
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(OnvoTheme.colors.background)) {
        Column(Modifier.fillMaxSize()) {
            // RN parity (`Settings/Main.jsx:72`): PagesHeader with back chevron + title.
            me.onvo.ui.common.PagesHeader(
                title = onvoText("Settings", "الإعدادات"),
                onBack = onBack,
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(Modifier.fillMaxWidth().contentCard()) {
                    SettingRow(
                        icon = icons?.profile,
                        chevron = icons?.chevronRight,
                        title = onvoText("Your Profile", "ملفك الشخصي"),
                        sublabel = onvoText("Edit your avatar, name, bio, social links, and profile sections.", "عدّل صورتك واسمك ونبذتك وروابطك وأقسام ملفك الشخصي."),
                        onClick = { viewModel.onIntent(SettingsContract.Intent.ProfileClicked) },
                    )
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 52.dp), color = OnvoTheme.colors.threadBorder)
                    SettingRow(
                        icon = icons?.account,
                        chevron = icons?.chevronRight,
                        title = onvoText("Your Account", "حسابك"),
                        sublabel = onvoText("Manage your username, email, and password. You can also deactivate or delete your account.", "أدِر اسم المستخدم والبريد وكلمة المرور، أو عطّل حسابك أو احذفه."),
                        onClick = { viewModel.onIntent(SettingsContract.Intent.AccountClicked) },
                    )
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 52.dp), color = OnvoTheme.colors.threadBorder)
                    SettingRow(
                        icon = icons?.language,
                        chevron = icons?.chevronRight,
                        title = onvoText("Appearance", "المظهر"),
                        sublabel = when (currentTheme) {
                            ThemePreference.Light -> onvoText("Light", "فاتح")
                            ThemePreference.Dark -> onvoText("Dark", "داكن")
                            ThemePreference.System -> onvoText("Use device theme", "حسب إعدادات الجهاز")
                        },
                        onClick = { showThemeDialog = true },
                    )
                }
                Column(Modifier.fillMaxWidth().contentCard()) {
                    SettingRow(
                        icon = icons?.safety,
                        chevron = icons?.chevronRight,
                        title = onvoText("Safety and Privacy", "الأمان والخصوصية"),
                        sublabel = onvoText("General safety settings, manage blocked users, and other privacy controls.", "تحكّم في الخصوصية وإعدادات الأمان والحسابات المحظورة."),
                        onClick = { viewModel.onIntent(SettingsContract.Intent.SafetyClicked) },
                    )
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 52.dp), color = OnvoTheme.colors.threadBorder)
                    SettingRow(
                        icon = icons?.inbox,
                        chevron = icons?.chevronRight,
                        title = onvoText("Your Inbox", "صندوق الوارد"),
                        sublabel = onvoText("Control what type of content you receive, such as blocking drawings or text messages.", "حدّد المحتوى الذي يمكنك استقباله، بما فيه الرسائل والرسومات."),
                        onClick = { viewModel.onIntent(SettingsContract.Intent.InboxRulesClicked) },
                    )
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 52.dp), color = OnvoTheme.colors.threadBorder)
                    SettingRow(
                        icon = icons?.notifications,
                        chevron = icons?.chevronRight,
                        title = onvoText("Notifications", "الإشعارات"),
                        sublabel = onvoText("Manage your notification settings and which you want to receive.", "اختَر الإشعارات التي تريد استقبالها."),
                        onClick = { viewModel.onIntent(SettingsContract.Intent.NotificationPrefsClicked) },
                    )
                }
                AccountControlRows()
            }
        }
        // In-app theme picker. Persists via ThemeRepository; App.kt observes it and re-themes the
        // whole app immediately. "System" follows the device's light/dark setting.
        if (showThemeDialog) {
            AlertDialog(
                onDismissRequest = { showThemeDialog = false },
                title = { Text(onvoText("Appearance", "المظهر")) },
                text = {
                    Column(Modifier.selectableGroup()) {
                        listOf(
                            ThemePreference.Light to onvoText("Light", "فاتح"),
                            ThemePreference.Dark to onvoText("Dark", "داكن"),
                            ThemePreference.System to onvoText("Use device theme", "حسب إعدادات الجهاز"),
                        ).forEach { (pref, label) ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .selectable(selected = currentTheme == pref, role = Role.RadioButton, onClick = {
                                        scope.launch { themeRepository.set(pref) }
                                        showThemeDialog = false
                                    }).padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = currentTheme == pref,
                                    onClick = null,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(label, color = OnvoTheme.colors.onSurface)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showThemeDialog = false }) { Text(onvoText("Done", "تم")) }
                },
            )
        }
    }
}

/**
 * RN row (`screens/Settings/Main.jsx:80-130`): `flexDirection: 'row'`,
 * `paddingHorizontal: 15`, `paddingVertical: 20`. 24dp leading PNG tinted
 * `colors.mainSecound` + flex-1 column (title `colors.mainColor` + sublabel
 * `colors.mainSecound`) + 24dp trailing chevron tinted `colors.mainMedium`,
 * `marginLeft: 10`.
 *
 * If [icon] or [chevron] is `null` the underlying drawable wasn't published in
 * the `:composeApp` CompositionLocal; the row renders without that glyph
 * rather than crashing.
 */
@Composable
private fun SettingRow(
    icon: DrawableResource?,
    chevron: DrawableResource?,
    title: String,
    sublabel: String,
    onClick: () -> Unit,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = title, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = OnvoTheme.colors.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        } else {
            Spacer(Modifier.size(24.dp))
        }
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(start = 15.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                title,
                style = OnvoTheme.typography.bodyMedium,
                color = OnvoTheme.colors.onSurface,
            )
            Text(
                sublabel,
                style = OnvoTheme.typography.bodySmall,
                color = OnvoTheme.colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(10.dp))
        if (chevron != null) {
            Icon(
                painter = painterResource(chevron),
                contentDescription = null,
                // RN parity: settings row chevron is mainMedium (#2A2A2E), dimmer than the label.
                tint = OnvoTheme.colors.outline,
                modifier = Modifier.size(24.dp).graphicsLayer { scaleX = if (isRtl) -1f else 1f },
            )
        }
    }
}
