@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package me.onvo.composeApp

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import me.onvo.domain.feature.auth.AuthState
import me.onvo.ui.navigation.SessionGate

/**
 * Observe every committed branch, not only the final semantics tree: waiting
 * for idle alone would miss a Login frame that immediately disappears. Holding
 * the owner at CREATED also prevents a collector from repairing a bad initial
 * value before the assertion runs. No DI, network, or account setup is needed.
 */
class SessionGateTest {
    @Test
    fun cachedRestoringNeverCommitsLoginBeforeLifecycleCollectionStarts() = runDesktopComposeUiTest {
        withGate(AuthState.Refreshing) { fixture ->
            runOnIdle {
                assertEquals(Lifecycle.State.CREATED, fixture.owner.lifecycle.currentState)
                assertOnly(fixture.commits, GateScreen.Restoring(false))
            }
            onNodeWithText("Restoring").assertIsDisplayed()
            onNodeWithText("Login").assertDoesNotExist()
        }
    }

    @Test
    fun cachedAuthenticatedNeverCommitsLoginBeforeLifecycleCollectionStarts() = runDesktopComposeUiTest {
        withGate(AuthState.Authenticated("42", "you")) { fixture ->
            runOnIdle { assertOnly(fixture.commits, GateScreen.SignedIn("42")) }
            onNodeWithText("Signed in: 42").assertIsDisplayed()
            onNodeWithText("Login").assertDoesNotExist()
        }
    }

    @Test
    fun loginAppearsOnlyAfterAnExplicitAnonymousState() = runDesktopComposeUiTest {
        withGate(AuthState.Authenticated("42", "you")) { fixture ->
            runOnIdle { fixture.owner.moveTo(Lifecycle.State.RESUMED) }
            runOnIdle { assertOnly(fixture.commits, GateScreen.SignedIn("42")) }
            runOnIdle { fixture.state.value = AuthState.Anonymous }
            onNodeWithText("Login").assertIsDisplayed()
            runOnIdle {
                assertEquals(GateScreen.SignedIn("42"), fixture.commits.first())
                assertEquals(listOf(GateScreen.SignedIn("42"), GateScreen.Login), fixture.commits.distinct())
            }
        }
    }

    @Test
    fun restoreFailureAndRetryKeepTheSessionGateWithoutEnteringLogin() = runDesktopComposeUiTest {
        withGate(AuthState.RestoreFailed) { fixture ->
            runOnIdle { assertOnly(fixture.commits, GateScreen.Restoring(true)) }
            onNodeWithText("Restore failed").assertIsDisplayed()
            runOnIdle { fixture.owner.moveTo(Lifecycle.State.RESUMED) }
            runOnIdle { fixture.state.value = AuthState.Refreshing }
            onNodeWithText("Restoring").assertIsDisplayed()
            runOnIdle { fixture.state.value = AuthState.Authenticated("42", "you") }
            onNodeWithText("Signed in: 42").assertIsDisplayed()
            runOnIdle {
                assertEquals(
                    listOf(GateScreen.Restoring(true), GateScreen.Restoring(false), GateScreen.SignedIn("42")),
                    fixture.commits.distinct(),
                )
            }
            onNodeWithText("Login").assertDoesNotExist()
        }
    }

    @Test
    fun pausingAndResumingCollectionDoesNotInsertAnAnonymousFallback() = runDesktopComposeUiTest {
        withGate(AuthState.Authenticated("42", "you")) { fixture ->
            runOnIdle { fixture.owner.moveTo(Lifecycle.State.RESUMED) }
            runOnIdle { fixture.owner.moveTo(Lifecycle.State.CREATED) }
            runOnIdle {
                fixture.state.value = AuthState.Refreshing
                fixture.state.value = AuthState.Authenticated("84", "next")
            }
            runOnIdle { assertOnly(fixture.commits, GateScreen.SignedIn("42")) }
            onNodeWithText("Signed in: 42").assertIsDisplayed()
            runOnIdle { fixture.owner.moveTo(Lifecycle.State.RESUMED) }
            onNodeWithText("Signed in: 84").assertIsDisplayed()
            runOnIdle {
                assertEquals(listOf(GateScreen.SignedIn("42"), GateScreen.SignedIn("84")), fixture.commits.distinct())
            }
            onNodeWithText("Login").assertDoesNotExist()
        }
    }

