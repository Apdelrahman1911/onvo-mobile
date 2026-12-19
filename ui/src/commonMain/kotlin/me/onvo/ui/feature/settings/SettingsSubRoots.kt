package me.onvo.ui.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.onvo.core.result.AppResult
import me.onvo.domain.feature.profile.SocialLinkKind
import me.onvo.domain.feature.profile.User
import me.onvo.domain.repository.AccountDeletionType
import me.onvo.domain.repository.AuthRepository
import me.onvo.domain.repository.BlockingRepository
import me.onvo.domain.repository.SafetySettings
import me.onvo.domain.repository.SettingsRepository
import me.onvo.domain.repository.SocialLinkInput
import me.onvo.domain.repository.UserRepository
import me.onvo.ui.feature.profile.LocalSocialIcons
import me.onvo.ui.feature.profile.resolve
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.common.onvoText
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject

/**
 * Header + scrollable body wrapper for every settings sub-screen.
 *
 * RN parity (`components/global/PagesHeader.jsx` in pushed mode + the settings
 * stack screens): a back chevron on the left, a centered 18sp/700 title, an
 * optional trailing context action ([actions], e.g. an overflow kebab), and a
 * 0.5dp bottom hairline. The body sits in a vertically-scrollable column so long
 * forms (Edit profile, Your account) don't clip on short screens.
 *
 * [scrollable] defaults to true. Pass `false` when the body manages its own
 * scrolling (e.g. an inner `LazyColumn`) so we don't nest two vertical scrollers
 * — Compose throws on an infinite-height measure otherwise.
 */
@Composable
internal fun SubScreenScaffold(
    title: String,
    onBack: () -> Unit,
    scrollable: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    body: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(OnvoTheme.colors.background),
    ) {
        // ─── Header: back chevron + centered title + trailing actions. ───
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = OnvoTheme.colors.onSurface,
                )
            }
            Text(
                title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = OnvoTheme.colors.onSurface,
                modifier = Modifier.align(Alignment.Center),
            )
            Row(
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = OnvoTheme.colors.border)

        // ─── Body (optionally scrollable). ───
        Column(
            Modifier
                .fillMaxSize()
                .let { if (scrollable) it.verticalScroll(rememberScrollState()) else it }
                .padding(OnvoTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
        ) {
            body()
        }
    }
}

/**
 * Account-field row used by [YourAccountRoot] (and by future read-only field rows).
 * Renders label + secondary value + chevron, matching RN `YourAccount.jsx` styling.
 */
@Composable
private fun AccountFieldRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = OnvoTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = OnvoTheme.typography.titleSmall, color = OnvoTheme.colors.onSurface)
            Text(value, style = OnvoTheme.typography.bodySmall, color = OnvoTheme.colors.onSurfaceVariant)
        }
        Text("›", style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurfaceVariant)
    }
}

// ─── Your account ─────────────────────────────────────────────────────────────

