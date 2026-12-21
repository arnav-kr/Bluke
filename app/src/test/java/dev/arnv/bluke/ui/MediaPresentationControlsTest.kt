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
    fun rotationIsRelativeToDisplayInBothDirections() {
        for (display in 0..3) for (index in 0..3) {
            val natural = (index - display + 4) * 90
            for (offset in -14..14) {
                val angle = relativeMediaAngle((natural + offset) % 360, display)
                for (start in MultimediaPosture.entries)
                    assertEquals(MultimediaPosture.entries[index], multimediaPostureForDegrees(angle, start))
            }
        }
        for (start in MultimediaPosture.entries) {
            assertEquals(start, start.next().next().next().next())
            assertEquals(start, multimediaPostureForDegrees(relativeMediaAngle(-1, 3), start))
        }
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
