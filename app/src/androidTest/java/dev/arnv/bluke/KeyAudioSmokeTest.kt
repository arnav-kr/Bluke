package dev.arnv.bluke

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import dev.arnv.bluke.sound.*
import org.junit.Test

/** Explicit opt-in. Play only the selected profile without changing any preferences. */
class KeyAudioSmokeTest {
    @Test fun selectedProfileEdges() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("audition") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pack = CustomSoundPackRepository(context).selectedPack()
        val engine = KeyboardSoundSynthesizer(context)
        try {
            val deadline = SystemClock.elapsedRealtime() + 15000
            while (engine.readyProfile() == null && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(20)
            check(engine.readyProfile() == engine.getSelectedSoundProfileId())
            val key = if (pack == null) 4 else 0
            val hasLift = pack == null || pack.defaultReleaseFiles.isNotEmpty() || pack.releaseFiles.isNotEmpty()
            repeat(3) {
                check(engine.playEdge(key, true))
                SystemClock.sleep(140)
                check(engine.playEdge(key, false) == hasLift)
                SystemClock.sleep(350)
            }
            android.util.Log.i("BlukeAudioQA", "custom=${pack != null}, 3 press streams, lift=$hasLift")
        } finally { engine.release() }
    }
}