@Composable
fun YourAccountRoot(
    onBack: () -> Unit,
    onNavigateUsername: () -> Unit = {},
    onNavigateEmail: () -> Unit = {},
    onNavigatePhone: () -> Unit = {},
    onNavigatePassword: () -> Unit = {},
    settings: SettingsRepository = koinInject(),
    auth: AuthRepository = koinInject(),
    user: UserRepository = koinInject(),
    appScope: me.onvo.core.dispatcher.AppCoroutineScope = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var showDeleteSheet by remember { mutableStateOf(false) }
    var pendingDeletion by remember { mutableStateOf<AccountDeletionType?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf<String?>(null) }
    var phone by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        when (val result = user.fetchCurrentUser()) {
            is AppResult.Success -> {
                username = result.value.user.username
                email = result.value.email
                phone = result.value.phone
            }
            is AppResult.Failure -> Unit
        }
    }

    SubScreenScaffold(onvoText("Your account", "حسابك"), onBack) {
        // ─── RN parity (`screens/settings/YourAccount.jsx`): tappable rows for username,
        // phone, email and password.
        AccountFieldRow(label = onvoText("Username", "اسم المستخدم"), value = "@" + username.ifBlank { "—" }, onClick = onNavigateUsername)
        AccountFieldRow(label = onvoText("Phone", "الهاتف"), value = phone ?: onvoText("Add phone", "أضف رقم الهاتف"), onClick = onNavigatePhone)
        AccountFieldRow(label = onvoText("Email", "البريد الإلكتروني"), value = email ?: onvoText("Add email", "أضف بريدًا إلكترونيًا"), onClick = onNavigateEmail)
        AccountFieldRow(label = onvoText("Password", "كلمة المرور"), value = onvoText("Change password", "تغيير كلمة المرور"), onClick = onNavigatePassword)

        Spacer(Modifier.height(OnvoTheme.spacing.lg))
        HorizontalDivider(color = OnvoTheme.colors.border)
        Spacer(Modifier.height(OnvoTheme.spacing.md))

        Text(
            onvoText("Manage this device or deactivate your account.", "أدِر هذا الجهاز أو عطّل حسابك."),
            color = OnvoTheme.colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(OnvoTheme.spacing.md))
        Button(
            onClick = {
                // App-scoped so the logout completes even if the screen is dismissed; branch on
                // the result rather than always claiming success.
                appScope.scope.launch {
                    message =
                        when (auth.logout()) {
                            is AppResult.Success -> "Signed out on this device"
                            is AppResult.Failure -> "Couldn't sign out — try again"
                        }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(onvoText("Sign out of this device", "تسجيل الخروج من هذا الجهاز")) }
        Button(
            onClick = { showDeleteSheet = true },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(onvoText("Deactivate or delete account…", "تعطيل الحساب أو حذفه…"), color = OnvoTheme.colors.error) }
        message?.let { Text(it, color = OnvoTheme.colors.success) }
    }

    // RN parity (`components/draggable-menus/Deactive.jsx`): a sheet offering both
    // Deactivate and Delete; each fires a confirm dialog before the destructive call.
    if (showDeleteSheet) {
        DeactivateDeleteSheet(
            onDismiss = { showDeleteSheet = false },
            onDeactivate = {
                showDeleteSheet = false
                pendingDeletion = AccountDeletionType.Deactivate
            },
            onDelete = {
                showDeleteSheet = false
                pendingDeletion = AccountDeletionType.Delete
            },
        )
    }
    pendingDeletion?.let { type ->
        val isDelete = type == AccountDeletionType.Delete
        AlertDialog(
            onDismissRequest = { pendingDeletion = null },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeletion = null
                    // App-scoped: an irreversible deactivate/delete must not be cancelled if the
                    // user navigates away while it is in flight.
                    appScope.scope.launch {
                        val result = settings.deleteAccount(type)
                        message =
                            when {
                                result !is AppResult.Success -> "Failed to update account."
                                isDelete -> "Account scheduled for deletion."
                                else -> "Account deactivated."
                            }
                    }
                }) {
                    Text(if (isDelete) "Delete" else "Deactivate", color = OnvoTheme.colors.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDeletion = null }) { Text("Cancel") } },
            title = { Text(if (isDelete) "Delete account?" else "Deactivate account?") },
            text = {
                Text(
                    if (isDelete) {
                        "This permanently deletes your account and data. This cannot be undone."
                    } else {
                        "This will mark your account as deactivated. Sign in to reactivate."
                    },
                )
            },
        )
    }
}

