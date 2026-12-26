package dev.arnv.bluke.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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

    @Test fun quickRoundTripMovesWithoutClickingAtTheStartingPoint() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = dev.arnv.bluke.bluetooth.BluetoothKeyboardManager(app)
        val buttons = mutableListOf<Int>()
        val motion = mutableListOf<Int>()
        try {
            compose.setContent {
                MyApplicationTheme {
                    TouchGestureLayer(manager, 1f, 1f, TrackpadButtonMode.CLICKPAD, {}, false,
                        sendMouse = { mask, x, _, _ -> buttons += mask.toInt(); motion += x.toInt() })
                }
            }
            compose.onRoot().performTouchInput {
                down(center)
                moveTo(center.copy(x = center.x + 100f))
                moveTo(center)
                up()
            }
            compose.mainClock.advanceTimeBy(700)
            compose.runOnIdle {
                assertEquals(listOf(100, -100), motion.filter { it != 0 })
                assertEquals(emptyList<Int>(), buttons.filter { it != 0 })
            }
        } finally { manager.close() }
    }

    @Test fun hostLayoutChangesWhilePadIsMounted() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = dev.arnv.bluke.bluetooth.BluetoothKeyboardManager(app)
        val prefs = app.getSharedPreferences("app_prefs", 0)
        val original = prefs.getString(HOST_LAYOUT_PREFERENCE, null)
        val events = mutableListOf<Int>()
        try {
            prefs.edit().putString(HOST_LAYOUT_PREFERENCE, "us").commit()
            compose.setContent {
                MyApplicationTheme {
                    TouchGestureLayer(manager, 1f, 1f, TrackpadButtonMode.CLICKPAD, {}, true,
                        sendPadKey = { key, press -> if (press) events += key })
                }
            }
            fun tap(label: String) = compose.onNodeWithText(label).performTouchInput { down(center); up() }
            tap("%")
            compose.runOnIdle { prefs.edit().putString(HOST_LAYOUT_PREFERENCE, "fr").commit() }
            for (key in listOf("%", "1", "2", "3", "4", "5", "+", "*", "=")) tap(key)
            compose.runOnIdle {
                assertEquals(listOf(0xE1, 0x22, 0xE1, 0x34, 0x59, 0x5A, 0x5B, 0x5C, 0x5D, 0x57, 0x55, 0x2E), events)
            }
        } finally {
            prefs.edit().putString(HOST_LAYOUT_PREFERENCE, original).commit()
            manager.close()
        }
    }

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
