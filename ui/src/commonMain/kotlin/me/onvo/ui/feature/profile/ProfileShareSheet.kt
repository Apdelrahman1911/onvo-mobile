package me.onvo.ui.feature.profile

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileShareSheet(url: String, onDismiss: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit) {
    var copied by remember(url) { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = OnvoTheme.colors.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(onvoText("Share profile", "مشاركة البروفايل"), style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurface)
            Text(url, style = OnvoTheme.typography.bodyMedium, color = OnvoTheme.colors.onSurfaceVariant)
            TextButton(onClick = { onCopy(); copied = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Filled.ContentCopy, null)
                Spacer(Modifier.width(12.dp))
                Text(if (copied) onvoText("Link copied", "تم نسخ الرابط") else onvoText("Copy link", "نسخ الرابط"))
            }
            TextButton(onClick = onShare, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Filled.IosShare, null)
                Spacer(Modifier.width(12.dp))
                Text(onvoText("Share to apps", "المشاركة في التطبيقات"))
            }
        }
    }
}
