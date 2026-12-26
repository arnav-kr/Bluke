package dev.arnv.bluke

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.arnv.bluke.bluetooth.BluetoothState
import dev.arnv.bluke.bluetooth.HidLifecycleState
import dev.arnv.bluke.ui.*
import dev.arnv.bluke.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w360dp-h640dp-port-xhdpi", sdk = [36])
class InputAccessibilityTest {
    @get:Rule val compose = createComposeRule()

    @Test fun inputToolbarStaysCompactAndScrollsWhenControlsOverflow() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.6f)) {
                CompactInputToolbar(Modifier.width(160.dp).testTag("toolbar")) {
                    repeat(10) { index ->
                        Box(Modifier.size(InputToolbarButtonSize).testTag("control-$index"))
                    }
                }
            }
        }
        compose.onNodeWithTag("toolbar").assertHeightIsEqualTo(38.dp)
        compose.onNodeWithTag("control-0").assertHeightIsEqualTo(28.dp)
        compose.onNodeWithTag("control-9").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("toolbar").assertHeightIsEqualTo(38.dp)
    }

    @Test fun unreadableThemeStoreSurvivesFailedSave() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val file = java.io.File(app.filesDir, "keyboard-themes.json")
        file.writeText("{broken")
        val themes = dev.arnv.bluke.data.KeyboardThemeRepository(app)
        val id = CUSTOM_KEYBOARD_THEME_PREFIX + "new"
        val failure = runCatching { themes.save(KeyboardThemeCatalog.defaultTheme.copy(id = id)) }
        check(failure.exceptionOrNull() is java.io.IOException)
        assertEquals("{broken", file.readText())
    }

    @Test fun malformedThemeDoesNotHideValidNeighbor() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val themes = dev.arnv.bluke.data.KeyboardThemeRepository(app)
        val id = CUSTOM_KEYBOARD_THEME_PREFIX + "recover"
        themes.save(KeyboardThemeCatalog.defaultTheme.copy(id = id, name = "Saved"))
        val file = java.io.File(app.filesDir, "keyboard-themes.json")
        val json = org.json.JSONObject(file.readText())
        json.getJSONArray("themes").put(org.json.JSONObject())
        file.writeText(json.toString())
        assertEquals("Saved", themes.resolve(id)?.name)
    }

    @Test @Config(sdk = [30]) fun legacyDiscoveryRequiresLocation() {
        check(requiredBluetoothPermissions().single() == android.Manifest.permission.ACCESS_FINE_LOCATION)
    }

    @Test fun permissionRecoveryHasAnActionAndNeverAsksToEnableTheRadio() {
        var opened = false
        compose.setContent {
            MyApplicationTheme {
                ProfileNotSupportedScreen(BluetoothState.PermissionRequired, { error("radio") }, { opened = true }, {})
            }
        }
        compose.onNodeWithText("Open Settings").performScrollTo().performClick()
        compose.runOnIdle { check(opened) }
        check(requiredBluetoothPermissions().size == 3)
        check(requiredBluetoothPermissions().none { "LOCATION" in it })
    }

    @Test fun gamepadActionEmitsOneCompleteTap() {
        val events = mutableListOf<String>()
        compose.setContent {
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.gamepadButtonTouch(
                    name = "LB", held = false,
                    onPress = { events.add("down") },
                    onRelease = { events.add("up") },
                    onPressedStateChange = {},
                )
            )
        }
        compose.onNodeWithContentDescription("LB").assertHasClickAction().performClick()
        assertEquals(listOf("down", "up"), events)
    }

    @Test fun legendsKeepReadableThemeColorsAndCorrectLowContrast() {
        val dark = androidx.compose.ui.graphics.Color.Black
        val light = androidx.compose.ui.graphics.Color.White
        assertEquals(dark, readableLegend(light, light))
        assertEquals(light, readableLegend(dark, dark))
        assertEquals(light, readableLegend(light, dark))
    }

    @Test fun keypadActionsEmitBalancedUsagesAtLargeFontScale() {
        val strokes = mutableListOf<Pair<Int, Boolean>>()
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, 1.6f),
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                MyApplicationTheme {
                    PadNumbers(androidx.compose.runtime.remember { mutableMapOf() }, HostLayouts.byId(null),
                        ScrollEdges.BOTH, EdgeAppearance(), true, true) { key, down -> strokes.add(key to down) }
                }
            }
        }
        for (label in listOf("Num", "1", "0", "Enter")) {
            compose.onNodeWithTag("pad_key_$label").assertHasClickAction().assertIsDisplayed()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        assertEquals(listOf(0x53, 0x59, 0x62, 0x58).flatMap { listOf(it to true, it to false) }, strokes)
    }

    @Test fun missingPermissionOverridesStaleScanReadiness() {
        compose.setContent {
            MyApplicationTheme {
                StatusHeaderCard(BluetoothState.PermissionRequired, HidLifecycleState.Registered, false, {}, {})
            }
        }
        compose.onNodeWithText("Scan").assertIsNotEnabled()
        compose.onNodeWithText("Ready to scan", ignoreCase = true).assertDoesNotExist()
    }
}
