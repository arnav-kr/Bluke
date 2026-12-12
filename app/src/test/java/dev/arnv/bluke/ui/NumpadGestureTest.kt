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
        val events = mutableListOf<Pair<Int, Boolean>>()
        compose.setContent {
            MyApplicationTheme {
                NumpadLedGrid(onKeyPress = { key, press -> events += key to press },
                    hostLayout = HostLayouts.byId("fr"))
            }
        }
        compose.onNodeWithText("%").performTouchInput { down(center) }
        compose.waitForIdle()
        compose.onNodeWithText("%").performTouchInput { cancel() }
        compose.runOnIdle {
            assertEquals(listOf(0xE1 to true, 0x34 to true, 0x34 to false, 0xE1 to false), events)
        }
    }
}
