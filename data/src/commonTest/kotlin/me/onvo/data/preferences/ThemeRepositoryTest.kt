package me.onvo.data.preferences

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import me.onvo.data.settings.KvKeys
import me.onvo.data.settings.KvStore
import me.onvo.domain.settings.ThemePreference

class ThemeRepositoryTest {
    @Test fun everyChoiceUpdatesTheCurrentAppearanceAndSurvivesRepositoryRecreation() = runTest {
        val store = KvStore(MapSettings())
        val repository = ThemeRepositoryImpl(store)
        for (choice in listOf(ThemePreference.Light, ThemePreference.Dark, ThemePreference.System)) {
            repository.set(choice)
            assertEquals(choice, repository.current.first())
            assertEquals(choice, ThemeRepositoryImpl(store).current.first())
        }
    }

    @Test fun appearanceIsIndependentOfTheAccountAndLanguageKeys() = runTest {
        val store = KvStore(MapSettings())
        store.putString(KvKeys.LANGUAGE, "ar")
        store.putString(KvKeys.LAST_USER_ID, "old-user")
        ThemeRepositoryImpl(store).set(ThemePreference.Light)
        store.remove(KvKeys.LAST_USER_ID)
        store.putString(KvKeys.LAST_USER_ID, "new-user")
        assertEquals(ThemePreference.Light, ThemeRepositoryImpl(store).current.first())
        assertEquals("ar", store.getString(KvKeys.LANGUAGE))
    }

    @Test fun missingOrUnknownStoredValuesSafelyFollowTheDevice() = runTest {
        val store = KvStore(MapSettings())
        assertEquals(ThemePreference.System, ThemeRepositoryImpl(store).current.first())
        store.putString(KvKeys.THEME, "outdated-value")
        assertEquals(ThemePreference.System, ThemeRepositoryImpl(store).current.first())
    }
}