    @Test
    fun sessionChangesDisposeOnlyTheOldOwnerAndKeepTheNewLoginViewModelAlive() = runDesktopComposeUiTest {
        val identity = mutableStateOf<String?>(null)
        val renderTick = mutableIntStateOf(0)
        val mounted = mutableStateOf(true)
        var currentOwner: AppOwners? = null
        var currentProbe: SessionProbe? = null
        setContent {
            if (mounted.value) {
                val owner = rememberAppOwners(identity.value)
                val probe = viewModel<SessionProbe>(viewModelStoreOwner = owner) { SessionProbe() }
                SideEffect { currentOwner = owner; currentProbe = probe }
                Text("Session ${identity.value}: ${renderTick.intValue}")
            } else Text("Detached")
        }
        val (firstLoginOwner, firstLoginProbe) = runOnIdle {
            assertEquals(0, currentProbe!!.clearCount, "Initial Anonymous must not clear its newly created Login VM")
            currentOwner!! to currentProbe!!
        }
        runOnIdle { renderTick.intValue++ }
        runOnIdle {
            assertSame(firstLoginOwner, currentOwner)
            assertSame(firstLoginProbe, currentProbe)
            assertEquals(0, firstLoginProbe.clearCount)
        }
        runOnIdle { identity.value = "42" }
        val (firstSessionOwner, firstSessionProbe) = runOnIdle {
            assertEquals(1, firstLoginProbe.clearCount)
            assertEquals(Lifecycle.State.DESTROYED, firstLoginOwner.lifecycle.currentState)
            assertNotSame(firstLoginOwner, currentOwner)
            assertEquals(0, currentProbe!!.clearCount)
            currentOwner!! to currentProbe!!
        }
        runOnIdle { renderTick.intValue++ }
        runOnIdle {
            assertSame(firstSessionOwner, currentOwner)
            assertSame(firstSessionProbe, currentProbe)
            assertEquals(0, firstSessionProbe.clearCount)
        }
        runOnIdle { identity.value = "84" }
        val secondSessionProbe = runOnIdle {
            assertEquals(1, firstSessionProbe.clearCount)
            assertNotSame(firstSessionOwner, currentOwner)
            assertEquals(0, currentProbe!!.clearCount)
            currentProbe!!
        }
        runOnIdle { identity.value = null }
        val finalLoginProbe = runOnIdle {
            assertEquals(1, secondSessionProbe.clearCount)
            assertNotSame(firstLoginOwner, currentOwner)
            assertEquals(Lifecycle.State.RESUMED, currentOwner!!.lifecycle.currentState)
            assertEquals(0, currentProbe!!.clearCount, "Logout must not clear the new Login VM")
            currentProbe!!
        }
        runOnIdle { renderTick.intValue++ }
        runOnIdle {
            assertSame(finalLoginProbe, currentProbe)
            assertEquals(0, finalLoginProbe.clearCount)
            mounted.value = false
        }
        onNodeWithText("Detached").assertIsDisplayed()
        runOnIdle { assertEquals(1, finalLoginProbe.clearCount) }
    }
}

private class SessionProbe : ViewModel() {
    var clearCount = 0
        private set
    override fun onCleared() { clearCount++ }
}

private sealed interface GateScreen {
    data object Login : GateScreen
    data class Restoring(val failed: Boolean) : GateScreen
    data class SignedIn(val userId: String) : GateScreen
}

private class GateLifecycleOwner : LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    init { registry.currentState = Lifecycle.State.CREATED }

    fun moveTo(state: Lifecycle.State) { registry.currentState = state }
}

private data class GateFixture(
    val owner: GateLifecycleOwner,
    val state: MutableStateFlow<AuthState>,
    val commits: MutableList<GateScreen>,
)

private fun ComposeUiTest.withGate(initial: AuthState, assertions: ComposeUiTest.(GateFixture) -> Unit) {
    val fixture = GateFixture(runOnUiThread { GateLifecycleOwner() }, MutableStateFlow(initial), mutableListOf())
    try {
        setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides fixture.owner) {
                SessionGate(
                    state = fixture.state,
                    signedOut = { RecordScreen(GateScreen.Login, fixture.commits) },
                    restoring = { failed -> RecordScreen(GateScreen.Restoring(failed), fixture.commits) },
                    signedIn = { user -> RecordScreen(GateScreen.SignedIn(user.userId), fixture.commits) },
                )
            }
        }
        assertions(fixture)
    } finally {
        runOnUiThread { fixture.owner.moveTo(Lifecycle.State.DESTROYED) }
    }
}

@Composable
private fun RecordScreen(screen: GateScreen, commits: MutableList<GateScreen>) {
    SideEffect { commits += screen }
    Text(when (screen) {
        GateScreen.Login -> "Login"
        is GateScreen.Restoring -> if (screen.failed) "Restore failed" else "Restoring"
        is GateScreen.SignedIn -> "Signed in: ${screen.userId}"
    })
}

private fun assertOnly(commits: List<GateScreen>, expected: GateScreen) {
    assertTrue(commits.isNotEmpty(), "The gate must commit a visible branch")
    assertEquals(expected, commits.first(), "The first committed frame must use the cached auth state")
    assertTrue(commits.all { it == expected }, "Unexpected committed gate branches: $commits")
}
