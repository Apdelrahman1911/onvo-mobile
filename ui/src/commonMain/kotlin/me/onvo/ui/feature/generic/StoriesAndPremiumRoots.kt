package me.onvo.ui.feature.generic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Public
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import me.onvo.ui.common.onvoText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.onvo.presentation.feature.generic.PremiumViewModel
import me.onvo.presentation.feature.generic.ReportCategory
import me.onvo.presentation.feature.generic.ReportContract
import me.onvo.presentation.feature.generic.ReportViewModel
import me.onvo.presentation.feature.generic.StoriesViewModel
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun StoriesRoot(viewModel: StoriesViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.effect) { _ -> }

    Column(
        Modifier.fillMaxSize().background(OnvoTheme.colors.background).padding(OnvoTheme.spacing.lg),
    ) {
        Text("Stories", style = OnvoTheme.typography.displaySmall, color = OnvoTheme.colors.onSurface)
        Spacer(Modifier.height(OnvoTheme.spacing.lg))
        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md)) {
            items(state.feed.followedStories, key = { it.authorId }) { group ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(OnvoTheme.spacing.xs)) {
                    Box(
                        Modifier
                            .size(OnvoTheme.iconSizes.avatarLg)
                            .clip(CircleShape)
                            .background(if (group.hasUnviewed) OnvoTheme.colors.storyRing else OnvoTheme.colors.surfaceVariant),
                    )
                    Spacer(Modifier.height(OnvoTheme.spacing.xs))
                    Text(group.authorUsername, style = OnvoTheme.typography.caption, color = OnvoTheme.colors.onSurface)
                }
            }
        }
        Spacer(Modifier.height(OnvoTheme.spacing.lg))
        Text(
            "View stories in carousel by tapping a circle.",
            style = OnvoTheme.typography.caption,
            color = OnvoTheme.colors.onSurfaceVariant,
        )
    }
}

@Composable
fun PremiumRoot(
    onClose: () -> Unit,
    viewModel: PremiumViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Enter animation — fade + 30dp slide-up over 600ms (RN parity: modals/Premium.jsx Promotion).
    val visible = remember { Animatable(0f) }
    LaunchedEffect(Unit) { visible.animateTo(1f, tween(600)) }

    val features = premiumFeatures()

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF000000), Color(0xFF0E0E16)),
                ),
            ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 20.dp, bottom = 32.dp),
        ) {
            // ── Header: back button + centered "Premium" title + balancing spacer ──
            PremiumHeader(onClose = onClose)

            Spacer(Modifier.height(24.dp))

            // ── Animated content cluster: hero, benefits and subscription status ──
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = visible.value
                        translationY = (1f - visible.value) * 30.dp.toPx()
                    },
            ) {
                PremiumHero(isPlus = state.isPlus)

                Spacer(Modifier.height(32.dp))

                PremiumFeatureBullets(features = features)

                Spacer(Modifier.height(24.dp))

                Text(
                    when {
                        state.isLoading -> onvoText("Checking subscription…", "جارٍ التحقق من الاشتراك…")
                        state.loadFailed -> onvoText("Couldn’t refresh your subscription.", "تعذّر تحديث حالة الاشتراك.")
                        state.isPlus -> onvoText(
                            "Manage your subscription where you purchased it.",
                            "يمكنك إدارة اشتراكك من المكان الذي اشتريت منه الاشتراك.",
                        )
                        else -> onvoText("No active Plus subscription on this account.", "لا يوجد اشتراك بلس فعّال لهذا الحساب.")
                    },
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = viewModel::refresh,
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(onvoText("Refresh status", "تحديث الحالة"), color = Color.White)
                }
            }
        }
    }
}

private data class PremiumFeature(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
)

@Composable
private fun premiumFeatures() =
    kotlinx.collections.immutable.persistentListOf(
        PremiumFeature(Icons.AutoMirrored.Outlined.Undo, onvoText("Unsend questions", "سحب الأسئلة"),
            onvoText("Withdraw a question before it is answered.", "اسحب السؤال قبل الإجابة عنه.")),
        PremiumFeature(Icons.Outlined.DoneAll, onvoText("Read receipts", "إيصالات القراءة"),
            onvoText("See when your question has been read.", "اعرف متى تمت قراءة سؤالك.")),
        PremiumFeature(Icons.Outlined.Link, onvoText("Shared link preview", "معاينة الرابط"),
            onvoText("Choose a color and tagline for your links.", "اختر لونًا وعبارة لروابطك.")),
        PremiumFeature(Icons.Outlined.Public, onvoText("Sender hints", "تلميحات عن المرسل"),
            onvoText("See an approximate region when available.", "اعرف المنطقة التقريبية عندما تكون متاحة.")),
    )

@Composable
private fun PremiumHeader(onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // RN parity (`Promotion.jsx:101-107`): a 44dp bordered translucent circle with a white
        // back-arrow glyph (not a 36dp filled circle + "←" text).
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                .background(Color(0x33FFFFFF))
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            "onvo Plus",
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.size(44.dp))
    }
}

