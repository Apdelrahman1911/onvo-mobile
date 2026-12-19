package me.onvo.ui.feature.drawing

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal expect fun DrawingCanvas(document: DrawingDocument, modifier: Modifier)

internal data class DrawingRotation(val supported: Boolean, val rotate: (Boolean) -> Unit)

@Composable
internal expect fun rememberDrawingRotation(onError: () -> Unit): DrawingRotation
