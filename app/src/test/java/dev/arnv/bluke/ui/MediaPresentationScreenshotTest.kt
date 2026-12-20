package dev.arnv.bluke.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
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
    fun multimediaMatchesLandscapeControlLayout() {
        val preferences = context.getSharedPreferences("multimedia-landscape-screenshot", Context.MODE_PRIVATE)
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
                )
            }
        }

        composeTestRule.onRoot().captureRoboImage(
            filePath = "src/test/screenshots/multimedia-landscape.png",
        )
        composeTestRule.onAllNodesWithContentDescription(context.getString(R.string.ui_disable_vibration))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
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