/**
 * Deactivate-or-Delete bottom sheet (RN `components/draggable-menus/Deactive.jsx`):
 * "We will miss you" headline + a filled Deactivate button, a red Delete button, and
 * a bordered Cancel. The caller wires each action to its own confirm dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeactivateDeleteSheet(
    onDismiss: () -> Unit,
    onDeactivate: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = OnvoTheme.colors.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
        ) {
            Text(
                "We will miss you",
                style = OnvoTheme.typography.titleMedium,
                color = OnvoTheme.colors.onSurface,
                modifier = Modifier.fillMaxWidth().padding(vertical = OnvoTheme.spacing.md),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Button(
                onClick = onDeactivate,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(50),
                colors =
                    androidx.compose.material3.ButtonDefaults
                        .buttonColors(containerColor = OnvoTheme.colors.primary),
            ) {
                Text("Deactivate account", color = OnvoTheme.colors.background)
            }
            Button(
                onClick = onDelete,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(50),
                colors =
                    androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor =
                            androidx.compose.ui.graphics
                                .Color(0xFFFF1744),
                    ),
            ) {
                Text("Delete account", color = androidx.compose.ui.graphics.Color.White)
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, OnvoTheme.colors.mediumBorder),
            ) {
                Text("Cancel", color = OnvoTheme.colors.onSurface)
            }
        }
    }
}

// ─── Safety (blocked users) ───────────────────────────────────────────────────

@Composable
fun SafetyRoot(
    onBack: () -> Unit,
    blocking: BlockingRepository = koinInject(),
    settings: SettingsRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var blocked by remember { mutableStateOf<List<User>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var safety by remember { mutableStateOf(SafetySettings()) }
    var saving by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    val loadFailed = onvoText("Couldn’t load your safety settings.", "تعذّر تحميل إعدادات الأمان.")
    val saveFailed = onvoText("Couldn’t save. Try again.", "تعذّر الحفظ. حاول مرة أخرى.")
    val blockedFailed = onvoText("Couldn’t load blocked accounts.", "تعذّر تحميل الحسابات المحظورة.")
    var saved by remember { mutableStateOf(false) }
    var showBlockedSheet by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        error = null
        when (val result = blocking.fetchBlocked()) {
            is AppResult.Success -> blocked = result.value
            is AppResult.Failure -> error = blockedFailed
        }
        when (val result = settings.fetchSafety()) {
            is AppResult.Success -> { safety = result.value; ready = true }
            is AppResult.Failure -> error = loadFailed
        }
    }

    // RN sends one POST per toggle via `switchOption(section, key, value)`. We mirror that:
    // any change to a toggle immediately fires `settings.update("safety", key, value)`.
    fun toggle(
        key: String,
        value: Boolean,
        apply: (SafetySettings) -> SafetySettings,
    ) {
        if (!ready || saving) return
        saving = true
        val previous = safety
        safety = apply(safety)
        saved = false
        error = null
        scope.launch {
            when (settings.update("safety", key, value)) {
                is AppResult.Success -> saved = true
                is AppResult.Failure -> {
                    safety = previous // roll back the optimistic toggle — the write didn't persist
                    error = saveFailed
                }
            }
            saving = false
        }
    }

    SubScreenScaffold(onvoText("Safety", "الأمان"), onBack) {
        if (!ready) {
            if (error == null) Text(onvoText("Loading…", "جارٍ التحميل…"))
            else {
                Text(error.orEmpty(), color = OnvoTheme.colors.error)
                androidx.compose.material3.TextButton(onClick = { reload++ }) { Text(onvoText("Try again", "حاول مرة أخرى")) }
            }
            return@SubScreenScaffold
        }
        ToggleRow(onvoText("Private account", "حساب خاص"), safety.privateAccount) {
            toggle("privacy_status", it) { s -> s.copy(privateAccount = it) }
        }
        Text(onvoText(
            "Only approved followers can see your posts and stories. Existing followers stay. Going public clears pending requests.",
            "يمكن للمتابعين المقبولين فقط رؤية منشوراتك وقصصك. يبقى متابعوك الحاليون. التحويل إلى حساب عام يلغي الطلبات المعلّقة.",
        ), style = OnvoTheme.typography.bodyMedium, color = OnvoTheme.colors.onSurfaceVariant)
        ToggleRow(
            onvoText("Only registered accounts", "الحسابات المسجّلة فقط"),
            safety.allowOnlyRegistered,
        ) { toggle("allow_only_registered", it) { s -> s.copy(allowOnlyRegistered = it) } }
        ToggleRow(
            onvoText("Filter profanity in messages", "تصفية الألفاظ المسيئة في الرسائل"),
            safety.profanityFilter,
        ) { toggle("profanity_filter", it) { s -> s.copy(profanityFilter = it) } }
        ToggleRow(
            onvoText("Only verified accounts", "الحسابات الموثّقة فقط"),
            safety.allowOnlyVerified,
        ) { toggle("allow_only_verified", it) { s -> s.copy(allowOnlyVerified = it) } }
        ToggleRow(
            onvoText("Only people from your country", "الأشخاص من بلدك فقط"),
            safety.allowOnlyFromCountry,
        ) { toggle("allow_only_from_country", it) { s -> s.copy(allowOnlyFromCountry = it) } }
        ToggleRow(
            onvoText("View stories anonymously", "مشاهدة القصص بشكل مجهول"),
            safety.hideStoriesView,
        ) { toggle("hide_stories_view", it) { s -> s.copy(hideStoriesView = it) } }
        ToggleRow(
            onvoText("Make my likes private", "جعل إعجاباتي خاصة"),
            safety.hideLikes,
        ) { toggle("hide_likes", it) { s -> s.copy(hideLikes = it) } }
        ToggleRow(
            onvoText("Let signed-out visitors see my stories", "السماح لغير المسجّلين برؤية قصصي"),
            safety.allowAnonStories,
        ) { toggle("allow_anon_stories", it) { s -> s.copy(allowAnonStories = it) } }

        if (saved) Text(onvoText("Saved.", "تم الحفظ."), color = OnvoTheme.colors.success)
        error?.let { Text(it, color = OnvoTheme.colors.error) }

        Spacer(Modifier.height(OnvoTheme.spacing.lg))
        HorizontalDivider(color = OnvoTheme.colors.border)
        Spacer(Modifier.height(OnvoTheme.spacing.md))

        // ─── Blocked accounts (RN parity: `Saftey.jsx:67-81` opens the blocked list
        // in a bottom sheet). A nav row shows the count and opens the sheet. ─
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { showBlockedSheet = true }
                .padding(vertical = OnvoTheme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(onvoText("Blocked accounts", "الحسابات المحظورة"), style = OnvoTheme.typography.titleSmall, color = OnvoTheme.colors.onSurface)
                Text(
                    if (blocked.isEmpty()) onvoText("No blocked accounts", "لا توجد حسابات محظورة") else "${blocked.size} blocked",
                    style = OnvoTheme.typography.bodySmall,
                    color = OnvoTheme.colors.onSurfaceVariant,
                )
            }
            Text("›", style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurfaceVariant)
        }
    }

    if (showBlockedSheet) {
        BlockedAccountsSheet(
            blocked = blocked,
            error = error,
            onDismiss = { showBlockedSheet = false },
            onUnblock = { user ->
                scope.launch {
                    if (blocking.unblock(user.id) is AppResult.Success) {
                        blocked = blocked.filterNot { it.id == user.id }
                    }
                }
            },
        )
    }
}

/**
 * Bottom sheet listing blocked accounts with an Unblock action per row, or an
 * empty-state when none (RN `Saftey.jsx` blocked-accounts sheet).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BlockedAccountsSheet(
    blocked: List<User>,
    error: String?,
    onDismiss: () -> Unit,
    onUnblock: (User) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = OnvoTheme.colors.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = OnvoTheme.spacing.lg)
                .padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
        ) {
            Text("Blocked Accounts", style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurface)
            when {
                error != null -> Text(error, color = OnvoTheme.colors.error)
                blocked.isEmpty() ->
                    Text(
                        "No blocked accounts",
                        color = OnvoTheme.colors.onSurfaceMuted,
                        modifier = Modifier.padding(vertical = OnvoTheme.spacing.md),
                    )
                else ->
                    blocked.forEach { user ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = OnvoTheme.spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("@${user.username}", modifier = Modifier.weight(1f), color = OnvoTheme.colors.onSurface)
                            TextButton(onClick = { onUnblock(user) }) {
                                Text("Unblock", color = OnvoTheme.colors.accent)
                            }
                        }
                    }
            }
        }
    }
}

/**
 * RN parity for `Saftey.jsx:54-64`, `Inbox.jsx:28-34`, `Notifications.jsx:29-36`:
 * all three RN setting screens use a brand-purple `<CheckBox color={colors.main}>`
 * with the label LEFT, the checkbox RIGHT, and a 1dp top-border separator
 * between adjacent rows. RN also fires `Haptics.ImpactFeedbackStyle.Medium`
 * on each toggle (`utils/calls/settings.js:11`) — we leave a TODO until a
 * `me.onvo.platform.haptics.Haptics` interface lands in `:platform`.
 */
