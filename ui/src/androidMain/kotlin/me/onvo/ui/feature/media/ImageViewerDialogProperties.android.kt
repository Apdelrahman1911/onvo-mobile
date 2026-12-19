package me.onvo.ui.feature.media

import androidx.compose.ui.window.DialogProperties

internal actual fun imageViewerDialogProperties(): DialogProperties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
