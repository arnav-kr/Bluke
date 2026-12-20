package dev.arnv.bluke.ui

import android.content.Context
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Drives the real InputConnection the way soft keyboards do.
 *
 * The earlier text-field design replayed text when the IME rewrote or re-committed a word; these
 * pin down that each committed character reaches the host exactly once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HidInputViewTest {

    private val sent = mutableListOf<Pair<Int, Boolean>>()
    private val composing = mutableListOf<String>()
    private var keystrokes = 0
    private var pastes = 0

    private val view: HidInputView
    private val connection: InputConnection
    private val editorInfo = EditorInfo()

    init {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bridge = PhoneKeyboardBridge(
            hostLayout = { HostLayouts.DEFAULT },
            unicodeMode = { UnicodeEntry.UnicodeEntryMode.OFF },
            modifiers = ModifierLatch(),
            emit = { sent += it },
        )
        view = HidInputView(
            context,
            bridge,
            onComposingChanged = { composing += it },
            onKeystroke = { keystrokes++ },
            onPaste = { pastes++ },
        )
        connection = view.onCreateInputConnection(editorInfo)
    }

    @Test fun hostCaretSelectionAndPasteRemainAuthoritativeDuringComposition() {
        // Simulated host consumes only emitted HID keydowns. Its edits are invisible to the IME.
        val document = StringBuilder("abc")
        var from = 3
        var to = 3
        fun drain() {
            for (key in taps()) {
                if (key == KeyboardLayouts.KEY_BACKSPACE) {
                    if (from == to && from > 0) from--
                    document.delete(from, to)
                } else {
                    document.replace(from, to, ('a' + (key - KeyboardLayouts.KEY_A)).toString())
                    from++
                }
                to = from
            }
            sent.clear()
        }
        connection.setComposingText("xy", 1)
        from = 1
        to = 2
        connection.commitText("z", 1)
        drain()
        assertEquals("azc", document.toString())
        document.insert(0, "paste")
        from = 5
        to = 5
        connection.deleteSurroundingText(1, 0)
        drain()
        assertEquals("pastazc", document.toString())
        from = 0
        to = document.length
        connection.commitText("end", 1)
        drain()
        assertEquals("end", document.toString())
    }

    @Test fun flushOnceAndIgnoreCallbacksFromStoppedEditor() {
        connection.setComposingText("abc", 1)
        view.flushComposition()
        connection.finishComposingText()
        connection.setComposingText("bad", 1)
        view.discardComposition()
        val next = view.onCreateInputConnection(EditorInfo())
        assertEquals(false, connection.commitText("late", 1))
        assertEquals(false, connection.performEditorAction(EditorInfo.IME_ACTION_DONE))
        next.commitText("d", 1)
        assertEquals(keys("abcd"), taps())
    }

    private fun taps(): List<Int> = sent.filter { it.second && it.first !in 0xE0..0xE7 }.map { it.first }

    private fun keys(text: String): List<Int> = text.map { KeyboardLayouts.KEY_A + (it - 'a') }

    @Test
    fun asksTheImeForRawInput() {
        assertEquals(InputType.TYPE_NULL, editorInfo.inputType)
    }

    @Test
    fun keyboardPasteGoesToTheClipboardSendAfterAnyComposingWord() {
        connection.setComposingText("hi", 1)
        assertEquals(true, connection.performContextMenuAction(android.R.id.paste))
        assertEquals(1, pastes)
        assertEquals(keys("hi"), taps())

        // Nothing local to cut, copy or select.
        assertEquals(false, connection.performContextMenuAction(android.R.id.copy))
        assertEquals(1, pastes)
    }

    @Test
    fun commitIsSentImmediately() {
        connection.commitText("a", 1)
        connection.commitText("b", 1)
        assertEquals(keys("ab"), taps())
    }

    @Test
    fun composingTextIsHeldUntilCommittedThenSentOnce() {
        connection.setComposingText("he", 1)
        connection.setComposingText("hel", 1)
        assertEquals(emptyList<Int>(), taps())
        assertEquals("hel", composing.last())

        // The IME replaces its composing word with the final one.
        connection.commitText("help", 1)
        connection.finishComposingText()
        assertEquals(keys("help"), taps())
        assertEquals("", composing.last())
    }

    @Test
    fun finishingAComposingWordSendsItOnce() {
        connection.setComposingText("hi", 1)
        connection.finishComposingText()
        connection.finishComposingText()
        assertEquals(keys("hi"), taps())
    }

    @Test
    fun deletingInsideAComposingWordStaysLocal() {
        connection.setComposingText("hel", 1)
        connection.deleteSurroundingText(1, 0)
        assertEquals(emptyList<Int>(), taps())
    }

    @Test
    fun codePointDeleteDoesNotForwardLocalCompositionToHost() {
        connection.setComposingText("a\uD83D\uDE03", 1)
        connection.deleteSurroundingTextInCodePoints(1, 0)
        assertEquals(emptyList<Int>(), taps())
        connection.commitText("a", 1)
        connection.deleteSurroundingTextInCodePoints(1, 0)
        assertEquals(keys("a") + KeyboardLayouts.KEY_BACKSPACE, taps())
    }

    @Test
    fun deletingWithNothingLocalBackspacesTheHost() {
        connection.commitText("ab", 1)
        sent.clear()
        connection.deleteSurroundingText(2, 0)
        assertEquals(List(2) { KeyboardLayouts.KEY_BACKSPACE }, taps())
    }

    @Test
    fun keyEventsFireOnPressOnly() {
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
        assertEquals(listOf(KeyboardLayouts.KEY_BACKSPACE), taps())
        assertEquals(1, keystrokes)
    }

    @Test
    fun keyEventFlushesComposingTextFirst() {
        connection.setComposingText("ab", 1)
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        assertEquals(keys("ab") + KeyboardLayouts.KEY_ENTER, taps())
    }

    @Test
    fun editorActionSendsEnter() {
        connection.performEditorAction(EditorInfo.IME_ACTION_DONE)
        assertEquals(listOf(KeyboardLayouts.KEY_ENTER), taps())
    }
}
