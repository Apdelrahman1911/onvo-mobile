package me.onvo.ui.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.onvo.domain.feature.profile.User
import me.onvo.presentation.feature.search.SearchContract
import me.onvo.presentation.feature.search.SearchViewModel
import me.onvo.ui.common.onvoText
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.common.UserRow
import me.onvo.ui.common.UserSkeletonRow
import me.onvo.ui.theme.OnvoTheme
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SearchRoot(
    onProfileClicked: (String) -> Unit,
    viewModel: SearchViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val interactions = org.koin.compose.koinInject<me.onvo.domain.feature.feed.PostInteractionStore>()
    val followError = onvoText("Could not update follow status. Please try again.", "تعذّر تحديث المتابعة. حاول مرة أخرى.")
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            is SearchContract.Effect.NavigateToProfile -> onProfileClicked(effect.userId)
            SearchContract.Effect.FollowFailed -> scope.launch { snackbar.showSnackbar(followError) }
            SearchContract.Effect.FollowUpdated -> interactions.relationshipsChanged()
        }
    }
    Box(Modifier.fillMaxSize()) {
        SearchScreen(state, viewModel::onIntent)
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).padding(OnvoTheme.spacing.lg))
    }
}

@Composable
private fun SearchScreen(
    state: SearchContract.State,
    onIntent: (SearchContract.Intent) -> Unit,
) {
    // RN parity (`SearchScreen.jsx:121-123`): the screen body is wrapped in a
    // `TouchableButton onPressIn={Keyboard.dismiss}` so taps anywhere outside
    // the text input dismiss the keyboard. We mirror that with a
    // `Modifier.clickable` on the outer Column that calls
    // `LocalSoftwareKeyboardController.current?.hide()`. Desktop has no
    // software keyboard so the controller is `null` there — the call becomes a
    // safe no-op. We pass an empty `indication = null` interaction so taps
    // don't draw the default ripple all over the screen background.
    val keyboard = LocalSoftwareKeyboardController.current
    val dismissInteraction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxSize()
            .background(OnvoTheme.colors.background)
            .clickable(
                interactionSource = dismissInteraction,
                indication = null,
                onClick = { keyboard?.hide() },
            ).padding(OnvoTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
    ) {
        // RN parity (`SearchScreen.jsx:37-57` + styles 127-158):
        //  - outer container height 40, paddingHorizontal 60
        //  - inner pill `lightBorder` bg (rgba(255,255,255,0.1) dark / 0.075 light)
        //    + borderRadius 50, centered content
        //  - 20dp tinted magnifier absolutely positioned `marginLeft:-50`
        //    inside the pill, hidden once the user types (`placeholderContainer
        //    opacity:0`)
        //  - placeholder text "Search" centered, `colors.placeholder`
        //  - single-line `TextInput` centered text
        // Material `OutlinedTextField` + floating label has no RN counterpart
        // and was replaced by this hand-rolled pill via task #115.
        SearchPillInput(
            query = state.query,
            onQueryChange = { onIntent(SearchContract.Intent.QueryChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
        )

        when {
            state.isLoading ->
                LazyColumn(Modifier.fillMaxWidth()) {
                    items(6) { UserSkeletonRow() }
                }
            // RN parity (`SearchScreen.jsx:96-103`): RN renders nothing until
            // results arrive — there is no "Suggested users" panel. The empty
            // query state therefore renders nothing on purpose. When a query
            // is typed but the API returns no users, we show a subtle one-line
            // hint (RN would also render nothing, but the hint is a small KMP
            // affordance and not a chrome delta the parity audit flags).
            state.query.isEmpty() -> Unit
            state.results.isEmpty() ->
                Box(
                    Modifier.fillMaxWidth().padding(OnvoTheme.spacing.xl),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "No results for \"${state.query}\"",
                        color = OnvoTheme.colors.onSurfaceVariant,
                    )
                }
            else -> UserList(state.results, state.pendingFollowIds, onIntent)
        }
    }
}

/**
 * Pill-shaped search input matching RN `screens/tabs/SearchScreen.jsx:37-57`.
 *
 * Built on `BasicTextField` (NOT `OutlinedTextField` / `TextField`) because RN
 * has no Material floating-label affordance — the input is just a centered
 * single-line text box inside a pill background with an absolutely-positioned
 * magnifier glyph that hides itself when the user starts typing.
 */
@Composable
private fun SearchPillInput(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val icons = LocalSearchIcons.current
    val pillColor = OnvoTheme.colors.threadBorder
    val placeholderColor = OnvoTheme.colors.onSurfaceMuted
    val textColor = OnvoTheme.colors.onSurface
    Box(
        modifier
            .height(40.dp)
            .background(pillColor, RoundedCornerShape(50)),
        contentAlignment = Alignment.Center,
    ) {
        // Empty (placeholder) state: 20dp magnifier centered + "Search" label.
        // RN sets `placeholderContainer.opacity = 0` once any text is typed so
        // the magnifier disappears — we mirror that by branching on query.
        if (query.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 60.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    text = "Search",
                    textColor = placeholderColor,
                    iconTint = placeholderColor,
                    iconRes = icons?.magnifier,
                )
            }
        }
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle =
                TextStyle(
                    color = textColor,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            cursorBrush =
                androidx.compose.ui.graphics
                    .SolidColor(textColor),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(PaddingValues(horizontal = 60.dp)),
        )
    }
}