@Composable
private fun PremiumHero(isPlus: Boolean) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(Color(0xFFFFFFFF)),
            contentAlignment = Alignment.Center,
        ) {
            // RN parity (`modals/Premium.jsx`): king crown icon. Falls back to
            // the Unicode glyph when LocalQrHubIcons isn't supplied (tests).
            val premiumKing =
                me.onvo.ui.feature.misc.LocalQrHubIcons.current
                    ?.premiumKing
            if (premiumKing != null) {
                androidx.compose.foundation.Image(
                    painter =
                        org.jetbrains.compose.resources
                            .painterResource(premiumKing),
                    contentDescription = "onvo Plus",
                    // Migrated king PNG is a black glyph; tint the brand premium colour so the crown
                    // is visible (RN shows it in the premium accent, not as a bare black icon).
                    colorFilter =
                        androidx.compose.ui.graphics.ColorFilter
                            .tint(OnvoTheme.colors.premium),
                    modifier = Modifier.size(40.dp),
                )
            } else {
                Text("👑", fontSize = 40.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "onvo Plus",
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (isPlus) {
                onvoText("Plus is active on this account.", "بلس مفعّل على هذا الحساب.")
            } else {
                onvoText("More options for your inbox and profile.", "خيارات إضافية لصندوق الوارد والملف الشخصي.")
            },
            // M34: RN subhead is white@0.8 (PremiumContent.jsx:284 / Promotion.jsx:281).
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PremiumFeatureBullets(features: kotlinx.collections.immutable.ImmutableList<PremiumFeature>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        features.forEach { feature ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xBF191919))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0x339C96FF)),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(feature.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        feature.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        feature.subtitle,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                    )
                }
                // RN `FeatureItem.jsx` trailing "included" check.
                androidx.compose.material3.Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF9C96FF),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * RN parity (`components/draggable-menus/ReportDialog.jsx:37-141`).
 *
 * Renders the four-category radio list, the multiline reason field with the
 * RN-canonical 500-char hard cap, a `len/500` counter, and Submit/Cancel
 * buttons. Submit is gated on a selected category AND a non-blank reason —
 * matching RN's `(!selectedCategory || !message.trim())` guard in
 * `ReportDialog.jsx:135-141`.
 *
 * RN copy was lifted from `messages.report.categories.*` translations; the
 * fall-back English strings are the same defaults the JSX file ships.
 */
@Composable
fun ReportRoot(
    targetId: String,
    targetType: me.onvo.domain.repository.ReportTarget = me.onvo.domain.repository.ReportTarget.Message,
    onClose: () -> Unit,
    viewModel: ReportViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            ReportContract.Effect.Submitted -> onClose()
            is ReportContract.Effect.ShowError ->
                scope.launch { snackbarHostState.showSnackbar("Couldn't send report — try again") }
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(OnvoTheme.colors.background)
            .verticalScroll(rememberScrollState())
            .padding(OnvoTheme.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
    ) {
        Text(
            "Report content",
            style = OnvoTheme.typography.displaySmall,
            color = OnvoTheme.colors.onSurface,
        )
        Text(
            "Tell us why you're reporting this content.",
            style = OnvoTheme.typography.bodyMedium,
            color = OnvoTheme.colors.onSurfaceVariant,
        )

        // ─── 4-category radio list (RN order). ────────────────────────────────
        ReportCategory.entries.forEach { category ->
            ReportCategoryRow(
                category = category,
                selected = state.category == category,
                onClick = { viewModel.onIntent(ReportContract.Intent.CategoryChanged(category)) },
            )
        }

        // ─── Free-text reason + counter. ──────────────────────────────────────
        OutlinedTextField(
            state.reason,
            onValueChange = { viewModel.onIntent(ReportContract.Intent.ReasonChanged(it)) },
            label = { Text("Additional details") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 4,
        )
        Text(
            // RN parity (`ReportDialog.jsx:117`): `{message.length}/500`, right-aligned.
            "${state.reason.length}/${ReportContract.State.MAX_REASON_LENGTH}",
            color = OnvoTheme.colors.onSurfaceVariant,
            style = OnvoTheme.typography.bodySmall,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = { viewModel.onIntent(ReportContract.Intent.Submit(targetId, targetType)) },
            // RN parity (`ReportDialog.jsx:135`):
            //   `disabled={!selectedCategory || !message.trim()}`
            enabled =
                !state.isSubmitting &&
                    state.category != null &&
                    state.reason.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Submit report") }
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
    // Snackbar overlay so a failed report submission is surfaced (was a silent no-op).
    Box(Modifier.fillMaxSize()) {
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }
}

/**
 * One radio row in [ReportRoot]. RN renders an icon + title + description; we
 * use a Material3 `RadioButton` as the leading element and the title/desc
 * pair as the rest of the row, with a brand-tinted background when selected.
 */
@Composable
private fun ReportCategoryRow(
    category: ReportCategory,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val title =
        when (category) {
            ReportCategory.Violence -> "Violence or Harassment"
            ReportCategory.Spam -> "Spam or Misleading"
            ReportCategory.Inappropriate -> "Inappropriate Content"
            ReportCategory.Other -> "Other"
        }
    val description =
        when (category) {
            ReportCategory.Violence -> "Threatening, bullying, or harassing content"
            ReportCategory.Spam -> "Spam, scams, or misleading content"
            ReportCategory.Inappropriate -> "Adult, offensive, or inappropriate content"
            ReportCategory.Other -> "Other issues not listed above"
        }
    val accent = OnvoTheme.colors.accent
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.15f) else OnvoTheme.colors.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(OnvoTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
    ) {
        androidx.compose.material3.RadioButton(
            selected = selected,
            onClick = onClick,
            colors =
                androidx.compose.material3.RadioButtonDefaults.colors(
                    selectedColor = accent,
                    unselectedColor = OnvoTheme.colors.onSurfaceVariant,
                ),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                color = OnvoTheme.colors.onSurface,
                style = OnvoTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                description,
                color = OnvoTheme.colors.onSurfaceVariant,
                style = OnvoTheme.typography.bodySmall,
            )
        }
    }
}
