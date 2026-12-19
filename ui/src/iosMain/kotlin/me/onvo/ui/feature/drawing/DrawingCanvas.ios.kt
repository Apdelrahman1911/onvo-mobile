package me.onvo.ui.feature.drawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
@Composable internal actual fun DrawingCanvas(document: DrawingDocument, modifier: Modifier) = PortableDrawingCanvas(document, modifier)
@Composable internal actual fun rememberDrawingRotation(onError: () -> Unit) = DrawingRotation(false) { }
