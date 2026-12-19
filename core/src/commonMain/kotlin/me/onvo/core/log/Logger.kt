package me.onvo.core.log

import co.touchlab.kermit.Logger as KermitLogger
import co.touchlab.kermit.Severity

/**
 * Thin wrapper around Kermit. Nothing else in the codebase imports Kermit
 * directly — swap is a one-file change.
 */
interface AppLogger {
    fun verbose(
        message: String,
        throwable: Throwable? = null,
        tag: String? = null,
    )

    fun debug(
        message: String,
        throwable: Throwable? = null,
        tag: String? = null,
    )

    fun info(
        message: String,
        throwable: Throwable? = null,
        tag: String? = null,
    )

    fun warn(
        message: String,
        throwable: Throwable? = null,
        tag: String? = null,
    )

    fun error(
        message: String,
        throwable: Throwable? = null,
        tag: String? = null,
    )
}

class KermitAppLogger(
    private val defaultTag: String = "ONVO",
    private val minSeverity: Severity = Severity.Verbose,
) : AppLogger {
    init {
        KermitLogger.setMinSeverity(minSeverity)
    }

    override fun verbose(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) = KermitLogger.withTag(tag ?: defaultTag).v(throwable, message = { message })

    override fun debug(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) = KermitLogger.withTag(tag ?: defaultTag).d(throwable, message = { message })

    override fun info(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) = KermitLogger.withTag(tag ?: defaultTag).i(throwable, message = { message })

    override fun warn(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) = KermitLogger.withTag(tag ?: defaultTag).w(throwable, message = { message })

    override fun error(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) = KermitLogger.withTag(tag ?: defaultTag).e(throwable, message = { message })
}
