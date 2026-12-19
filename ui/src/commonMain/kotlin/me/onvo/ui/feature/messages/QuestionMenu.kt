package me.onvo.ui.feature.messages

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import me.onvo.core.result.AppResult
import me.onvo.domain.feature.messaging.Conversation
import me.onvo.domain.repository.MessagingRepository
import me.onvo.domain.repository.QuestionActions
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.koinInject

@Composable
internal fun SentReceiptLabel(message: Conversation, upgrade: () -> Unit) {
    val label = when {
        message.sentPostId != null -> onvoText("Answered · Open post", "تم الرد · فتح المنشور")
        message.receipt == "seen" -> onvoText("Seen", "تمت القراءة")
        message.receipt == "delivered" -> onvoText("Delivered", "تم التسليم")
        else -> onvoText("Sent", "تم الإرسال")
    }
    val suffix = if (message.sentAnonymously) onvoText(" · Anonymous", " · مجهول") else ""
    Text(label + suffix, color = OnvoTheme.colors.onSurfaceVariant, style = OnvoTheme.typography.bodySmall)
    if (message.receipt == null && message.canUnsend) {
        TextButton(upgrade) { Text(onvoText("Read receipts · Plus", "إيصالات القراءة · بلس")) }
    }
}

@Composable
internal fun SenderRegionLabel(id: String, fallback: String?, plus: Boolean, upgrade: () -> Unit) {
    var requested by remember(id) { mutableStateOf(false) }
    var location by remember(id) { mutableStateOf(fallback) }
    var unavailable by remember(id) { mutableStateOf(false) }
    val api = koinInject<QuestionActions>()
    LaunchedEffect(requested) {
        if (requested) {
            when (val result = api.region(id)) {
                is AppResult.Failure -> unavailable = true
                is AppResult.Success -> {
                    location = listOfNotNull(result.value.city, result.value.country ?: fallback)
                        .filter(String::isNotBlank).distinct().joinToString(", ").ifBlank { null }
                    unavailable = location == null
                }
            }
        }
    }
    location?.let { Text(onvoText("Approximate area · $it", "المنطقة التقريبية · $it")) }
    if (unavailable) Text(onvoText("No further information available", "لا تتوفر معلومات إضافية"))
    if (!requested) TextButton({ if (plus) requested = true else upgrade() }) {
        Text(onvoText("Approximate area · Plus", "المنطقة التقريبية · بلس"))
    }
}

private enum class Action { Archive, Unarchive, Delete, Unsend, Mute }

@Composable
internal fun QuestionMenu(
    conversation: Conversation,
    sent: Boolean,
    plus: Boolean,
    changed: () -> Unit,
    report: (() -> Unit)?,
    upgrade: () -> Unit,
) {
    if (sent && !conversation.canUnsend) return
    val inbox = koinInject<MessagingRepository>()
    val actions = koinInject<QuestionActions>()
    val id = conversation.id
    val alias = conversation.moderationTarget
    val scope = rememberCoroutineScope()
    var menu by remember(id) { mutableStateOf(false) }
    var confirm by remember(id) { mutableStateOf<Action?>(null) }
    var busy by remember(id) { mutableStateOf(false) }
    var error by remember(id) { mutableStateOf(false) }
    fun perform(action: Action) {
        menu = false
        confirm = null
        if (busy) return
        busy = true
        scope.launch {
            val result = when (action) {
                Action.Archive -> inbox.archive(id)
                Action.Unarchive -> inbox.unarchive(id)
                Action.Delete -> inbox.deleteConversation(id)
                Action.Unsend -> actions.unsend(id)
                Action.Mute -> actions.muteGuest(requireNotNull(alias), !conversation.isMuted)
            }
            busy = false
            if (result is AppResult.Success) changed() else error = true
        }
    }
    Box {
        IconButton({ menu = true }, enabled = !busy) {
            Icon(Icons.Outlined.MoreHoriz, onvoText("More", "المزيد"), tint = OnvoTheme.colors.onSurfaceVariant)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (sent) {
                DropdownMenuItem(text = { Text(onvoText("Unsend · Plus", "إلغاء الإرسال · بلس")) }, onClick = {
                    menu = false
                    if (plus) confirm = Action.Unsend else upgrade()
                })
            } else {
                DropdownMenuItem(text = { Text(if (conversation.isArchived) onvoText("Return to inbox", "إعادة إلى الوارد")
                    else onvoText("Archive", "أرشفة")) }, onClick = {
                    perform(if (conversation.isArchived) Action.Unarchive else Action.Archive)
                })
                if (alias != null) DropdownMenuItem(text = {
                    Text(if (conversation.isMuted) onvoText("Unblock sender", "إلغاء حظر المرسل")
                        else onvoText("Block sender", "حظر المرسل"))
                }, onClick = { perform(Action.Mute) })
                if (report != null) DropdownMenuItem(text = { Text(onvoText("Report", "إبلاغ")) }, onClick = { menu = false; report() })
                DropdownMenuItem(text = { Text(onvoText("Delete", "حذف"), color = OnvoTheme.colors.error) },
                    onClick = { menu = false; confirm = Action.Delete })
            }
        }
    }
    confirm?.let { action ->
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text(if (action == Action.Unsend) onvoText("Unsend this question?", "إلغاء إرسال السؤال؟")
                else onvoText("Delete this question?", "حذف هذا السؤال؟")) },
            confirmButton = { TextButton({ perform(action) }) {
                Text(if (action == Action.Unsend) onvoText("Unsend", "إلغاء الإرسال") else onvoText("Delete", "حذف"))
            } },
            dismissButton = { TextButton({ confirm = null }) { Text(onvoText("Cancel", "إلغاء")) } })
    }
    if (error) AlertDialog(onDismissRequest = { error = false },
        text = { Text(onvoText("Couldn’t update this question. Refresh and try again.", "تعذّر تحديث السؤال. حدّث الصفحة وحاول مجددًا.")) },
        confirmButton = { TextButton({ error = false }) { Text(onvoText("Close", "إغلاق")) } })
}
