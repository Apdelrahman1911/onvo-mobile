package me.onvo.data.config

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Guards [resolveBackendConfig] — the resolver every platform's `platformBaseUrlProvider()`
 * routes through. Contract (owner decision 2026-06-08): the default (no override) is
 * PRODUCTION ([ProductionBackend.DEFAULT], api.onvo.me); an explicit override always wins and
 * is used as-is (no production-host guard).
 */
class BackendConfigResolveTest {
    @Test
    fun blankOverrideDefaultsToProduction() {
        val cfg = resolveBackendConfig(null, null, null)
        assertEquals("https://api.onvo.me/", cfg.apiBaseUrl)
        assertEquals("https://st.onvo.me/api/", cfg.uploadBaseUrl)
        assertEquals("https://cdn.onvo.me/api/", cfg.cdnBaseUrl)
        assertEquals(ProductionBackend.DEFAULT, cfg)
    }

    @Test
    fun emptyStringOverrideDefaultsToProduction() {
        assertEquals(ProductionBackend.DEFAULT, resolveBackendConfig("   ", null, null))
    }

    @Test
    fun localOverrideIsHonored() {
        val cfg = resolveBackendConfig("http://10.0.2.2:1010/", null, null)
        assertEquals("http://10.0.2.2:1010/", cfg.apiBaseUrl)
        assertEquals("http://10.0.2.2:1010/upload", cfg.uploadBaseUrl)
        assertEquals("http://10.0.2.2:1010/upload", cfg.cdnBaseUrl)
    }

    @Test
    fun realDeviceReverseOverrideIsHonored() {
        val cfg = resolveBackendConfig("http://127.0.0.1:11010/", "http://127.0.0.1:11010/files/", null)
        assertEquals("http://127.0.0.1:11010/", cfg.apiBaseUrl)
        assertEquals("http://127.0.0.1:11010/files/", cfg.uploadBaseUrl)
        assertEquals("http://127.0.0.1:11010/upload", cfg.cdnBaseUrl)
    }

    @Test
    fun overrideWithoutTrailingSlashGetsOne() {
        assertEquals("http://10.0.2.2:1010/", resolveBackendConfig("http://10.0.2.2:1010", null, null).apiBaseUrl)
    }

    @Test
    fun explicitProductionOverrideIsUsedAsIs() {
        // No guard anymore — an explicit production override is honored.
        assertEquals("https://api.onvo.me/", resolveBackendConfig("https://api.onvo.me/", null, null).apiBaseUrl)
    }
}
