package me.onvo.ui.feature.home

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import kotlin.test.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class FlaggedContentGateTest {
    @Test fun hiddenContentNeverComposesOrMountsUntilExplicitlyShown() = runTest {
        val gate = GateHarness(this)
        try {
            gate.flush()
            assertEquals(0, gate.contentCompositions)
            assertFalse(gate.mounted)
            // Two taps on the same Show control must not accidentally hide it again.
            gate.toggle(); gate.toggle(); gate.flush()
            assertTrue(gate.revealed)
            assertTrue(gate.mounted)
            assertEquals(1, gate.contentCompositions)
        } finally { gate.close() }
    }

    @Test fun hidingAgainDisposesMediaAndDoesNotComposeTheHiddenSlot() = runTest {
        val gate = GateHarness(this)
        try {
            gate.toggle(); gate.flush()
            assertTrue(gate.mounted)
            val shownCompositions = gate.contentCompositions
            gate.toggle(); gate.flush()
            assertFalse(gate.revealed)
            assertFalse(gate.mounted)
            assertEquals(shownCompositions, gate.contentCompositions)
        } finally { gate.close() }
    }

    @Test fun anotherMessageOrChangedReasonRequiresAFreshReveal() = runTest {
        val gate = GateHarness(this)
        try {
            gate.toggle(); gate.flush()
            gate.contentKey = "another-message" to "new content"; gate.flush()
            assertFalse(gate.revealed)
            assertFalse(gate.mounted)
            assertEquals(1, gate.contentCompositions)
            gate.toggle(); gate.flush()
            assertTrue(gate.mounted)
            gate.reason = "violence"; gate.flush()
            assertFalse(gate.mounted)
            assertFalse(gate.revealed)
        } finally { gate.close() }
    }

    @Test fun editingTheSameFlaggedMessageRehidesItsNewContent() = runTest {
        val gate = GateHarness(this)
        try {
            gate.toggle(); gate.flush()
            gate.contentKey = "message" to "edited content"; gate.flush()
            assertFalse(gate.revealed)
            assertFalse(gate.mounted)
            assertEquals(1, gate.contentCompositions)
        } finally { gate.close() }
    }

    @Test fun unflaggedContentRendersDirectlyAndNewModerationStartsHidden() = runTest {
        val gate = GateHarness(this)
        try {
            gate.flagged = false; gate.flush()
            assertTrue(gate.mounted)
            gate.flagged = true; gate.flush()
            assertFalse(gate.revealed)
            assertFalse(gate.mounted)
        } finally { gate.close() }
    }

    @Test fun reasonAliasesAreLocalizedCategoriesAndUnknownRawCodesAreNotShown() {
        val cases = mapOf(
            " Harassment " to ModerationReason.Harassment, "bullying" to ModerationReason.Harassment,
            "HATE SPEECH" to ModerationReason.Hate, "hate-speech" to ModerationReason.Hate,
            "hate" to ModerationReason.Hate, "sexual" to ModerationReason.Sexual,
            "nudity" to ModerationReason.Sexual, "violence" to ModerationReason.Violence,
            "self_harm" to ModerationReason.SelfHarm, "Self-Harm" to ModerationReason.SelfHarm,
        )
        cases.forEach { (wire, category) -> assertEquals(category, moderationReason(wire), wire) }
        listOf(null, "", "   ", "internal_model_reason:0.98", "unknown_flag", "some arbitrary private text").forEach {
            assertNull(moderationReason(it), "Unknown values must use the generic explanation")
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private class GateHarness(private val scope: TestScope) {
    private val frames = BroadcastFrameClock()
    private val recomposer = Recomposer(scope.backgroundScope.coroutineContext + frames)
    private val job = scope.backgroundScope.launch(frames) { recomposer.runRecomposeAndApplyChanges() }
    private val composition = Composition(NoOpApplier(), recomposer)
    var flagged by mutableStateOf(true)
    var reason by mutableStateOf<String?>("harassment")
    var contentKey by mutableStateOf("message" to "original content")
    var revealed = false
    var mounted = false
    var contentCompositions = 0
    var toggle: () -> Unit = {}
    init {
        composition.setContent {
            ModerationVisibility(flagged, reason, contentKey, controls = { visible, action ->
                revealed = visible
                toggle = action
            }) {
                contentCompositions++
                DisposableEffect(contentKey) {
                    mounted = true
                    onDispose { mounted = false }
                }
            }
        }
    }
    fun flush() {
        Snapshot.sendApplyNotifications()
        scope.runCurrent()
        frames.sendFrame(scope.testScheduler.currentTime * 1_000_000)
        scope.runCurrent()
    }
    fun close() { composition.dispose(); recomposer.close(); job.cancel() }
}

private class NoOpApplier : AbstractApplier<Unit>(Unit) {
    override fun insertTopDown(index: Int, instance: Unit) = Unit
    override fun insertBottomUp(index: Int, instance: Unit) = Unit
    override fun remove(index: Int, count: Int) = Unit
    override fun move(from: Int, to: Int, count: Int) = Unit
    override fun onClear() = Unit
}
