package me.onvo.ui.feature.qr

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import kotlinx.coroutines.launch
import me.onvo.domain.repository.UserRepository
import me.onvo.platform.system.GallerySaver
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.koinInject

/**
 * RN reference: `components/web-id/QRCode.jsx`. Renders the public-profile QR
 * card screen that pairs the user's QR code with a "What's coming" feature
 * list and a Download CTA.
 *
 * Structure (matches RN top-to-bottom):
 *  1. Header strip — close-X (24sp) on the leading edge, "Your QR" title
 *     (18sp bold) centered.
 *  2. Card surface — `r=20` rounded translucent blur container holding the QR
 *     code and a circular avatar bubble at its right edge. RN ships only the
 *     `CustomPieces` style (the other 11 imports in `QRCode.jsx:11-21` are
 *     commented out), so this card is a single non-styleable surface. The
 *     actual QR encoding requires `react-native-qrcode-styled` in RN; KMP
 *     has no equivalent library on the classpath today (`libs.versions.toml`
 *     contains no QR generator), so we render a placeholder square with the
 *     profile URL text. A real encoder can be dropped in later behind the
 *     same Box.
 *  3. "What's coming" divider section with four bullet rows (RN:
 *     `webId.sections.{first,secound,third,fourd}`). Each row is a checkmark
 *     glyph + short copy.
 *  4. Download pill at the bottom — full-width white pill with a leading
 *     download arrow glyph and "Download QR" label. RN's
 *     [`expo-file-system`/`expo-media-library`] save path doesn't have a
 *     direct KMP analogue yet; tapping is wired to [onDownloadClicked] for
 *     the caller to surface a snackbar / route to a save flow when KMP
 *     gains a platform writer.
 *
 * Routing: reachable via the [me.onvo.ui.navigation.QrCard] route, currently
 * pushed from the [me.onvo.ui.feature.misc.QrIdentityRoot] hub's avatar bubble
 * (RN swaps between hub and card via tab swipe; KMP collapses it to a tap on
 * the avatar since we don't ship the swipe pager).
 */
@Composable
fun QrCardRoot(
    onClose: () -> Unit,
    userRepository: UserRepository = koinInject(),
    gallerySaver: GallerySaver = koinInject(),
) {
    val currentUser by userRepository.currentUser.collectAsStateWithLifecycle(initialValue = null)
    val username = currentUser?.user?.username.orEmpty()
    val avatarUrl = currentUser?.user?.avatarUrl

    // One QR painter, shared by the on-screen Image and the "Download" action (which
    // re-renders it off-screen at full resolution and saves the PNG to the gallery).
    val qrPainter = if (username.isNotBlank()) rememberQrCodePainter("https://onvo.me/$username") else null
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    Box(Modifier.fillMaxSize().background(OnvoTheme.colors.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ─── Header strip ────────────────────────────────────────────
            Spacer(Modifier.height(50.dp))
            Box(Modifier.fillMaxWidth().height(40.dp)) {
                Text(
                    "✕",
                    color = OnvoTheme.colors.onSurface,
                    fontSize = 22.sp,
                    modifier =
                        Modifier
                            .align(Alignment.CenterStart)
                            .minimumInteractiveComponentSize()
                            .clickable(onClickLabel = "Close", role = Role.Button, onClick = onClose)
                            .padding(8.dp),
                )
                Text(
                    "Your QR",
                    color = OnvoTheme.colors.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    // M23: screen title marked as a heading for screen-reader navigation.
                    modifier = Modifier.align(Alignment.Center).semantics { heading() },
                )
            }
            Spacer(Modifier.height(35.dp))

            // ─── QR card surface ─────────────────────────────────────────
            // RN renders the QR on a 1:1 frosted-blur background with the user
            // avatar pinned at the right edge. The QR itself is a real scannable
            // code (qrose); the "Download" CTA re-renders it off-screen and saves.
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.6f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier.fillMaxSize().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // QR slot — real encoder (qrose). Payload = the public profile URL.
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (qrPainter != null) {
                            Image(
                                painter = qrPainter,
                                contentDescription = "QR code for @$username",
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = "QR unavailable",
                                color = Color.Black.copy(alpha = 0.6f),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    Spacer(Modifier.size(12.dp))
                    // Trailing avatar bubble.
                    Box(
                        Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            // RN parity: trailing avatar bubble is white @10%.
                            .background(Color.White.copy(alpha = 0.1f)),
                    ) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = currentUser?.user?.username?.let { "Avatar for @$it" },
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // ─── "What's coming" gradient line + label ───────────────────
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GradientLine(Modifier.weight(1f).padding(end = 18.dp))
                Text(
                    "What's coming",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 16.sp,
                )
                GradientLine(Modifier.weight(1f).padding(start = 18.dp))
            }

            Spacer(Modifier.height(10.dp))
            // RN copy: `webId.sections.{first, secound, third, fourd}`.
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CheckRow("Share your profile in a single scan")
                CheckRow("Quickly add friends in person")
                CheckRow("Connect across apps via your ONVO QR")
                CheckRow("Unlock styled QR codes with ONVO Plus")
            }

            Spacer(Modifier.weight(1f))

            // ─── Download CTA pill ───────────────────────────────────────
            // RN parity (`QRCode.jsx:134,141`): one-shot — after a successful save the button disables
            // and the glyph swaps to a check.
            var downloaded by remember { mutableStateOf(false) }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .background(Color.White)
                    .clickable(
                        enabled = qrPainter != null && !downloaded,
                        onClickLabel = "Download QR",
                        role = Role.Button,
                    ) {
                        val painter = qrPainter ?: return@clickable
                        scope.launch {
                            val png = painter.renderToPngBytes()
                            val saved = png != null && gallerySaver.savePng(png, "onvo-qr-$username") != null
                            // M13: distinguish encode failure from write failure, and never
                            // surface the raw saved path/URI to the user.
                            val message =
                                when {
                                    png == null -> "Couldn't generate the QR image."
                                    !saved -> "Couldn't save the QR code to your gallery."
                                    else -> "QR code saved to your gallery."
                                }
                            if (saved) downloaded = true
                            snackbarHostState.showSnackbar(message)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(if (downloaded) "✓" else "⤓", color = Color.Black, fontSize = 22.sp)
                    Spacer(Modifier.size(8.dp))
                    Text(
                        // RN parity (`QRCode.jsx:134-145`): only the icon swaps to a check after a
                        // successful save — the label stays "Download QR".
                        "Download QR",
                        color = Color.Black,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                    )
                }
            }
            Spacer(Modifier.height(45.dp))
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 110.dp),
        )
    }
}

/**
 * RN parity (`content.gradientLine`): 0.5-dp tall white-50%-alpha line used as
 * a flanking divider for the "What's coming" label.
 */
@Composable
private fun GradientLine(modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(0.5.dp)
            .background(
                Brush.horizontalGradient(
                    colors =
                        listOf(
                            Color.White.copy(alpha = 0f),
                            Color.White.copy(alpha = 0.5f),
                            Color.White.copy(alpha = 0f),
                        ),
                ),
            ),
    )
}

/**
 * RN parity (`content.section`): a checkmark glyph followed by the section
 * copy at white 100%.
 */
@Composable
private fun CheckRow(text: String) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("✓", color = Color.White, fontSize = 18.sp)
        Spacer(Modifier.size(8.dp))
        Text(
            text,
            color = Color.White,
            fontSize = 14.sp,
            modifier = Modifier.padding(end = 20.dp),
        )
    }
}
