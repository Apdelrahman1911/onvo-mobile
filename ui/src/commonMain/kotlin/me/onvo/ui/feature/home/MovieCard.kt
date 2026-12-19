package me.onvo.ui.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.floor
import me.onvo.domain.feature.feed.MoviePreview
import me.onvo.ui.theme.OnvoTheme
import org.jetbrains.compose.resources.painterResource

/**
 * Movie / series preview card.
 *
 * RN parity (`components/media-pages/MoviesLayout.jsx`): a min-175dp, 15dp-radius,
 * 1dp-bordered card with the backdrop behind an 85%-black overlay; a 60×90 poster,
 * the title (2 lines), a `floor(rate*10)% · (raters) TMDB` rating row, a runtime /
 * episode-count row, then a top-bordered footer with the synopsis and a "View" pill.
 *
 * The "View" action opens the movie title-detail screen, which is a deferred
 * (provider-gated) feature — so the pill renders only when [onViewClicked] is
 * supplied. RN's decorative rotated TMDB title-logo is intentionally omitted.
 */
@Composable
fun MovieCard(
    movie: MoviePreview,
    modifier: Modifier = Modifier,
    onViewClicked: (() -> Unit)? = null,
) {
    Box(
        modifier
            .fillMaxWidth()
            // RN cards are full-width on mobile. On wide screens (Desktop) cap the width to a
            // mobile-like card width so it keeps card-like proportions instead of a long rectangle.
            .widthIn(max = 380.dp)
            .heightIn(min = 175.dp)
            .clip(RoundedCornerShape(15.dp))
            // RN parity (`MoviesLayout.jsx`): card border is the light translucent line (rgba(255,255,255,0.1)).
            // (The card's text stays white — it sits on the dark backdrop+overlay, not a theme surface.)
            .border(1.dp, OnvoTheme.colors.threadBorder, RoundedCornerShape(15.dp)),
    ) {
        // Background layer: backdrop image + 85% black overlay. Wrapped in ONE matchParentSize box
        // (sized to the card) so the overlay is unambiguously drawn ON TOP of the image and both
        // fill the full card height (RN `backgroundMovie` + `backOverlay`).
        Box(Modifier.matchParentSize()) {
            if (movie.backdropUrl != null) {
                // M16: the backdrop sits behind an 85% black overlay, so its detail is barely
                // visible — decode at a modest cap instead of full source resolution.
                val platformContext = coil3.compose.LocalPlatformContext.current
                val backdropRequest =
                    remember(movie.backdropUrl) {
                        coil3.request
                            .ImageRequest
                            .Builder(platformContext)
                            .data(movie.backdropUrl)
                            .size(512, 512)
                            .build()
                    }
                AsyncImage(
                    model = backdropRequest,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            // 85% black overlay (RN `backOverlay`), drawn over the backdrop.
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)))
        }

        Column(Modifier.fillMaxWidth().padding(15.dp)) {
            // Content row (poster + info). The rotated logo is overlaid here and centred VERTICALLY
            // within this row — i.e. midway between the card top and the footer divider — with NO
            // hardcoded vertical padding, so it sits the same way on every screen size.
            Box(Modifier.fillMaxWidth()) {
                // RN `logoConatiner`/`backgroundLogo`: title logo rotated -90° on the right, drawn
                // behind the content. A SQUARE box + ContentScale.Fit normalises its size across the
                // backend's varying logo dimensions (upscaling low-res sources) to a consistent ~90dp.
                if (!movie.logoUrl.isNullOrBlank() && (movie.logoWidth ?: 0) > 0 && (movie.logoHeight ?: 0) > 0) {
                    AsyncImage(
                        model = movie.logoUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.align(Alignment.CenterEnd).size(90.dp).rotate(-90f),
                    )
                }
                Row(Modifier.fillMaxWidth()) {
                    AsyncImage(
                        model = movie.posterUrl,
                        contentDescription = null,
                        modifier =
                            Modifier
                                .size(width = 60.dp, height = 90.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(OnvoTheme.colors.threadBorder),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.width(15.dp))
                    // RN `movieTitle paddingRight:100` — keep the text column clear of the vertical logo.
                    Column(Modifier.weight(1f).padding(end = 48.dp)) {
                        Text(
                            movie.title,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            // RN `movieTitle marginTop:10` — nudge the title down to align beside the poster.
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        // Rating row: `floor(|rate*10|)% · (raters) TMDB`.
                        Row(
                            Modifier.padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${floor(abs(movie.rate * 10)).toInt()}%",
                                color = Color.White,
                                fontSize = 13.sp,
                            )
                            Box(
                                Modifier
                                    .padding(horizontal = 6.dp)
                                    .size(3.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.35f)),
                            )
                            Text(
                                "(${formatCompact(movie.raters)})",
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 13.sp,
                            )
                            val tmdbLogo = LocalPostFooterIcons.current?.tmdbLogo
                            if (tmdbLogo != null) {
                                // RN `<TMDBLogo width=24 height=12 />` — the gradient TMDB wordmark asset.
                                Image(
                                    painter = painterResource(tmdbLogo),
                                    contentDescription = "TMDB",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.padding(start = 6.dp).size(width = 28.dp, height = 14.dp),
                                )
                            } else {
                                Text(
                                    "TMDB",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                        // Runtime / episodes row.
                        val timeText =
                            if (movie.type == "series") {
                                movie.episodesCount?.let { "$it Episodes" }
                            } else {
                                formatRuntime(movie.runtimeMinutes)
                            }
                        if (timeText != null) {
                            // RN `timeWrapper` (opacity 0.5): runtime/episode glyph + label.
                            val footerIcons = LocalPostFooterIcons.current
                            val timeIcon =
                                if (movie.type == "series") footerIcons?.movieEpisodes else footerIcons?.movieRuntime
                            Row(
                                modifier = Modifier.padding(top = 8.dp).alpha(0.5f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (timeIcon != null) {
                                    Image(
                                        painter = painterResource(timeIcon),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(Color.White),
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                }
                                Text(
                                    timeText,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(
                color = OnvoTheme.colors.threadBorder,
                modifier = Modifier.padding(top = 15.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (movie.overview.isNotBlank()) {
                    Text(
                        movie.overview,
                        color = Color.White,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        // RN `footerText paddingRight:80` — clear the vertical logo / View pill.
                        modifier = Modifier.weight(1f).padding(end = 72.dp),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (onViewClicked != null) {
                    Box(
                        Modifier
                            .padding(start = 10.dp)
                            .height(35.dp)
                            .width(70.dp)
                            .clip(RoundedCornerShape(50))
                            .background(OnvoTheme.colors.threadBorder)
                            .clickable(onClick = onViewClicked),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("View", color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

/** RN `MoviesLayout.formatRuntime`: minutes → `"Xhr Ymin"`. Null when unknown. */
private fun formatRuntime(minutes: Int?): String? {
    if (minutes == null || minutes <= 0) return null
    val hours = minutes / 60
    val mins = minutes % 60
    return buildString {
        if (hours > 0) append("${hours}hr ")
        if (mins > 0) append("${mins}min")
    }.trim().ifBlank { null }
}

/** RN `MoviesLayout.formatNumber`: 1.2K / 3.4M / 1.0B abbreviation for vote counts. */
private fun formatCompact(n: Int): String = when {
    n < 1_000 -> n.toString()
    n < 1_000_000 -> "${oneDecimal(n / 1_000.0)}K"
    n < 1_000_000_000 -> "${oneDecimal(n / 1_000_000.0)}M"
    else -> "${oneDecimal(n / 1_000_000_000.0)}B"
}

private fun oneDecimal(v: Double): String {
    val scaled = (v * 10).toLong()
    return "${scaled / 10}.${scaled % 10}"
}