@Composable
private fun ToggleRow(
    label: String,
    value: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val borderColor = OnvoTheme.colors.threadBorder
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                // RN parity (`Saftey.jsx:120-124`): every row has a 1dp top border
                // (the table appears as a continuous bordered list).
                drawLine(
                    color = borderColor,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1f,
                )
            }.padding(vertical = OnvoTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), color = OnvoTheme.colors.onSurface)
        // RN parity (`components/global/CheckBox.jsx:31-52`): the control is a pill SWITCH with a
        // sliding white knob — track animates checkBox(#2A2A2E) ↔ main(#9C96FF) — NOT a square checkbox.
        androidx.compose.material3.Switch(
            checked = value,
            onCheckedChange = {
                // TODO(platform.haptics): wire `LocalHaptics.current?.medium()`
                // once `me.onvo.platform.haptics.Haptics` lands. RN fires
                // `Haptics.ImpactFeedbackStyle.Medium` on every toggle
                // (`utils/calls/settings.js:11`).
                onChange(it)
            },
            colors =
                androidx.compose.material3.SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = OnvoTheme.colors.accent,
                    checkedBorderColor = Color.Transparent,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = Color(0xFF2A2A2E),
                    uncheckedBorderColor = Color.Transparent,
                ),
        )
    }
}

// ─── Inbox rules ──────────────────────────────────────────────────────────────

@Composable
fun InboxRulesRoot(
    onBack: () -> Unit,
    settings: SettingsRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var prefs by remember {
        mutableStateOf(
            me.onvo.domain.repository
                .InboxPrefs(),
        )
    }
    var saved by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        when (val result = settings.fetchInboxPrefs()) {
            is AppResult.Success -> prefs = result.value
            is AppResult.Failure -> Unit
        }
    }

    // RN parity (`screens/settings/Inbox.jsx`): toggling fires `switchOption("inbox", key, value)`
    // straight away — no explicit "Save" button.
    fun toggle(
        key: String,
        value: Boolean,
        apply: (me.onvo.domain.repository.InboxPrefs) -> me.onvo.domain.repository.InboxPrefs,
    ) {
        val previous = prefs
        prefs = apply(prefs)
        saved = false
        errorMsg = null
        scope.launch {
            when (settings.update("inbox", key, value)) {
                is AppResult.Success -> saved = true
                is AppResult.Failure -> {
                    prefs = previous // roll back — the write didn't persist
                    errorMsg = "Couldn't save — try again"
                }
            }
        }
    }

    SubScreenScaffold("Inbox rules", onBack) {
        ToggleRow(
            "Allow messages only from people you follow",
            prefs.allowOnlyFollowing,
        ) { toggle("allow_only_following", it) { p -> p.copy(allowOnlyFollowing = it) } }
        ToggleRow(
            "Don't let people send drawings",
            prefs.stopDrawing,
        ) { toggle("stop_drawing", it) { p -> p.copy(stopDrawing = it) } }
        ToggleRow(
            "Don't let people send music",
            prefs.stopMusic,
        ) { toggle("stop_music", it) { p -> p.copy(stopMusic = it) } }
        ToggleRow(
            "Don't let people send movies",
            prefs.stopMovie,
        ) { toggle("stop_movie", it) { p -> p.copy(stopMovie = it) } }
        ToggleRow(
            "Stop all incoming messages",
            prefs.stopAll,
        ) { toggle("stop_all", it) { p -> p.copy(stopAll = it) } }
        if (saved) Text("Saved.", color = OnvoTheme.colors.success)
        errorMsg?.let { Text(it, color = OnvoTheme.colors.error) }
    }
}

// ─── Notification preferences ─────────────────────────────────────────────────

