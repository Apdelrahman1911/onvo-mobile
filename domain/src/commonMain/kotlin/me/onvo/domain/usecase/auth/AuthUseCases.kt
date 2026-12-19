package me.onvo.domain.usecase.auth

import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult
import me.onvo.domain.feature.auth.AuthStrategy
import me.onvo.domain.feature.auth.SignupPayload
import me.onvo.domain.feature.profile.CurrentUser
import me.onvo.domain.repository.AuthRepository

/** Each use case does one thing per SPEC.md §6.S. */
class LoginUseCase(
    private val repo: AuthRepository,
) {
    suspend operator fun invoke(strategy: AuthStrategy): AppResult<CurrentUser, AppError> = repo.login(strategy)
}

class SignupUseCase(
    private val repo: AuthRepository,
) {
    suspend operator fun invoke(payload: SignupPayload): AppResult<CurrentUser, AppError> = repo.signup(payload)
}

class LogoutUseCase(
    private val repo: AuthRepository,
) {
    suspend operator fun invoke(): EmptyResult<AppError> = repo.logout()
}

class IsUserRegisteredUseCase(
    private val repo: AuthRepository,
) {
    suspend operator fun invoke(identifier: String): AppResult<Boolean, AppError> = repo.isUserRegistered(identifier)
}

class RequestPasswordResetUseCase(
    private val repo: AuthRepository,
) {
    suspend operator fun invoke(identifier: String): EmptyResult<AppError> = repo.requestPasswordReset(identifier)
}

class SubmitResetCodeUseCase(
    private val repo: AuthRepository,
) {
    suspend operator fun invoke(code: String): EmptyResult<AppError> = repo.submitResetCode(code)
}

class ChangePasswordUseCase(
    private val repo: AuthRepository,
) {
    suspend operator fun invoke(newPassword: String): EmptyResult<AppError> = repo.changePassword(newPassword)
}
