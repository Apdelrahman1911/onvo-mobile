package me.onvo.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** One inset surface for a whole conversation, including its question and answer. */
@Composable
internal fun Modifier.contentCard(): Modifier =
    padding(horizontal = OnvoTheme.spacing.md, vertical = 5.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(OnvoTheme.colors.surface)
