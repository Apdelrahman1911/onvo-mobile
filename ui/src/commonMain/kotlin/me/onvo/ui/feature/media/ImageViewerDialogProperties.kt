package me.onvo.ui.feature.media

import androidx.compose.ui.window.DialogProperties

/** Android draws edge-to-edge; the viewer itself consumes safe drawing insets. */
internal expect fun imageViewerDialogProperties(): DialogProperties
