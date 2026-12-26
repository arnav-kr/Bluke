package dev.arnv.bluke.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class NumpadPreferencesTest {
    @Test fun appleModeNeverLosesGamepadOnlyFavorite() {
        val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("cycle-apple", 0)
        prefs.edit().putStringSet("cycle_connection_modes", setOf("gamepad"))
            .putBoolean(dev.arnv.bluke.bluetooth.APPLE_PROFILE, true).commit()
        assertEquals(listOf(InputMode.KEYBOARD), prefs.enabledInputModes())
        prefs.edit().putBoolean(dev.arnv.bluke.bluetooth.APPLE_PROFILE, false).commit()
        assertEquals(listOf(InputMode.GAMEPAD), prefs.enabledInputModes())
    }

    @Test fun existingFrenchCharacterLayoutIsUsedWhenHostLayoutWasNeverSelected() {
        val preferences = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("legacy-numpad", Context.MODE_PRIVATE)
        preferences.edit().putString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, "fr_azerty").commit()
        val layout = NumpadInput.hostLayout(preferences)
        assertEquals("fr", layout.id)
        assertEquals(listOf(0xE1, 0x34), NumpadInput.keysFor("%", layout))
    }

    @Test fun explicitHostLayoutOverridesTheCharacterLayout() {
        val preferences = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("explicit-numpad", Context.MODE_PRIVATE)
        preferences.edit().putString(KEYBOARD_CHARACTER_LAYOUT_PREFERENCE, "fr_azerty")
            .putString(HOST_LAYOUT_PREFERENCE, "de").commit()
        assertEquals("de", NumpadInput.hostLayout(preferences).id)
    }
}
