package dev.arnv.bluke.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
class ConsoleGestureTest {
    @get:Rule val compose = createComposeRule()

    @Test fun changingToNintendoReleasesOldInputAndUsesTheNewTopButton() {
        val config = mutableStateOf(CONSOLES.first { it.id == "xbox_series" })
        val events = mutableListOf<Pair<Int, Boolean>>()
        compose.setContent {
            MyApplicationTheme {
                FaceButtonsDiamond(config.value, true, { events += it to true },
                    { events += it to false }, Modifier.testTag("face_buttons"))
            }
        }
        val spacing = 40 * compose.density.density
        compose.onNodeWithTag("face_buttons").performTouchInput {
            down(center + Offset(0f, -spacing))
        }
        compose.runOnIdle { config.value = CONSOLES.first { it.id == "nintendo_switch_pro" } }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(listOf(3 to true, 3 to false), events) }
        compose.onNodeWithTag("face_buttons").performTouchInput { cancel() }
        compose.onNodeWithTag("face_buttons").performTouchInput {
            down(center + Offset(0f, -spacing))
            up()
        }
        compose.runOnIdle {
            assertEquals(listOf(3 to true, 3 to false, 2 to true, 2 to false), events)
        }
    }
}
