package me.onvo.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import me.onvo.ui.theme.OnvoTheme

/** Shared navigation bar for tabs and pushed screens. */
@Composable
fun PagesHeader(
    title: String,
    modifier: Modifier = Modifier,
    avatarUrl: String? = null,
    onMenuClick: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    count: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Box(
        // background BEFORE statusBarsPadding so the black band fills under the status bar
        // (RN's seamless black top), while the title/avatar/actions sit BELOW the bar.
        modifier
            .fillMaxWidth()
            .background(OnvoTheme.colors.background)
            .statusBarsPadding()
            .height(56.dp),
    ) {
        // ─── Left slot: back chevron (pushed view) or drawer-toggle avatar. ───
        when {
            onBack != null ->
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = OnvoTheme.colors.onSurface,
                    )
                }
            onMenuClick != null ->
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 15.dp)
                        .size(50.dp)
                        .clickable(onClick = onMenuClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            // RN avatar placeholders use the light translucent fill (rgba(255,255,255,0.1)).
                            .background(OnvoTheme.colors.threadBorder),
                    ) {
                        if (avatarUrl != null) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = "Open menu",
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                            )
                        }
                    }
                }
        }

        // ─── Center: bold title (RN 18sp / 700), optional count prefix. ───
        Text(
            text = if (count != null) "$count $title" else title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = OnvoTheme.colors.onSurface,
            // M23: mark the screen title as a heading so screen readers can jump between
            // sections and announce it as the page heading.
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 88.dp).semantics { heading() },
        )

        // ─── Right slot: caller-supplied actions (gear / overflow). ───
        Row(
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )

        // ─── RN parity (`PagesHeader.jsx:126-127`): 0.5dp bottom hairline. ───
        HorizontalDivider(
            modifier = Modifier.align(Alignment.BottomCenter),
            thickness = 0.5.dp,
            // RN parity (`PagesHeader.jsx:126-127`): the bottom hairline is `lightBorder`
            // (rgba(255,255,255,0.1)), not the opaque #222 border.
            color = OnvoTheme.colors.threadBorder,
        )
    }
}