@Composable
fun NotificationPrefsRoot(
    onBack: () -> Unit,
    settings: SettingsRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var prefs by remember {
        mutableStateOf(
            me.onvo.domain.repository
                .NotificationPrefs(),
        )
    }
    var saved by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        when (val result = settings.fetchNotificationPrefs()) {
            is AppResult.Success -> prefs = result.value
            is AppResult.Failure -> Unit
        }
    }

    fun toggle(
        key: String,
        value: Boolean,
        apply: (me.onvo.domain.repository.NotificationPrefs) -> me.onvo.domain.repository.NotificationPrefs,
    ) {
        val previous = prefs
        prefs = apply(prefs)
        saved = false
        errorMsg = null
        scope.launch {
            when (settings.update("notifications", key, value)) {
                is AppResult.Success -> saved = true
                is AppResult.Failure -> {
                    prefs = previous // roll back — the write didn't persist
                    errorMsg = "Couldn't save — try again"
                }
            }
        }
    }

    // RN parity (`Notifications.jsx:29-36`): same brand-purple Checkbox + top-
    // border row style as Safety + Inbox. We reuse the file-private [ToggleRow]
    // helper so all three screens stay visually consistent.
    SubScreenScaffold("Notifications", onBack) {
        // RN-canonical labels lifted from `translations/settings.js#notifications.*`.
        ToggleRow("New questions", prefs.notifyNewQuestion) {
            toggle("notify_new_question", it) { p -> p.copy(notifyNewQuestion = it) }
        }
        ToggleRow("New followers", prefs.notifyNewFollower) {
            toggle("notify_new_follower", it) { p -> p.copy(notifyNewFollower = it) }
        }
        ToggleRow("New replies", prefs.notifyNewReply) {
            toggle("notify_new_reply", it) { p -> p.copy(notifyNewReply = it) }
        }
        ToggleRow("Recommendations", prefs.notifyRecommendation) {
            toggle("notify_recommendation", it) { p -> p.copy(notifyRecommendation = it) }
        }
        ToggleRow("Likes on your stories", prefs.notifyStoryLike) {
            toggle("notify_story_like", it) { p -> p.copy(notifyStoryLike = it) }
        }
        ToggleRow("Views on your stories", prefs.notifyStoryViews) {
            toggle("notify_story_views", it) { p -> p.copy(notifyStoryViews = it) }
        }
        if (saved) Text("Saved.", color = OnvoTheme.colors.success)
        errorMsg?.let { Text(it, color = OnvoTheme.colors.error) }
    }
}

// ─── Profile edit ─────────────────────────────────────────────────────────────

/**
 * One row in the [ProfileEditRoot] social-links editor. The `kind` is a
 * [SocialLinkKind] picked from the dropdown (RN parity — see ProfileModal.jsx
 * `LinkProfile`, which renders a brand-tinted icon per `link.type`); we map it
 * to RN's lower-case string at submit time.
 */
private data class SocialLinkRow(
    val kind: SocialLinkKind,
    val url: String,
)

/**
 * RN parity (`components/draggable-menus/ProfileLinks.jsx`): only this 7-platform
 * set is presented in the social-link picker. Backed by [SocialLinkKind] so the
 * mapping back to wire strings stays exhaustive.
 */
private val ProfileLinkKinds: List<SocialLinkKind> =
    listOf(
        SocialLinkKind.Twitter,
        SocialLinkKind.Instagram,
        SocialLinkKind.TikTok,
        SocialLinkKind.Snapchat,
        SocialLinkKind.YouTube,
        SocialLinkKind.Discord,
        SocialLinkKind.Website,
    )

