package me.onvo.core.flag

/**
 * Feature-flag plug point. Allows toggling features at runtime without redeploy.
 * Initial impl is hardcoded; a remote-config-backed impl can swap in later.
 */
interface FeatureFlagProvider {
    fun isEnabled(flag: FeatureFlag): Boolean
}

enum class FeatureFlag {
    DEEP_LINKING_ENABLED, // DECISIONS.md B.3 — disabled in Phase 1
    BACKGROUND_AUDIO,
    STORIES_CREATION,
    DRAWING_BOARD,
    MUSIC_PLAYER,
    ADS,
    CRASH_REPORTING,
}

class StaticFeatureFlagProvider(
    private val overrides: Map<FeatureFlag, Boolean> = emptyMap(),
) : FeatureFlagProvider {
    override fun isEnabled(flag: FeatureFlag): Boolean = overrides[flag] ?: when (flag) {
        FeatureFlag.DEEP_LINKING_ENABLED -> false
        FeatureFlag.BACKGROUND_AUDIO -> true
        FeatureFlag.STORIES_CREATION -> true
        FeatureFlag.DRAWING_BOARD -> true
        FeatureFlag.MUSIC_PLAYER -> true
        FeatureFlag.ADS -> true
        FeatureFlag.CRASH_REPORTING -> true
    }
}
