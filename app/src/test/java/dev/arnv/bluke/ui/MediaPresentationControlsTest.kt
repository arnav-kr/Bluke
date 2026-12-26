package dev.arnv.bluke.ui

import android.view.KeyEvent
import android.view.OrientationEventListener
import dev.arnv.bluke.bluetooth.ConsumerControl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaPresentationControlsTest {
    @Test
    fun hardwareVolumeKeysMapOnlyToRemoteVolumeControls() {
        assertEquals(
            ConsumerControl.VOLUME_UP,
            consumerControlForHardwareVolumeKey(KeyEvent.KEYCODE_VOLUME_UP),
        )
        assertEquals(
            ConsumerControl.VOLUME_DOWN,
            consumerControlForHardwareVolumeKey(KeyEvent.KEYCODE_VOLUME_DOWN),
        )
        assertNull(consumerControlForHardwareVolumeKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
    }

    @Test
    fun orientationPolicyAndManualTurns() {
        for (locked in listOf(true, false)) {
            assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                controlOrientation(InputMode.KEYBOARD.id, false, locked))
            assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER,
                controlOrientation(InputMode.PHONE_KEYBOARD.id, false, locked))
        }
        for (start in MultimediaPosture.entries) {
            assertEquals(start, start.turned(1).turned(-1))
            assertEquals(start, start.turned(2).turned(2))
            assertEquals(start.turned(-1), start.turned(3))
        }
        for (mode in InputMode.entries) for (locked in listOf(true, false)) {
            assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                controlOrientation(mode.id, true, locked))
        }
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER,
            controlOrientation(InputMode.MEDIA_PRESENTATION.id, false, false))
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LOCKED,
            controlOrientation(InputMode.MEDIA_PRESENTATION.id, false, true))
    }

    @Test
    fun volumeRoutesOnlyInTheChosenConnectedControlModes() {
        for (scope in SideVolume.entries) for (mode in InputMode.entries) {
            assertEquals(false, scope.routes(mode.id, true, false))
            assertEquals(false, scope.routes(mode.id, false, true))
            assertEquals(scope == SideVolume.ALL || scope == SideVolume.MULTIMEDIA && mode == InputMode.MEDIA_PRESENTATION,
                scope.routes(mode.id, true, true))
        }
    }
}
