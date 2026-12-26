package io.github.kry4onok.mediahub.client.core.settings

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AppAppearanceTest {
    @Test
    fun settingsRoundTripAndInvalidStorageFallsBack() {
        val settings = AppAppearance(ThemeMode.LIGHT, largeText = true)
        assertEquals(settings, AppAppearance.decode(settings.encode()))
        assertEquals(AppAppearance(), AppAppearance.decode(null))
        assertEquals(AppAppearance(), AppAppearance.decode("broken"))
        assertEquals(AppAppearance(), AppAppearance.decode("{\"theme\":\"UNSUPPORTED\"}"))
    }

    @Test
    fun publishesOnlyAfterPersistenceAndRejectsConcurrentWrite() =
        runTest {
            val saved = CompletableDeferred<Unit>()
            val writes = mutableListOf<AppAppearance>()
            val controller =
                AppearanceController(AppAppearance(), backgroundScope) {
                    writes += it
                    saved.await()
                }
            controller.theme(ThemeMode.LIGHT)
            runCurrent()
            assertTrue(controller.state.value.pending)
            assertEquals(ThemeMode.DARK, controller.state.value.settings.theme)
            controller.largeText(true)
            assertEquals(1, writes.size)
            saved.complete(Unit)
            runCurrent()
            assertEquals(ThemeMode.LIGHT, controller.state.value.settings.theme)
            assertFalse(controller.state.value.pending)
        }

    @Test
    fun failedPersistencePreservesSettingsAndOffersRetry() =
        runTest {
            var fail = true
            val controller = AppearanceController(AppAppearance(), this) { if (fail) error("Storage unavailable") }
            controller.theme(ThemeMode.LIGHT)
            advanceUntilIdle()
            assertEquals(AppAppearance(), controller.state.value.settings)
            assertNotNull(controller.state.value.error)
            assertFalse(controller.state.value.pending)
            fail = false
            controller.theme(ThemeMode.LIGHT)
            advanceUntilIdle()
            assertEquals(ThemeMode.LIGHT, controller.state.value.settings.theme)
            assertNull(controller.state.value.error)
        }

    @Test
    fun restoresCombinedPreferencesAndResetPersistsDefaults() =
        runTest {
            var persisted: String? = null
            val controller = AppearanceController(AppAppearance(), this) { persisted = it.encode() }
            controller.theme(ThemeMode.SYSTEM)
            advanceUntilIdle()
            controller.largeText(true)
            advanceUntilIdle()
            val restored = AppearanceController(AppAppearance.decode(persisted), this) { persisted = it.encode() }
            assertEquals(AppAppearance(ThemeMode.SYSTEM, true), restored.state.value.settings)
            restored.reset()
            advanceUntilIdle()
            assertEquals(AppAppearance(), AppAppearance.decode(persisted))
            assertEquals(AppAppearance(), restored.state.value.settings)
        }
}