private fun SocialLinkKind.displayLabel(): String = when (this) {
    SocialLinkKind.Twitter -> "Twitter / X"
    SocialLinkKind.Instagram -> "Instagram"
    SocialLinkKind.TikTok -> "TikTok"
    SocialLinkKind.Snapchat -> "Snapchat"
    SocialLinkKind.YouTube -> "YouTube"
    SocialLinkKind.Discord -> "Discord"
    SocialLinkKind.Website -> "Website"
    SocialLinkKind.Facebook -> "Facebook"
    SocialLinkKind.LinkedIn -> "LinkedIn"
    SocialLinkKind.GitHub -> "GitHub"
    SocialLinkKind.Reddit -> "Reddit"
    SocialLinkKind.Pinterest -> "Pinterest"
    SocialLinkKind.Spotify -> "Spotify"
    SocialLinkKind.SoundCloud -> "SoundCloud"
    SocialLinkKind.WhatsApp -> "WhatsApp"
    SocialLinkKind.Behance -> "Behance"
    SocialLinkKind.Anghami -> "Anghami"
    SocialLinkKind.Email -> "Email"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditRoot(
    onBack: () -> Unit,
    user: UserRepository = koinInject(),
    // Inject the already-registered ImagePicker SINGLETON (AppModules registers
    // `single { ImagePickerFactory().create() }`, i.e. the ImagePicker instance — NOT the
    // factory). Asking Koin for ImagePickerFactory threw NoDefinitionFoundException. Every
    // other consumer (AddStoryRoot, SendBox, MiscRoots) injects ImagePicker directly; this
    // aligns ProfileEditRoot with that convention.
    imagePicker: me.onvo.platform.system.ImagePicker = koinInject(),
    appScope: me.onvo.core.dispatcher.AppCoroutineScope = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var fullName by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var avatarUrl by remember { mutableStateOf<String?>(null) }
    // RN `changes.current.image`: only POST `image` when the avatar was re-picked this session, so a
    // name/bio-only edit doesn't re-send the loaded URL (whose format may differ from an upload URL).
    var avatarChanged by remember { mutableStateOf(false) }
    val socialLinks = remember { mutableStateListOf<SocialLinkRow>() }
    var saved by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var uploadError by remember { mutableStateOf<String?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }
    // Set true after a successful save so a main-thread effect can navigate back (the save itself runs
    // in the app scope, off the composition, so it can't call onBack directly/safely).
    var navigateBack by remember { mutableStateOf(false) }
    // RN `submitChange` returns to the profile on success; the ProfileViewModel current-user observer
    // then reloads the profile so the edits show without a manual pull-to-refresh.
    LaunchedEffect(navigateBack) { if (navigateBack) onBack() }

    LaunchedEffect(Unit) {
        // RN `ProfileModal` seeds the form from the FULL profile. `fetchCurrentUser` (/v2/status) does
        // NOT carry social links, so resolve the signed-in id from it and then fetch the full user
        // record (/v2/users) which DOES include `links`. Without this the links editor opens empty and
        // a subsequent save would wipe the user's existing links (and they never "loaded" in the form).
        val currentUser =
            when (val r = user.fetchCurrentUser()) {
                is AppResult.Success -> r.value
                is AppResult.Failure -> null
            }
        val full =
            currentUser?.user?.id?.let { id ->
                when (val r = user.fetchUser(id = id, username = null)) {
                    is AppResult.Success -> r.value
                    is AppResult.Failure -> null
                }
            }
        // Prefer the full /v2/users record (has links); fall back to the status user if it failed.
        val seed = full ?: currentUser?.user
        if (seed != null) {
            fullName = seed.fullName
            // RN exposes `firstname` as the nickname (`screens/settings/ProfileModal.jsx`).
            nickname = seed.firstName
            bio = seed.bio
            avatarUrl = seed.avatarUrl
            // RN parity: pre-fill the social-link rows from the user's existing links (kind + handle).
            socialLinks.clear()
            seed.socialLinks.forEach { link ->
                socialLinks.add(SocialLinkRow(kind = link.kind, url = link.handle))
            }
        }
        loaded = true
    }

    SubScreenScaffold("Edit profile", onBack) {
        // ─── Avatar (RN parity: ProfileModal.jsx:368-380) ──────────────────────
        // 120dp ring, centered. Tap the whole circle (NOT a separate button) to
        // open the picker; a 40dp dark-overlay pencil glyph sits on top to hint
        // the affordance. RN uses an `image plus` PNG; we render a tinted "✎"
        // glyph until the asset is migrated.
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = OnvoTheme.spacing.md),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .border(1.dp, OnvoTheme.colors.outline, CircleShape)
                    .background(OnvoTheme.colors.surfaceVariant)
                    .clickable(enabled = loaded && !uploading) {
                        uploadError = null
                        scope.launch {
                            val path = imagePicker.pickFromGallery() ?: return@launch
                            uploading = true
                            when (val result = user.uploadProfilePhoto(path)) {
                                is AppResult.Success -> {
                                    avatarUrl = result.value
                                    avatarChanged = true
                                    uploading = false
                                }
                                is AppResult.Failure -> {
                                    uploadError = "Could not upload photo"
                                    uploading = false
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = "Profile photo",
                    modifier = Modifier.size(120.dp).clip(CircleShape),
                )
                // 50% black overlay above the photo (RN parity: ProfileModal.jsx:353-360).
                Box(
                    Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(
                            androidx.compose.ui.graphics.Color.Black
                                .copy(alpha = 0.5f),
                        ),
                )
                // 40dp pencil glyph centered (RN: 40dp `image plus` PNG).
                if (uploading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(40.dp),
                        color = OnvoTheme.colors.onSurface,
                    )
                } else {
                    Text(
                        text = "✎",
                        color = OnvoTheme.colors.onSurface,
                        fontSize = 32.sp,
                    )
                }
            }
        }
        uploadError?.let {
            Text(
                it,
                color = OnvoTheme.colors.error,
                style = OnvoTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        OutlinedTextField(
            value = fullName,
            onValueChange = {
                fullName = it
                saved = false
            },
            label = { Text("Full name") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = loaded,
        )
        // RN parity (`ProfileModal.jsx`): "nickname" maps to `firstname` on the backend.
        OutlinedTextField(
            value = nickname,
            onValueChange = {
                nickname = it
                saved = false
            },
            label = { Text("Nickname") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = loaded,
        )
        OutlinedTextField(
            value = bio,
            onValueChange = {
                bio = it
                saved = false
            },
            label = { Text("Bio") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 4,
            enabled = loaded,
        )

        // ─── Social links editor (RN parity: ProfileModal.jsx LinkProfile rows). ─
        // Per row: kind dropdown with 22dp brand-tinted leading icon + URL field.
        Text(
            "Social links",
            style = OnvoTheme.typography.titleSmall,
            color = OnvoTheme.colors.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm)) {
            socialLinks.forEachIndexed { index, row ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
                ) {
                    SocialKindDropdown(
                        kind = row.kind,
                        onKindSelected = { newKind ->
                            socialLinks[index] = row.copy(kind = newKind)
                            saved = false
                        },
                        modifier = Modifier.weight(0.45f),
                    )
                    OutlinedTextField(
                        value = row.url,
                        onValueChange = {
                            socialLinks[index] = row.copy(url = it)
                            saved = false
                        },
                        label = { Text("URL") },
                        singleLine = true,
                        modifier = Modifier.weight(0.55f),
                    )
                    IconButton(onClick = {
                        socialLinks.removeAt(index)
                        saved = false
                    }) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Remove link",
                            tint = OnvoTheme.colors.error,
                        )
                    }
                }
            }
            TextButton(
                onClick = {
                    // Default to the first kind not already present, else Twitter.
                    val taken = socialLinks.map { it.kind }.toSet()
                    val defaultKind =
                        ProfileLinkKinds.firstOrNull { it !in taken }
                            ?: SocialLinkKind.Twitter
                    socialLinks.add(SocialLinkRow(kind = defaultKind, url = ""))
                    saved = false
                },
            ) {
                // RN parity: the "+ Add social link" affordance is mainSecound grey, not brand purple.
                Text("+ Add social link", color = OnvoTheme.colors.onSurfaceVariant)
            }
        }

        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = loaded,
            onClick = {
                saved = false
                saveError = null
                // App-scoped so navigating away doesn't cancel the save.
                appScope.scope.launch {
                    val result =
                        user.updateProfile(
                            fullName = fullName.ifBlank { null },
                            nickname = nickname.ifBlank { null },
                            bio = bio.ifBlank { null },
                            // H6: send the filtered list unconditionally (no `takeIf`), so emptying
                            // the editor posts an empty array and actually clears all social links.
                            socialLinks =
                                socialLinks
                                    .filter { it.url.isNotBlank() }
                                    .map { SocialLinkInput(type = it.kind.name.lowercase(), url = it.url) },
                            // RN sends `image` only when the avatar changed (the CDN upload URL).
                            avatarUrl = avatarUrl.takeIf { avatarChanged },
                        )
                    when (result) {
                        is AppResult.Success -> {
                            saved = true
                            // RN `submitChange` on success: fetchUserData() + goBack() (+ reloadProfile).
                            // Refresh the in-memory current user — updates the drawer avatar AND triggers
                            // the ProfileViewModel self-reload observer — then return to the profile.
                            user.fetchCurrentUser()
                            navigateBack = true
                        }
                        is AppResult.Failure -> saveError = "Couldn't save — try again"
                    }
                }
            },
        ) { Text("Save") }
        if (saved) Text("Profile saved.", color = OnvoTheme.colors.success)
        saveError?.let { Text(it, color = OnvoTheme.colors.error) }
    }
}

