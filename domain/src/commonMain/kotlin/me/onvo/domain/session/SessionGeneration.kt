package me.onvo.domain.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Process-local identity boundary. Token rotation does not change the signed-in identity. */
object SessionGeneration {
    private val generation = MutableStateFlow(0L)
    val state: StateFlow<Long> = generation.asStateFlow()
    val current: Long get() = generation.value
    fun advance() { generation.update { it + 1 } }
}
