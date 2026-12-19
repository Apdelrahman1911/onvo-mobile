package me.onvo.ui.navigation

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow

/**
 * Composition-scoped EVENT stream emitted whenever the user re-taps the
 * currently-selected Home tab in the bottom NavigationBar.
 *
 * RN parity — `components/global/menuBar.jsx:85-93` calls
 * `sharedRefs.homeFlatListRef?.current?.scrollToOffset({ offset: 0,
 * animated: true })` when the active tab is HomeTab and the user taps it
 * again. The KMP equivalent: the [SignedInShell] holds a `MutableSharedFlow`
 * and emits on each re-tap; [HomeRoot] collects it and calls
 * `lazyListState.animateScrollToItem(0)` for each event.
 *
 * Why a `SharedFlow<Unit>` (replay = 0), NOT a `StateFlow<Int>` — this is an
 * EVENT, not a state. A `StateFlow` replays its current value to every new
 * collector, so when HomeRoot is re-composed on returning from a pushed screen
 * the collector would immediately fire and scroll the feed back to the top —
 * silently discarding the user's scroll position. A replay-0 `SharedFlow`
 * delivers only genuine re-tap events (and, unlike `StateFlow<Unit>`, does not
 * dedupe two taps in a row).
 *
 * `null` (the default) means no re-tap signal wired — used in previews and
 * any composable rendered outside [SignedInShell]. Collectors must
 * null-check (or `?.collect { … }`) to stay safe.
 *
 * Wiring is currently Home-tab only (RN's `menuBar.jsx:85-93` checks
 * `isFocused === 'HomeTab'` exclusively); other tabs can publish their own
 * CompositionLocals when the need arises.
 */
val LocalHomeTabReselect = staticCompositionLocalOf<Flow<Unit>?> { null }
