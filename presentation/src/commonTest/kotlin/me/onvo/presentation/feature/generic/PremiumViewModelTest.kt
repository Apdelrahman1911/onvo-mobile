package me.onvo.presentation.feature.generic

import androidx.lifecycle.viewModelScope
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlinx.coroutines.flow.MutableStateFlow
import me.onvo.presentation.feature.profile.currentUser
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.domain.feature.profile.CurrentUser
import me.onvo.domain.repository.UserRepository
import me.onvo.presentation.feature.profile.CollectionDispatchers
import me.onvo.presentation.feature.profile.PeopleRepositoryFake

@OptIn(ExperimentalCoroutinesApi::class)
class PremiumViewModelTest {
    @Test fun plusFollowsTheSignedInAccountAndClearsOnSignOut() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val free = currentUser("11")
        val users = MutableStateFlow<CurrentUser?>(free.copy(permissions = free.permissions.copy(isPlusSubscriber = true)))
        val account = object : UserRepository by PeopleRepositoryFake() {
            override val currentUser = users
            override suspend fun fetchCurrentUser(): AppResult<CurrentUser, AppError> = AppResult.success(users.value!!)
        }
        val model = PremiumViewModel(account, CollectionDispatchers(dispatcher))
        try {
            assertTrue(model.state.value.isPlus)
            users.value = null
            assertFalse(model.state.value.isPlus)
            users.value = currentUser("12")
            model.refresh()
            assertFalse(model.state.value.isPlus)
            assertFalse(model.state.value.loadFailed)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test fun failedStatusCanRetryWithoutGrantingPlus() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        var requests = 0
        val account = object : UserRepository by PeopleRepositoryFake() {
            override suspend fun fetchCurrentUser(): AppResult<CurrentUser, AppError> {
                requests++
                return AppResult.failure(AppError.Network.NoConnection())
            }
        }
        val model = PremiumViewModel(account, CollectionDispatchers(dispatcher))
        try {
            model.refresh()
            assertEquals(2, requests)
            assertFalse(model.state.value.isLoading)
            assertTrue(model.state.value.loadFailed)
            assertFalse(model.state.value.isPlus)
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
