package me.onvo.domain.session

/**
 * Marks an app-singleton that caches per-user (session-scoped) state in memory.
 *
 * Koin `single`s live for the whole process, so any user-specific state they hold survives a
 * logout — and then leaks into the NEXT account's session (e.g. the home feed showing the previous
 * user's posts, or a stale avatar in the drawer/story strip). Implementers drop all such state in
 * [clearSession]; [me.onvo.domain.repository.AuthRepository.logout] invokes it for every registered
 * cache so the next login starts clean.
 */
interface SessionScopedCache {
    /** Drop all per-user in-memory state. Called on logout (and account switch). */
    fun clearSession()
}
