package me.onvo.presentation.feature.home

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import me.onvo.core.ui.UiText
import me.onvo.domain.feature.feed.Post

interface HomeContract {
    data class State(
        val isLoading: Boolean = false,
        val isRefreshing: Boolean = false,
        val isLoadingMore: Boolean = false,
        val posts: ImmutableList<Post> = persistentListOf(),
        val hasMore: Boolean = false,
        val error: UiText? = null,
        val isTrending: Boolean = false,
    )

    sealed interface Intent {
        data class VisiblePosts(val ids: Set<String>) : Intent

        data object Refresh : Intent

        data object LoadMore : Intent

        data class PostClicked(
            val postId: String,
        ) : Intent

        data class AuthorClicked(
            val userId: String,
        ) : Intent

        data class LikeToggled(
            val postId: String,
        ) : Intent

        data class BookmarkToggled(
            val postId: String,
        ) : Intent

        /** RN parity (`RepostMenu.jsx`): the "Repost"/"Undo repost" row in the repost menu. */
        data class RepostToggled(
            val postId: String,
        ) : Intent

        /** RN parity (`PostFooter.jsx:121-128`): tap on the send-message icon opens the share sheet. */
        data class ShareClicked(
            val postId: String,
        ) : Intent

        data object ComposeClicked : Intent
    }

    sealed interface Effect {
        data class NavigateToPostDetails(
            val postId: String,
        ) : Effect

        data class NavigateToProfile(
            val userId: String,
        ) : Effect

        data object NavigateToCompose : Effect

        /** RN's share-sheet doesn't have a KMP destination yet — surfaced as an effect so the
         *  navigator can wire it later (no-op or `ShowShareSheet`) without a contract change. */
        data class ShowShareSheet(
            val postId: String,
        ) : Effect

        data class ShowError(
            val message: UiText,
        ) : Effect
    }
}
