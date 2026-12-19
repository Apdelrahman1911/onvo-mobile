package me.onvo.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.domain.repository.*
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.theme.contentCard
import org.koin.compose.koinInject

private enum class Control { Email, Sessions, Words, Quiet, Archive, Gender, Card }

@Composable
private fun Control.title() = when (this) {
    Control.Email -> onvoText("Email verification", "تأكيد البريد الإلكتروني")
    Control.Sessions -> onvoText("Signed-in devices", "الأجهزة المسجّل دخولها")
    Control.Words -> onvoText("Blocked words", "الكلمات المحظورة")
    Control.Quiet -> onvoText("Quiet hours", "ساعات الهدوء")
    Control.Archive -> onvoText("Automatic archive", "الأرشفة التلقائية")
    Control.Gender -> onvoText("Gender", "الجنس")
    Control.Card -> onvoText("Shared link preview · Plus", "معاينة الرابط · بلس")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountControlRows() {
    var selected by remember { mutableStateOf<Control?>(null) }
    Column(Modifier.fillMaxWidth().contentCard()) {
        Control.entries.forEach { control ->
            val icon = when (control) {
                Control.Email -> Icons.Outlined.Email
                Control.Sessions -> Icons.Outlined.Devices
                Control.Words -> Icons.Outlined.FilterAlt
                Control.Quiet -> Icons.Outlined.Bedtime
                Control.Archive -> Icons.Outlined.Archive
                Control.Gender -> Icons.Outlined.PersonOutline
                Control.Card -> Icons.Outlined.Link
            }
            Row(Modifier.fillMaxWidth().clickable { selected = control }.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = OnvoTheme.colors.accent)
                Text(control.title(), Modifier.weight(1f), color = OnvoTheme.colors.onSurface, style = OnvoTheme.typography.titleSmall)
            }
        }
    }
    selected?.let { control ->
        ModalBottomSheet(onDismissRequest = { selected = null }, containerColor = OnvoTheme.colors.surface) {
            AccountPanel(control) { selected = null }
        }
    }
}

