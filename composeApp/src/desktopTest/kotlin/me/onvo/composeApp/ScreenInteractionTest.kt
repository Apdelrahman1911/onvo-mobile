package me.onvo.composeApp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.SAVED_STATE_REGISTRY_OWNER_KEY
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.VIEW_MODEL_STORE_OWNER_KEY
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.enableSavedStateHandles
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.compose.LocalSavedStateRegistryOwner
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue
import me.onvo.composeApp.di.appModules
import me.onvo.domain.settings.ThemePreference
import me.onvo.ui.feature.auth.LoginRoot
import me.onvo.ui.feature.misc.SendBoxRoot
import me.onvo.ui.feature.settings.SettingsRoot
import me.onvo.ui.navigation.TopLevelBackStack
import me.onvo.ui.theme.OnvoTheme
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

/**
 * Terminal-driven **interaction** verification (the "click through, fill + submit forms, trigger
 * actions" half of screen QA) — complements the render-only [ScreenScreenshotHarnessTest]. Uses
 * `runDesktopComposeUiTest` to type into fields, click controls, and assert the resulting state
 * transitions, all deterministically (no network). Same owner/theme wiring as the app.
 */
@OptIn(ExperimentalTestApi::class)
class ScreenInteractionTest {
    @BeforeTest
    fun startDi() {
        if (GlobalContext.getOrNull() == null) {
            startKoin { modules(appModules() + module { single { SavedStateHandle() } }) }
        }
    }

    /** Form fill: typing into the login identifier field reflects the entered text. */
    @Test
    fun `login form accepts typed identifier`() = runDesktopComposeUiTest(width = 390, height = 844) {
        setContent {
            Harnessed {
                LoginRoot(
                    onNavigateHome = {},
                    onNavigateSignup = {},
                    onNavigateForgotPassword = {},
                    onNavigateToPassword = {},
                )
            }
        }
        waitForIdle()
        onNode(hasSetTextAction()).performTextInput("alice")
        waitForIdle()
        onNodeWithText("alice").assertIsDisplayed()
    }

    /** Reactive state: typing in the composer enables Post + updates the live character counter. */
    @Test
    fun `sendbox reacts to typed text`() = runDesktopComposeUiTest(width = 390, height = 844) {
        setContent {
            Harnessed {
                SendBoxRoot(toUserId = null, replyToPostId = null, onClose = {})
            }
        }
        waitForIdle()
        onNode(hasSetTextAction()).performTextInput("hello")
        waitForIdle()
        // Composer footer shows "<len>/1000"; "hello" → 5 chars.
        onNodeWithText("5/1000").assertIsDisplayed()
    }

    /** Action trigger: clicking a settings row fires its navigation callback. */
    @Test
    fun `settings row click triggers navigation`() = runDesktopComposeUiTest(width = 390, height = 844) {
        var accountClicked = false
        setContent {
            Harnessed {
                SettingsRoot(
                    onNavigateProfile = {},
                    onNavigateAccount = { accountClicked = true },
                    onNavigateSafety = {},
                    onNavigateInbox = {},
                    onNavigateNotifications = {},
                )
            }
        }
        waitForIdle()
        onNodeWithText("Your Account", substring = true).performClick()
        waitForIdle()
        assertTrue(accountClicked, "clicking the 'Your Account' row should invoke onNavigateAccount")
    }

    /**
     * The migrated [me.onvo.ui.navigation.OnvoNavHost] navigation model, exercised end-to-end and
     * deterministically (no network, no auth): a [TopLevelBackStack] feeding one [NavDisplay] with the
     * production decorator stack (saveable-state + per-entry ViewModelStore). Verifies push, that a tab
     * switch keeps the previous tab's pushed route in the flattened back stack (so its state survives),
     * and that back pops correctly — and smoke-tests that the ViewModelStore decorator composes on
     * desktop. Runtime coverage the in-isolation screen-render tests do not provide.
     */
    @Test
    fun `TopLevelBackStack + NavDisplay push, tab-switch retain, pop`() = runDesktopComposeUiTest(width = 390, height = 844) {
        setContent {
            Harnessed {
                val nav = remember { TopLevelBackStack<Any>(NavTestHome) }
                Column {
                    TextButton(onClick = { nav.add(NavTestDetail) }) { Text("pushDetail") }
                    TextButton(onClick = { nav.switchTopLevel(NavTestDiscovery) }) { Text("toDiscovery") }
                    TextButton(onClick = { nav.switchTopLevel(NavTestHome) }) { Text("toHome") }
                    TextButton(onClick = { nav.removeLast() }) { Text("back") }
                    NavDisplay(
                        backStack = nav.backStack,
                        onBack = { nav.removeLast() },
                        entryDecorators =
                            listOf(
                                rememberSaveableStateHolderNavEntryDecorator(),
                                rememberViewModelStoreNavEntryDecorator(),
                            ),
                        entryProvider =
                            entryProvider {
                                entry<NavTestHome> { Text("HOME_screen") }
                                entry<NavTestDetail> { Text("DETAIL_screen") }
                                entry<NavTestDiscovery> { Text("DISCOVERY_screen") }
                            },
                    )
                }
            }
        }
        waitForIdle()
        onNodeWithText("HOME_screen").assertIsDisplayed()
        onNodeWithText("pushDetail").performClick()
        waitForIdle()
        onNodeWithText("DETAIL_screen").assertIsDisplayed() // pushed onto the Home tab
        onNodeWithText("toDiscovery").performClick()
        waitForIdle()
        onNodeWithText("DISCOVERY_screen").assertIsDisplayed() // tab switch
        onNodeWithText("toHome").performClick()
        waitForIdle()
        onNodeWithText("DETAIL_screen").assertIsDisplayed() // Home tab's pushed route retained
        onNodeWithText("back").performClick()
        waitForIdle()
        onNodeWithText("HOME_screen").assertIsDisplayed() // pop Detail → Home root
    }

    @Composable
    private fun Harnessed(content: @Composable () -> Unit) {
        val owners = remember { InteractionOwners().also { it.start() } }
        CompositionLocalProvider(
            LocalLifecycleOwner provides owners,
            LocalSavedStateRegistryOwner provides owners,
            LocalViewModelStoreOwner provides owners,
        ) {
            OnvoTheme(themePreference = ThemePreference.Dark) {
                Box(Modifier.size(390.dp, 844.dp)) { content() }
            }
        }
    }

    private class InteractionOwners :
        ViewModelStoreOwner,
        LifecycleOwner,
        SavedStateRegistryOwner,
        HasDefaultViewModelProviderFactory {
        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()

        override val viewModelStore: ViewModelStore get() = store
        override val lifecycle: Lifecycle get() = lifecycleRegistry
        override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

        override val defaultViewModelCreationExtras: CreationExtras get() =
            MutableCreationExtras().apply {
                set(SAVED_STATE_REGISTRY_OWNER_KEY, this@InteractionOwners)
                set(VIEW_MODEL_STORE_OWNER_KEY, this@InteractionOwners)
            }

        override val defaultViewModelProviderFactory: ViewModelProvider.Factory
            get() = platformDefaultViewModelFactory()

        fun start() {
            savedStateController.performRestore(null)
            enableSavedStateHandles()
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }
    }
}

// Deterministic test routes for the NavDisplay-mechanics test above (independent of OnvoRoute).
private data object NavTestHome

private data object NavTestDetail

private data object NavTestDiscovery
