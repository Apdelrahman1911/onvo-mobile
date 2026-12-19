package me.onvo.ui.feature.stories

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import me.onvo.core.result.AppResult
import me.onvo.domain.feature.stories.Story
import me.onvo.domain.repository.StoriesRepository
import me.onvo.domain.repository.UserRepository
import me.onvo.platform.system.ImagePicker
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.koinInject

/**
 * Story-creation modal — RN parity (`screens/stories/AddStory.jsx:76-119`,
 * `components/stories/StoriesButtons.jsx:31-44`).
 *
 * Flow inversion: the user picks media FIRST, then the modal renders the picked
 * media full-screen via the same body the viewer uses, with a caption pill +
 * "Add Story" submit button at the bottom. Matches RN's `handleAddStory →
 * navigation.push('SingleStory') → AddStory.jsx render` chain.
 */
@Composable
fun AddStoryRoot(
    onClose: () -> Unit,
    // RN parity (`AddStory.jsx:65` `setSelf(image)`): hand the freshly-created story up so the shared
    // StoriesViewModel can show it in the home strip immediately. Wired in OnvoNavHost.
    onStoryCreated: (Story) -> Unit = {},
    storiesRepository: StoriesRepository = koinInject(),
    userRepository: UserRepository = koinInject(),
    imagePicker: ImagePicker = koinInject(),
    appScope: me.onvo.core.dispatcher.AppCoroutineScope = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var localPath by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // Cache the signed-in user's avatar+fullname for the StoriesHeader.
    var avatarUrl by remember { mutableStateOf<String?>(null) }
    var fullName by remember { mutableStateOf("You") }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        userRepository.currentUser.collect { cu ->
            cu?.user?.let { u ->
                avatarUrl = u.avatarUrl
                fullName = u.fullName.ifBlank { u.username.ifBlank { "You" } }
            }
        }
    }

    if (localPath == null) {
        // Step 1 — media picker. RN pops a system action sheet (`handleAddStory`)
        // before navigating; in KMP we render an explicit Camera / Library card so
        // the modal isn't an empty black surface while the OS picker is open.
        MediaPickerStep(
            // M14: a cancelled picker (gallery or camera) returns to this picker card
            // rather than abandoning the whole flow — the user backs out explicitly via
            // the card's close (X). Previously gallery-cancel called onClose() while
            // camera-cancel stayed, which was inconsistent and lost the flow on a mis-tap.
            onPickGallery = {
                scope.launch {
                    imagePicker.pickFromGallery()?.let { localPath = it }
                }
            },
            onPickCamera = {
                scope.launch {
                    imagePicker.pickFromCamera()?.let { localPath = it }
                }
            },
            onClose = onClose,
        )
    } else {
        // Step 2 — picked media rendered full-screen + caption + Add Story pill.
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AsyncImage(
                model = localPath,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )

            StoriesHeader(
                avatarUrl = avatarUrl,
                fullName = fullName,
                createdAt = null,
                stories = persistentListOf(Unit),
                activeIndex = 0,
                activeProgress = { 0f },
                onClose = onClose,
                showProgressSegments = false,
                modifier = Modifier.align(Alignment.TopCenter),
            )

            // Bottom: "Add Story" pill only (stories carry no caption). The vertical gradient
            // (transparent → rgba(0,0,0,0.75)) keeps the pill legible over bright images.
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)),
                        ),
                    ).padding(horizontal = 20.dp)
                    .padding(top = 60.dp, bottom = 50.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 50dp purple "Add Story" pill with trailing plus-icon glyph (RN parity).
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(OnvoTheme.colors.accent)
                        .clickable(enabled = !submitting, onClickLabel = "Add Story", role = Role.Button) {
                            submitting = true
                            error = null
                            val path = localPath ?: return@clickable
                            // App-scoped: the upload must not be cancelled if the modal is dismissed.
                            appScope.scope.launch {
                                val result = storiesRepository.createStory(path, caption = null)
                                // Hop to the UI scope for the result handling. onClose() pops the
                                // Nav3 back stack (a SnapshotStateList), which MUST only be mutated on
                                // the main thread: doing it from this Default-dispatched app scope let
                                // a recomposition observe the back stack mid-update (cleared but not
                                // yet re-filled) → "NavDisplay backstack cannot be empty". If the modal
                                // was already dismissed, [scope] is cancelled and this no-ops — correct,
                                // because the upload still completed on the app scope.
                                scope.launch {
                                    submitting = false
                                    when (result) {
                                        is AppResult.Success -> {
                                            // RN parity (`AddStory.jsx:65-67`): publish the created story
                                            // to the shared StoriesViewModel (setSelf) so it shows in the
                                            // home strip right away, then dismiss.
                                            onStoryCreated(result.value)
                                            onClose()
                                        }
                                        is AppResult.Failure -> error = "Couldn't post story."
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Add Story",
                        color = OnvoTheme.colors.onPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (submitting) {
                        Box(
                            Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 15.dp)
                                .size(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = OnvoTheme.colors.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        Text(
                            "+",
                            color = OnvoTheme.colors.onPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            modifier =
                                Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 15.dp),
                        )
                    }
                }
                error?.let { Text(it, color = OnvoTheme.colors.error) }
            }

            // Upload progress — RN parity (`stories.js:104-110` xhr.upload.onprogress).
            // The KMP repository does not yet expose a Flow<Float>, so we render an
            // indeterminate bar at the bottom while the request is in flight. This
            // gives users the "something is happening" affordance and leaves a clear
            // upgrade path: swap to `progress = { state.progress }` once the
            // repository surfaces the xhr-progress stream.
            if (submitting) {
                LinearProgressIndicator(
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp),
                    color = OnvoTheme.colors.accent,
                    trackColor = Color.White.copy(alpha = 0.15f),
                )
            }
        }
    }
}

/**
 * Standalone media-picker step shown before the user has selected an image.
 * RN does this via an OS action sheet; the KMP equivalent surfaces explicit
 * Camera + Library cards so we don't render an empty black surface while the
 * platform picker is opening.
 */
@Composable
private fun MediaPickerStep(
    onPickGallery: () -> Unit,
    onPickCamera: () -> Unit,
    onClose: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(OnvoTheme.colors.background),
    ) {
        // Top close — a real IconButton (Material Close) instead of a raw "×" glyph.
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Close",
                tint = OnvoTheme.colors.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }

        Column(
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text(
                "Pick media to share",
                style = OnvoTheme.typography.titleMedium,
                color = OnvoTheme.colors.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PickerCard(
                    icon = Icons.Filled.PhotoCamera,
                    label = "Camera",
                    onClick = onPickCamera,
                )
                PickerCard(
                    icon = Icons.Filled.Image,
                    label = "Library",
                    onClick = onPickGallery,
                )
            }
        }
    }
}

@Composable
private fun PickerCard(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .size(width = 130.dp, height = 130.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(OnvoTheme.colors.surface)
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(OnvoTheme.colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            // Brand-accent icon — echoes the "Add story" dashed ring + the submit pill.
            Icon(
                icon,
                contentDescription = null,
                tint = OnvoTheme.colors.accent,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            label,
            style = OnvoTheme.typography.titleSmall,
            color = OnvoTheme.colors.onSurface,
        )
    }
}
