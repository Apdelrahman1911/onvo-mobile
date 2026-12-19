package me.onvo.core.result

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import me.onvo.core.error.AppError

class AppResultTest {
    @Test
    fun `success map transforms value`() {
        val result: AppResult<Int, AppError> = AppResult.success(2)
        val mapped = result.map { it * 5 }
        assertEquals(AppResult.Success(10), mapped)
    }

    @Test
    fun `failure map is identity`() {
        val error = AppError.Unknown()
        val result: AppResult<Int, AppError> = AppResult.failure(error)
        val mapped = result.map { it * 5 }
        assertTrue(mapped is AppResult.Failure)
        assertEquals(error, (mapped as AppResult.Failure).error)
    }

    @Test
    fun `mapError on failure transforms error`() {
        val original = AppError.Network.Timeout()
        val result: AppResult<Int, AppError> = AppResult.failure(original)
        val mapped = result.mapError { AppError.Unknown(cause = it.cause) }
        assertTrue(mapped is AppResult.Failure)
        assertTrue((mapped as AppResult.Failure).error is AppError.Unknown)
    }

    @Test
    fun `onSuccess invokes only on success`() {
        var observed = 0
        AppResult.success<Int>(5).onSuccess { observed = it }
        assertEquals(5, observed)

        observed = -1
        AppResult.failure<AppError>(AppError.Unknown()).onSuccess { observed = 0 }
        assertEquals(-1, observed)
    }

    @Test
    fun `onFailure invokes only on failure`() {
        var captured: AppError? = null
        val err = AppError.Network.NoConnection()
        AppResult.failure<AppError>(err).onFailure { captured = it }
        assertEquals(err, captured)

        captured = null
        AppResult.success<Int>(1).onFailure { captured = it }
        assertNull(captured)
    }

    @Test
    fun `fold returns success branch on success`() {
        val r: AppResult<Int, AppError> = AppResult.success(3)
        val folded = r.fold(onSuccess = { it.toString() }, onFailure = { "err" })
        assertEquals("3", folded)
    }

    @Test
    fun `getOrNull returns value on success and null on failure`() {
        assertEquals(7, AppResult.success(7).getOrNull())
        assertNull(AppResult.failure<AppError>(AppError.Unknown()).getOrNull())
    }

    @Test
    fun `getOrElse returns default on failure`() {
        val r: AppResult<Int, AppError> = AppResult.failure(AppError.Unknown())
        assertEquals(42, r.getOrElse { 42 })
    }
}