/**
 * Material3 [ExposedDropdownMenuBox] surfacing the 7 RN-canonical social platforms.
 * The trigger field is read-only and renders the selected kind's 24dp tinted icon
 * as a leading slot — sourced from [LocalSocialIcons] (wired in `:composeApp/App.kt`).
 * When the local is null (previews, tests), it falls back to the first character
 * of the kind name as a placeholder.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SocialKindDropdown(
    kind: SocialLinkKind,
    onKindSelected: (SocialLinkKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val icons = LocalSocialIcons.current
    val selectedResource = icons.resolve(kind)
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = kind.displayLabel(),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            leadingIcon = {
                if (selectedResource != null) {
                    Image(
                        painter = painterResource(selectedResource),
                        contentDescription = kind.name,
                        modifier = Modifier.size(24.dp),
                        colorFilter = ColorFilter.tint(OnvoTheme.colors.accent),
                    )
                } else {
                    Text(
                        text = kind.name.take(1),
                        color = OnvoTheme.colors.accent,
                        fontSize = 14.sp,
                    )
                }
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier =
                Modifier
                    .menuAnchor()
                    .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            ProfileLinkKinds.forEach { option ->
                val optionResource = icons.resolve(option)
                DropdownMenuItem(
                    text = { Text(option.displayLabel()) },
                    leadingIcon = {
                        if (optionResource != null) {
                            Image(
                                painter = painterResource(optionResource),
                                contentDescription = option.name,
                                modifier = Modifier.size(22.dp),
                                colorFilter = ColorFilter.tint(OnvoTheme.colors.accent),
                            )
                        }
                    },
                    onClick = {
                        onKindSelected(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

// ─── Username edit ────────────────────────────────────────────────────────────

/**
 * RN parity (`components/settings/UsernameModal.jsx:23-39`): debounce the
 * availability check 500ms after each keystroke, then surface inline feedback —
 * a green ✓ when available, red error text when taken. The Submit button is
 * disabled until availability is confirmed.
 */
