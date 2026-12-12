package dev.arnv.bluke

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 36])
class KeyboardTileIntentTest {
    @Test fun tileReturnsToTheExistingMainActivityAndRequestsKeyboard() {
        val intent = keyboardTileIntent(ApplicationProvider.getApplicationContext<Context>())
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(ACTION_OPEN_KEYBOARD, intent.action)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }
}
