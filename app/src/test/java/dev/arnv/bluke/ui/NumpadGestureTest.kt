package dev.arnv.bluke.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NumpadGestureTest {
    @get:Rule val compose = createComposeRule()

    @Test fun cancelReleasesTheFrenchPercentAndItsModifier() {
        val pulses = mutableListOf<Long>()
        val events = mutableListOf<Pair<Int, Boolean>>()
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = dev.arnv.bluke.bluetooth.BluetoothKeyboardManager(app)
        val prefs = app.getSharedPreferences("app_prefs", 0)
        prefs.edit().putString(HOST_LAYOUT_PREFERENCE, "fr").commit()
        try {
            compose.setContent {
                MyApplicationTheme {
                    TouchGestureLayer(manager, 1f, 1f, TrackpadButtonMode.CLICKPAD, { pulses.add(it) }, true,
                        sendPadKey = { key, press -> events += key to press })
                }
            }
            compose.onNodeWithText("%").performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(700)
            compose.onNodeWithText("%").performTouchInput { cancel() }
            compose.runOnIdle {
                assertEquals(listOf(12L), pulses)
                assertEquals(listOf(0xE1 to true, 0x34 to true, 0x34 to false, 0xE1 to false), events)
            }
        } finally {
            prefs.edit().remove(HOST_LAYOUT_PREFERENCE).commit()
            manager.close()
        }
    }
}