private const val UsernameDebounceMillis = 500L

@Composable
fun UsernameEditRoot(
    onBack: () -> Unit,
    user: UserRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var username by remember { mutableStateOf("") }
    var isChecking by remember { mutableStateOf(false) }
    // null = unchecked / empty, true = available, false = taken
    var available by remember { mutableStateOf<Boolean?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var submitMessage by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    // Tracks the in-flight debounce job so a new keystroke cancels the prior check.
    var checkJob by remember { mutableStateOf<Job?>(null) }

    SubScreenScaffold("Change username", onBack) {
        OutlinedTextField(
            value = username,
            onValueChange = { raw ->
                val normalized = raw.lowercase()
                username = normalized
                submitMessage = null
                errorMessage = null
                available = null
                checkJob?.cancel()
                if (normalized.isBlank()) {
                    isChecking = false
                    return@OutlinedTextField
                }
                isChecking = true
                checkJob =
                    scope.launch {
                        delay(UsernameDebounceMillis)
                        when (val result = user.checkUsernameAvailable(normalized)) {
                            is AppResult.Success -> {
                                available = result.value
                                if (!result.value) {
                                    // RN renders `response.message` from the API; we have no
                                    // message channel from the boolean call yet so use a generic
                                    // localized-friendly default. The 14sp red typography below
                                    // matches RN's `colors.warnText`.
                                    errorMessage = "That username is taken."
                                }
                                isChecking = false
                            }
                            is AppResult.Failure -> {
                                errorMessage = "Couldn't check username."
                                available = null
                                isChecking = false
                            }
                        }
                    }
            },
            label = { Text("New username") },
            singleLine = true,
            isError = errorMessage != null,
            trailingIcon = {
                when {
                    isChecking ->
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = OnvoTheme.colors.accent,
                        )
                    available == true ->
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Username available",
                            tint = OnvoTheme.colors.success,
                            modifier = Modifier.size(28.dp),
                        )
                    else -> Unit
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        errorMessage?.let {
            Text(
                it,
                color = OnvoTheme.colors.error,
                fontSize = 14.sp,
            )
        }
        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = !submitting && available == true && username.length in 3..20,
            onClick = {
                submitting = true
                submitMessage = null
                scope.launch {
                    when (user.updateUsername(username)) {
                        is AppResult.Success -> submitMessage = "Username updated."
                        is AppResult.Failure -> submitMessage = "Couldn't update username."
                    }
                    submitting = false
                }
            },
        ) { Text("Change username") }
        submitMessage?.let {
            val color =
                when {
                    it.contains("updated") -> OnvoTheme.colors.success
                    else -> OnvoTheme.colors.error
                }
            Text(it, color = color)
        }
    }
}

// ─── Password edit ────────────────────────────────────────────────────────────

/**
 * Change password. **Intentional deviation from RN** (`components/settings/Password.jsx`
 * collected only new+confirm): onvo-api requires the CURRENT password (verified
 * server-side, 401 on mismatch) and revokes other sessions — so we add a current-password
 * field. Documented in PARITY_LOG. All three values are MD5-hashed client-side by the data
 * layer.
 */
@Composable
fun PasswordEditRoot(
    onBack: () -> Unit,
    settings: SettingsRepository = koinInject(),
    appScope: me.onvo.core.dispatcher.AppCoroutineScope = koinInject(),
) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }

    SubScreenScaffold("Change password", onBack) {
        // RN parity (`components/settings/NewPassword.jsx:21-41`): a short subhead above the fields.
        Text(
            "Make sure it's strong.",
            style = OnvoTheme.typography.bodyMedium,
            color = OnvoTheme.colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(OnvoTheme.spacing.sm))
        PasswordField(
            value = current,
            onValueChange = {
                current = it
                status = null
            },
            label = "Current password",
        )
        PasswordField(
            value = new,
            onValueChange = {
                new = it
                status = null
            },
            label = "New password",
        )
        PasswordField(
            value = confirm,
            onValueChange = {
                confirm = it
                status = null
            },
            label = "Confirm new password",
        )
        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = current.isNotEmpty() && new.length >= 8 && new == confirm,
            onClick = {
                // App-scoped so the password change completes even if the screen is dismissed.
                appScope.scope.launch {
                    when (settings.changePassword(current, new)) {
                        is AppResult.Success -> status = "Password updated."
                        is AppResult.Failure -> status = "Couldn't update password — check your current password."
                    }
                }
            },
        ) { Text("Change password") }
        status?.let {
            val color = if (it.contains("updated")) OnvoTheme.colors.success else OnvoTheme.colors.error
            Text(it, color = color)
        }
    }
}

/**
 * Password input with a leading key icon and a trailing show/hide eye toggle
 * (RN `components/settings/Password.jsx`). Visibility is per-field local state.
 */
@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        leadingIcon = {
            Icon(Icons.Filled.Key, contentDescription = null, tint = OnvoTheme.colors.onSurfaceVariant)
        },
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Hide password" else "Show password",
                    tint = OnvoTheme.colors.onSurfaceVariant,
                )
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}