@Composable
private fun AccountPanel(control: Control, api: AccountControls = koinInject(), close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var retry by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var accent by remember { mutableStateOf("") }
    var email by remember { mutableStateOf<EmailStatus?>(null) }
    var sent by remember { mutableStateOf(false) }
    var sessions by remember { mutableStateOf(emptyList<DeviceSession>()) }
    var confirm by remember { mutableStateOf<DeviceSession?>(null) }
    val schedule = if (control == Control.Archive) ScheduleType.Archive else ScheduleType.Quiet
    var hours by remember { mutableStateOf(emptyList<DailyWindow>()) }
    var start by remember { mutableStateOf("22:00") }
    var end by remember { mutableStateOf("07:00") }

    suspend fun <T> run(action: suspend () -> AppResult<T, AppError>, success: (T) -> Unit) {
        if (busy) return
        busy = true
        failure = false
        try {
            when (val result = action()) {
                is AppResult.Failure -> failure = true
                is AppResult.Success -> {
                    success(result.value)
                    ready = true
                }
            }
        } finally { busy = false }
    }

    LaunchedEffect(control, retry) {
        when (control) {
            Control.Email -> run(api::emailStatus) { email = it }
            Control.Sessions -> run(api::devices) { sessions = it }
            Control.Words -> run(api::blockedWords) { draft = it.joinToString("\n") }
            Control.Quiet, Control.Archive -> run({ api.schedules(schedule) }) { hours = it }
            Control.Gender -> run(api::gender) { draft = it }
            Control.Card -> run(api::linkCard) { draft = it.tagline; accent = it.accent }
        }
    }

    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(control.title(), style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurface)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (failure) {
            Text(if (control == Control.Card && ready)
                onvoText("Couldn’t save. Check your Plus subscription and connection.", "تعذّر الحفظ. تحقق من اشتراك بلس والاتصال.")
                else onvoText("Couldn’t complete the request.", "تعذّر إكمال الطلب."), color = OnvoTheme.colors.error)
            if (!ready) TextButton({ retry++ }) { Text(onvoText("Try again", "حاول مرة أخرى")) }
        }
        if (ready) when (control) {
            Control.Email -> email?.let { status ->
                if (!status.address.isNullOrBlank()) Text(status.address.orEmpty(), style = OnvoTheme.typography.titleSmall)
                when {
                    status.address.isNullOrBlank() -> Text(onvoText("No email on this account.", "لا يوجد بريد إلكتروني لهذا الحساب."))
                    status.verified -> Text(onvoText("Email verified", "تم تأكيد البريد الإلكتروني"), color = OnvoTheme.colors.success)
                    sent -> Text(onvoText("Check your email for the verification link.", "تحقق من بريدك الإلكتروني لاستلام رابط التأكيد."))
                    else -> Button(
                        onClick = { scope.launch { run(api::resendVerification) { sent = true } } },
                        enabled = !busy,
                    ) { Text(onvoText("Send verification link", "إرسال رابط التأكيد")) }
                }
                if (sent && !status.verified) TextButton(onClick = { retry++ }, enabled = !busy) {
                    Text(onvoText("Check again", "تحقق مرة أخرى"))
                }
            }
            Control.Sessions -> {
                if (sessions.isEmpty()) Text(onvoText("No registered devices", "لا توجد أجهزة مسجّلة"))
                sessions.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.model.ifBlank { item.platform }, style = OnvoTheme.typography.titleSmall)
                            Text(item.platform + " · " + item.lastSeen.take(16).replace('T', ' ') + " UTC",
                                style = OnvoTheme.typography.bodySmall, color = OnvoTheme.colors.onSurfaceVariant)
                        }
                        if (item.current) Text(onvoText("This device", "هذا الجهاز"), color = OnvoTheme.colors.accent)
                        else TextButton({ confirm = item }, enabled = !busy) { Text(onvoText("Sign out", "تسجيل الخروج")) }
                    }
                }
            }
            Control.Quiet, Control.Archive -> {
                Text(if (control == Control.Archive) onvoText("New questions go directly to Archive during these hours every day. Times are in UTC.",
                    "تُنقل الأسئلة الجديدة إلى الأرشيف خلال هذه الأوقات يوميًا. الأوقات بالتوقيت العالمي UTC.")
                    else onvoText("Pause push notifications every day. Times are in UTC.",
                    "أوقف الإشعارات يوميًا. الأوقات بالتوقيت العالمي UTC."), style = OnvoTheme.typography.bodyMedium)
                hours.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.start + " – " + item.end, Modifier.weight(1f))
                        IconButton({ scope.launch { run({ api.removeHours(item.id) }) { hours = hours - item } } },
                            enabled = !busy) { Icon(Icons.Outlined.Delete, onvoText("Remove", "إزالة")) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(start, { start = it }, Modifier.weight(1f), enabled = !busy, singleLine = true,
                        label = { Text(onvoText("Start", "البداية")) })
                    OutlinedTextField(end, { end = it }, Modifier.weight(1f), enabled = !busy, singleLine = true,
                        label = { Text(onvoText("End", "النهاية")) })
                }
                val time = Regex("(?:[01][0-9]|2[0-3]):[0-5][0-9]")
                Button({ scope.launch { run({ api.addHours(schedule, start, end) }) { hours += DailyWindow(it, start, end) } } },
                    Modifier.fillMaxWidth(), enabled = !busy && time.matches(start) && time.matches(end) && start != end &&
                        hours.none { it.start == start && it.end == end }) {
                    Text(onvoText("Add schedule", "إضافة فترة"))
                }
            }
            else -> {
                val words = draft.lines().map(String::trim).filter(String::isNotEmpty).distinctBy { it.lowercase() }
                val validWords = words.size <= 200 && words.all { it.length in 2..60 }
                val validAccent = accent.isEmpty() || Regex("#[a-fA-F0-9]{6}").matches(accent)
                if (control == Control.Card) {
                    val preview = accent.drop(1).toLongOrNull(16)?.takeIf { validAccent }
                    Row(Modifier.fillMaxWidth().background(OnvoTheme.colors.surfaceVariant, MaterialTheme.shapes.medium)
                        .padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp, 44.dp).background(preview?.let { Color((0xff000000L or it).toInt()) }
                            ?: OnvoTheme.colors.accent, MaterialTheme.shapes.small))
                        Text(draft.ifBlank { "onvo.me" }, Modifier.padding(start = 12.dp), style = OnvoTheme.typography.titleSmall)
                    }
                    OutlinedTextField(accent, { accent = it }, Modifier.fillMaxWidth(), enabled = !busy,
                        label = { Text(onvoText("Accent (#RRGGBB)", "اللون (#RRGGBB)")) }, singleLine = true, isError = !validAccent)
                }
                if (control == Control.Words) Text(onvoText("One per line, 2–60 characters each. Up to 200 words.",
                    "كلمة في كل سطر، بين حرفين و٦٠ حرفًا. حتى ٢٠٠ كلمة."), style = OnvoTheme.typography.bodyMedium)
                OutlinedTextField(draft, { input ->
                    if (control == Control.Words || input.length <= (if (control == Control.Card) 80 else 40)) draft = input
                }, Modifier.fillMaxWidth(), enabled = !busy, singleLine = control != Control.Words, maxLines = 6,
                    label = { Text(if (control == Control.Card) onvoText("Tagline", "عبارة قصيرة") else control.title()) },
                    isError = control == Control.Words && !validWords)
                Button({ scope.launch {
                    when (control) {
                        Control.Card -> run({ api.saveLinkCard(LinkCard(accent, draft)) }) { close() }
                        Control.Gender -> run({ api.saveGender(draft) }) { close() }
                        Control.Words -> run({ api.saveBlockedWords(words) }) { close() }
                    }
                } }, Modifier.fillMaxWidth(), enabled = !busy && validAccent && (control != Control.Words || validWords)) {
                    Text(onvoText("Save", "حفظ"))
                }
            }
        }
    }
    confirm?.let { device ->
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text(onvoText("Sign out this device?", "تسجيل خروج هذا الجهاز؟")) },
            text = { Text(device.model.ifBlank { device.platform }) },
            confirmButton = { TextButton({
                confirm = null
                scope.launch { run({ api.revoke(device.id) }) { sessions = sessions - device } }
            }) { Text(onvoText("Sign out", "تسجيل الخروج")) } },
            dismissButton = { TextButton({ confirm = null }) { Text(onvoText("Cancel", "إلغاء")) } })
    }
}
