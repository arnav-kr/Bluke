package dev.arnv.bluke.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager

internal class EditorFocus(val container: Modifier, val field: Modifier)

// Observe without consuming the tap. A slider, key or menu must still work on the first touch.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberEditorFocus(): EditorFocus {
    val focus = LocalFocusManager.current
    var container by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var field by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var focused by remember { mutableStateOf(false) }
    val visible = WindowInsets.isImeVisible
    var wasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(visible, focused) {
        if (focused && wasVisible && !visible) focus.clearFocus()
        wasVisible = visible && focused
    }
    return remember(focus) {
        EditorFocus(
            container = Modifier.onGloballyPositioned { container = it }.pointerInput(focus) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val parent = container
                    val input = field
                    if (focused && parent?.isAttached == true && input?.isAttached == true &&
                        down.position !in parent.localBoundingBoxOf(input)) focus.clearFocus()
                }
            },
            field = Modifier.onGloballyPositioned { field = it }.onFocusChanged { focused = it.hasFocus },
        )
    }
}
