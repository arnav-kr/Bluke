package dev.arnv.bluke

import android.media.AudioManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.arnv.bluke.sound.KeyboardSoundSynthesizer
import dev.arnv.bluke.sound.keySoundAttributes
import org.junit.Test
import org.junit.runner.RunWith

/** Explicit physical-device check. Ringer check is separately requested and restored in finally. */
@RunWith(AndroidJUnit4::class)
class KeyAudioRoutingTest {
    @Test fun selectedPackOnLabOnly() {
        val args = InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(args.getString("audition") == "true")
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        check(app.packageName == "dev.arnv.bluke.lab")
        val audio = app.getSystemService(AudioManager::class.java)
        val stream = keySoundAttributes().volumeControlStream
        check(stream == AudioManager.STREAM_MUSIC)
        check(!audio.isStreamMute(stream) && audio.getStreamVolume(stream) > 0) { "Media is muted" }
        val originalMode = audio.ringerMode
        val vibrate = args.getString("vibrate") == "true"
        val engine = KeyboardSoundSynthesizer(app)
        try {
            if (vibrate) {
                check(originalMode == AudioManager.RINGER_MODE_NORMAL)
                audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                android.os.SystemClock.sleep(350)
                check(audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE)
            }
            val end = android.os.SystemClock.elapsedRealtime() + 8000
            while (engine.readyProfile() == null && android.os.SystemClock.elapsedRealtime() < end) {
                android.os.SystemClock.sleep(25)
            }
            check(engine.readyProfile() != null)
            engine.setMute(true)
            check(!engine.playEdge(4, true))
            engine.setMute(false)
            var active = false
            for (code in listOf(4, 7, 0x2c, 13, 0x28)) {
                check(engine.playEdge(code, true))
                android.os.SystemClock.sleep(45)
                active = active || audio.isMusicActive
                engine.playEdge(code, false)
                android.os.SystemClock.sleep(110)
            }
            android.util.Log.i("BlukeAudioCheck", "ringer=${audio.ringerMode} stream=$stream mediaActive=$active")
        } finally {
            if (vibrate && originalMode == AudioManager.RINGER_MODE_NORMAL &&
                audio.ringerMode == AudioManager.RINGER_MODE_VIBRATE) audio.ringerMode = originalMode
            engine.release()
        }
    }
}
