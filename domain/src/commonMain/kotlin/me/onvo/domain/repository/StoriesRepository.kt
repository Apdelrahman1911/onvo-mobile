package me.onvo.domain.repository

import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.stories.Story
import me.onvo.domain.feature.stories.StoryFeed
import me.onvo.domain.feature.stories.StoryViewersPage

interface StoriesRepository {
    suspend fun fetchStory(id: String): AppResult<Story?, AppError> =
        AppResult.failure(AppError.Network.ClientError(501, "Exact story unavailable"))

    suspend fun fetchStoriesFeed(cursor: PageCursor): AppResult<StoryFeed, AppError>

    suspend fun fetchStoryViews(
        storyId: String,
        cursor: PageCursor,
    ): AppResult<StoryViewersPage, AppError>

    suspend fun markViewed(storyId: String): EmptyResult<AppError>

    suspend fun like(storyId: String): EmptyResult<AppError>

    suspend fun unlike(storyId: String): EmptyResult<AppError>

    suspend fun delete(storyId: String): EmptyResult<AppError>

    suspend fun createStory(
        imageLocalPath: String,
        caption: String?,
    ): AppResult<Story, AppError>
}
