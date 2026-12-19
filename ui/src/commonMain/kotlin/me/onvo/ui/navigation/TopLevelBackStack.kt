package me.onvo.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateList

/**
 * Navigation 3 multi-tab back stack — the official AndroidX `nav3-recipes` "multiple back stacks"
 * (`commonui`) model, ported to `commonMain` (it is pure Kotlin + Compose runtime, so it is fully
 * cross-platform as-is).
 *
 * It keeps one [SnapshotStateList] per *visited* top-level destination (a bottom tab) and exposes a
 * single **flattened** [backStack] = every visited tab's sub-stack concatenated in visit order.
 * Feeding that one flattened list to a single [androidx.navigation3.ui.NavDisplay] yields the
 * behaviour this app wants:
 *  - **Independent per-tab history** — each tab keeps its own pushes.
 *  - **Tab state + per-entry ViewModelStores preserved across tab switches** — inactive tabs stay in
 *    the flattened back stack, so `rememberViewModelStoreNavEntryDecorator` clears a screen's
 *    ViewModel only on a *real* pop, never on a tab switch. (The alternative `multiplestacks` recipe
 *    keeps only `[start, active]`, which would clear an inactive tab's ViewModels.)
 *  - **Nav3-native system back** — [removeLast] pops within the active tab, then falls back through
 *    previously-visited tabs, exiting only when a single tab root remains.
 *
 * Re-selecting an already-visited tab moves its stack to the end of the [LinkedHashMap] so the back
 * order reflects most-recent-visit order. The start key never leaves while a single segment remains.
 */
class TopLevelBackStack<T : Any>(
    startKey: T,
) {
    // One stack per visited top-level (tab) key, in visit order; lazily created on first selection.
    private val topLevelStacks: LinkedHashMap<T, SnapshotStateList<T>> =
        linkedMapOf(startKey to mutableStateListOf(startKey))

    /** The currently-selected top-level (tab) key. */
    var topLevelKey: T by mutableStateOf(startKey)
        private set

    /** Flattened back stack rendered by NavDisplay: all visited tabs' sub-stacks, concatenated. */
    val backStack: SnapshotStateList<T> = mutableStateListOf(startKey)

    /**
     * Depth of the currently-active tab's sub-stack — `1` means that tab is showing its root
     * destination with nothing pushed on top. The shell reads this (in composition) to show the
     * bottom navigation bar ONLY on a tab root: any pushed detail/modal screen makes the active
     * sub-stack deeper than 1 and hides the bar, and popping back to the root restores it.
     *
     * Snapshot-observable: reads [topLevelKey] (a [mutableStateOf]) and the active sub-stack's
     * [SnapshotStateList.size], so a recomposition is triggered whenever a push/pop/tab-switch
     * changes the depth. Do NOT use [backStack].size for this — that is the sum across ALL visited
     * tabs (e.g. visiting Home then Discovery makes it 2 while each tab is still at its root).
     */
    val activeStackDepth: Int
        get() = topLevelStacks[topLevelKey]?.size ?: 1

    private fun updateBackStack() {
        // Atomic swap. clear() + addAll() are two separate SnapshotStateList writes; batching them in
        // one mutable snapshot guarantees a concurrent reader (a recomposition reading [backStack] on
        // the UI thread) sees either the old list or the new one — never the intermediate empty state
        // between the two writes, which surfaced as "NavDisplay backstack cannot be empty" when a nav
        // mutation was dispatched off the main thread. Defense-in-depth: callers must still mutate on
        // the main thread (this guards the observable-empty crash either way).
        Snapshot.withMutableSnapshot {
            backStack.clear()
            backStack.addAll(topLevelStacks.flatMap { it.value })
        }
    }

    /**
     * Select a top-level destination (bottom tab). First visit seeds its root; re-selecting an
     * already-visited tab moves it to the end (most-recent-visit order). The recipe calls this
     * `addTopLevel`; renamed here for readability.
     */
    fun switchTopLevel(key: T) {
        if (topLevelStacks[key] == null) {
            topLevelStacks[key] = mutableStateListOf(key)
        } else {
            topLevelStacks.remove(key)?.let { topLevelStacks[key] = it }
        }
        topLevelKey = key
        updateBackStack()
    }

    /** Push a route onto the active tab's stack. */
    fun add(key: T) {
        topLevelStacks[topLevelKey]?.add(key)
        updateBackStack()
    }

    /** Publishing closes its completed composer and returns to the chosen tab's root. */
    fun returnToRoot(key: T) {
        topLevelStacks[topLevelKey]?.let { while (it.size > 1) it.removeLast() }
        val target = topLevelStacks.remove(key) ?: mutableStateListOf(key)
        while (target.size > 1) target.removeLast()
        topLevelStacks[key] = target
        topLevelKey = key
        updateBackStack()
    }

    /**
     * Pop the top of the flattened back stack. Popping a tab's root removes that whole tab segment
     * and selects the previously-visited tab (`keys.last()`, which stays the active tab when a
     * sub-route is popped because the active tab is always the last map entry). No-op once a single
     * root remains — NavDisplay disables its own back handler at size 1, so the platform default
     * (app exit) runs instead and this never empties the map.
     */
    fun removeLast() {
        if (backStack.size <= 1) return
        val removedKey = topLevelStacks[topLevelKey]?.removeLastOrNull()
        // If the removed key was itself a top-level (tab root) key, drop that whole tab segment.
        topLevelStacks.remove(removedKey)
        topLevelKey = topLevelStacks.keys.last()
        updateBackStack()
    }
}
