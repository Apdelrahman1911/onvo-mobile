package me.onvo.core.result

import me.onvo.core.error.AppError

/**
 * Typed result wrapper. Replaces stdlib [kotlin.Result] across module boundaries
 * per SPEC.md §10/§19.
 *
 * @param T success value type
 * @param E error type, must extend [AppError]
 */
sealed interface AppResult<out T, out E : AppError> {
    data class Success<out T>(
        val value: T,
    ) : AppResult<T, Nothing>

    data class Failure<out E : AppError>(
        val error: E,
    ) : AppResult<Nothing, E>

    companion object {
        fun <T> success(value: T): AppResult<T, Nothing> = Success(value)

        fun <E : AppError> failure(error: E): AppResult<Nothing, E> = Failure(error)
    }
}

/** Alias used when no payload is needed on success (e.g. logout, mark-as-read). */
typealias EmptyResult<E> = AppResult<Unit, E>

// ---------- Operators ----------

inline fun <T, E : AppError, R> AppResult<T, E>.map(transform: (T) -> R): AppResult<R, E> = when (this) {
    is AppResult.Success -> AppResult.Success(transform(value))
    is AppResult.Failure -> this
}

inline fun <T, E : AppError, E2 : AppError> AppResult<T, E>.mapError(transform: (E) -> E2): AppResult<T, E2> = when (this) {
    is AppResult.Success -> this
    is AppResult.Failure -> AppResult.Failure(transform(error))
}

inline fun <T, E : AppError> AppResult<T, E>.onSuccess(action: (T) -> Unit): AppResult<T, E> {
    if (this is AppResult.Success) action(value)
    return this
}

inline fun <T, E : AppError> AppResult<T, E>.onFailure(action: (E) -> Unit): AppResult<T, E> {
    if (this is AppResult.Failure) action(error)
    return this
}

inline fun <T, E : AppError, R> AppResult<T, E>.fold(
    onSuccess: (T) -> R,
    onFailure: (E) -> R,
): R = when (this) {
    is AppResult.Success -> onSuccess(value)
    is AppResult.Failure -> onFailure(error)
}

inline fun <T, E : AppError, R, E2 : AppError> AppResult<T, E>.flatMap(transform: (T) -> AppResult<R, E2>): AppResult<R, AppError> =
    when (this) {
        is AppResult.Success -> transform(value)
        is AppResult.Failure -> AppResult.Failure(error)
    }

fun <T, E : AppError> AppResult<T, E>.getOrNull(): T? = (this as? AppResult.Success)?.value

inline fun <T, E : AppError> AppResult<T, E>.getOrElse(default: (E) -> T): T = when (this) {
    is AppResult.Success -> value
    is AppResult.Failure -> default(error)
}

fun <T, E : AppError> AppResult<T, E>.isSuccess(): Boolean = this is AppResult.Success

fun <T, E : AppError> AppResult<T, E>.isFailure(): Boolean = this is AppResult.Failure