/**
 * Inline magnifier + placeholder row. Kept private because it's only the
 * empty-state placeholder for [SearchPillInput] — the actual `BasicTextField`
 * is rendered separately so its caret/text-cursor lifecycle isn't tied to the
 * placeholder visibility branch.
 */
@Composable
private fun Row(
    text: String,
    textColor: androidx.compose.ui.graphics.Color,
    iconTint: androidx.compose.ui.graphics.Color,
    iconRes: org.jetbrains.compose.resources.DrawableResource?,
) {
    androidx.compose.foundation.layout.Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (iconRes != null) {
            androidx.compose.foundation.Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                colorFilter = ColorFilter.tint(iconTint),
                modifier = Modifier.size(20.dp),
            )
        } else {
            // Fallback when no migrated icon is wired (e.g. previews / tests):
            // Unicode magnifier so the placeholder still reads correctly.
            Text("🔍", color = iconTint, fontSize = 14.sp)
        }
        Text(text, color = textColor, fontSize = 14.sp)
    }
}

@Composable
private fun UserList(
    users: kotlinx.collections.immutable.ImmutableList<User>,
    pendingFollowIds: Set<String>,
    onIntent: (SearchContract.Intent) -> Unit,
) {
    LazyColumn(Modifier.fillMaxWidth()) {
        items(users, key = { it.id }) { user ->
            UserRow(
                user = user,
                onClick = { onIntent(SearchContract.Intent.UserClicked(user.id)) },
                // RN parity (`SearchList.jsx`): result rows show the bio + a Follow button.
                subtitle = user.bio.takeIf { it.isNotBlank() },
                trailing = {
                    SearchFollowButton(
                        isFollowing = user.isFollowing,
                        requested = user.followRequested,
                        pending = user.id in pendingFollowIds,
                        onClick = { onIntent(SearchContract.Intent.FollowToggled(user.id)) },
                    )
                },
            )
        }
    }
}

/** Compact Follow / Following pill for a search result row (RN `SearchList.jsx`). */
@Composable
private fun SearchFollowButton(
    isFollowing: Boolean,
    requested: Boolean,
    pending: Boolean,
    onClick: () -> Unit,
) {
    val label = when {
        pending -> onvoText("Updating…", "جارٍ التحديث…")
        requested -> onvoText("Requested", "تم الطلب")
        isFollowing -> onvoText("Following", "تتابعه")
        else -> onvoText("Follow", "متابعة")
    }
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(if (isFollowing) OnvoTheme.colors.followingContainer else OnvoTheme.colors.primary)
            .clickable(
                enabled = !pending,
                onClickLabel = if (requested) onvoText("Cancel request", "إلغاء الطلب") else if (isFollowing) onvoText("Unfollow", "إلغاء المتابعة") else onvoText("Follow", "متابعة"),
                role = Role.Button,
                onClick = onClick,
            ).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (isFollowing) OnvoTheme.colors.onFollowingContainer else OnvoTheme.colors.background,
            fontSize = 13.sp,
        )
    }
}
