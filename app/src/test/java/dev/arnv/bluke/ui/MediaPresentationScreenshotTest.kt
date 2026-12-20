package dev.arnv.bluke.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import dev.arnv.bluke.R
import dev.arnv.bluke.bluetooth.BluetoothKeyboardManager
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w800dp-h360dp-land-xhdpi", sdk = [36])
class MediaPresentationScreenshotTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = BluetoothKeyboardManager(context)

    @After
    fun closeManager() {
        manager.close()
    }

    @Test
    fun rotatingThePadRemapsBothPointerAxesAndRestoresLandscape() {
        val portrait = androidx.compose.runtime.mutableStateOf(false)
        val samples = mutableMapOf<Long, MutableList<Offset>>()
        composeTestRule.setContent {
            Box(Modifier.size(240.dp, 140.dp).testTag("outer")) {
                Box(Modifier.fillMaxSize().then(if (portrait.value) Modifier.uprightMedia() else Modifier)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent().changes.forEach {
                                samples.getOrPut(it.id.value) { mutableListOf() }.add(it.position)
                            }
                        }
                    })
            }
        }
        for (upright in listOf(false, true, false)) {
            composeTestRule.runOnIdle { portrait.value = upright }
            composeTestRule.waitForIdle()
            for (horizontal in listOf(true, false)) {
                composeTestRule.runOnIdle { samples.clear() }
                composeTestRule.onNodeWithTag("outer").performTouchInput {
                    down(0, center - Offset(20f, 20f))
                    down(1, center + Offset(20f, 20f))
                    val delta = if (horizontal) Offset(32f, 0f) else Offset(0f, -32f)
                    updatePointerBy(0, delta)
                    updatePointerBy(1, delta)
                    move()
                    up(1)
                    up(0)
                }
                composeTestRule.runOnIdle {
                    val expected = if (upright) {
                        if (horizontal) Offset(0f, 32f) else Offset(32f, 0f)
                    } else if (horizontal) Offset(32f, 0f) else Offset(0f, -32f)
                    assertTrue(samples.size == 2)
                    samples.values.forEach { points ->
                        val delta = points.last() - points.first()
                        assertTrue("Expected $expected, got $delta", (delta - expected).getDistance() < 0.1f)
                    }
                }
            }
        }
    }

    @Test
    fun multimediaMatchesLandscapeControlLayout() {
        val preferences = context.getSharedPreferences("multimedia-landscape-screenshot", Context.MODE_PRIVATE)
        preferences.edit().putBoolean("touchpad_vibration_enabled", false).apply()
        var pulses = 0
        composeTestRule.setContent {
            MyApplicationTheme {
                MediaPresentationView(
                    btManager = manager,
                    onClose = {},
                    launchMode = InputMode.MEDIA_PRESENTATION.id,
                    onModeChange = {},
                    sharedPrefs = preferences,
                    isConnected = false,
                    postureOverride = MultimediaPosture.LANDSCAPE,
                    feedback = { pulses++ },
                )
            }
        }

        fun volumeX(label: Int) = composeTestRule.onNodeWithContentDescription(context.getString(label))
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center.x
        check(volumeX(R.string.ui_volume_down) < volumeX(R.string.ui_volume_up))
        composeTestRule.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/multimedia-landscape.png",
        )
        fun volumeTap() {
            composeTestRule.onNodeWithContentDescription(context.getString(R.string.ui_volume_up)).performTouchInput { click() }
            composeTestRule.onNodeWithContentDescription(context.getString(R.string.ui_volume_down)).performClick()
            composeTestRule.waitForIdle()
        }
        volumeTap()
        check(pulses == 2)
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.ui_disable_vibration))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        volumeTap()
        check(pulses == 2)
        composeTestRule.mainClock.advanceTimeBy(600)
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/multimedia-landscape-off.png")
    }

    @Test
    fun multimediaMatchesUprightControlLayout() {
        val preferences = context.getSharedPreferences("multimedia-upright-screenshot", Context.MODE_PRIVATE)
        composeTestRule.setContent {
            MyApplicationTheme {
                MediaPresentationView(
                    btManager = manager,
                    onClose = {},
                    launchMode = InputMode.MEDIA_PRESENTATION.id,
                    onModeChange = {},
                    sharedPrefs = preferences,
                    isConnected = false,
                    postureOverride = MultimediaPosture.PORTRAIT_HELD,
                )
            }
        }

        composeTestRule.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/multimedia-upright.png",
        )
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.ui_disable_vibration))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.mainClock.advanceTimeBy(600)
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/multimedia-upright-off.png")
    }

    @Test
    fun touchpadModifierKeysOccupyDedicatedSideRail() {
        val preferences = context.getSharedPreferences("touchpad-screenshot", Context.MODE_PRIVATE)
        preferences.edit()
            .putString(TOUCHPAD_MODIFIER_POSITION_PREFERENCE, TouchpadModifierPosition.LEFT.preferenceValue)
            .commit()
        composeTestRule.setContent {
            MyApplicationTheme {
                TouchpadView(
                    btManager = manager,
                    onClose = {},
                    launchMode = InputMode.TOUCHPAD.id,
                    onModeChange = {},
                    sharedPrefs = preferences,
                    caseBrush = SolidColor(Color(0xFF1E1E20)),
                )
            }
        }

        composeTestRule.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/touchpad-modifier-rails.png",
        )
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.ui_disable_vibration))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.mainClock.advanceTimeBy(600)
        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/touchpad-modifier-rails-off.png")
    }
}
