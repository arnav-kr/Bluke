package dev.arnv.bluke.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import dev.arnv.bluke.R
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PassthroughAction(launch: (Offset?) -> Unit) {
    val density = LocalDensity.current
    val width = LocalWindowInfo.current.containerSize.width
    val label = stringResource(R.string.pass_short)
    val compact = width < with(density) { (340.dp * fontScale.coerceAtLeast(1f)).roundToPx() }
    val colors = MaterialTheme.colorScheme
    if (compact) {
        ControlHint(label) {
            FilledTonalIconButton(onClick = { launch(null) }, colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = colors.surfaceContainerHigh, contentColor = colors.primary)) { Icon(Icons.Default.DeviceHub, label) }
        }
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val thumbScale by animateFloatAsState(if (pressed) .88f else 1f,
        MaterialTheme.motionScheme.fastSpatialSpec(), label = "Passthrough press")
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(launch)
    val reset = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    var left by remember { mutableStateOf(Offset.Zero) }
    var travel by remember { mutableFloatStateOf(1f) }
    var fraction by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf(false) }
    fun finish(commit: Boolean) {
        if (settling) return
        settling = true
        scope.launch {
            try {
                val enabled = android.animation.ValueAnimator.areAnimatorsEnabled()
                if (enabled) animate(fraction, if (commit) 1f else 0f,
                    animationSpec = if (commit) tween(140, easing = FastOutSlowInEasing) else reset) { value, _ ->
                    fraction = value.coerceIn(0f, 1f)
                }
                if (commit) {
                    latest(if (enabled) left + Offset(travel, 0f) else null)
                    kotlinx.coroutines.delay(360)
                }
            } finally {
                fraction = 0f
                settling = false
            }
        }
    }
    // This is a physical swipe to the right, independent of the label's writing direction.
    Box(Modifier.heightIn(min = 48.dp).testTag("pass_slider")
        .onGloballyPositioned {
            val inset = with(density) { 20.dp.toPx() }
            left = it.positionInWindow() + Offset(inset, it.size.height / 2f)
            travel = (it.size.width - 2 * inset).coerceAtLeast(1f)
        }.pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = { finish(fraction >= .62f) },
                onDragCancel = { finish(false) },
            ) { change, dx ->
                change.consume()
                if (!settling) fraction = (fraction + dx / travel).coerceIn(0f, 1f)
            }
        }.clip(CircleShape).clickable(interactionSource = interaction, indication = null, role = Role.Button) { finish(true) },
        contentAlignment = Alignment.Center) {
        Box(Modifier.height(40.dp).clip(CircleShape).background(colors.surfaceContainerHigh)
            .drawBehind {
                val radius = size.height / 2
                drawRoundRect(colors.primary.copy(alpha = .12f * fraction),
                    size = androidx.compose.ui.geometry.Size(2 * radius + fraction * travel, size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius))
            }, contentAlignment = Alignment.Center) {
            Text(label, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.absolutePadding(left = 46.dp, right = 16.dp).graphicsLayer {
                    alpha = (1f - fraction * 3).coerceIn(0f, 1f)
                    translationX = fraction * 10.dp.toPx()
                })
            Surface(Modifier.align(AbsoluteAlignment.CenterLeft).absolutePadding(left = 4.dp)
                .graphicsLayer { translationX = fraction * travel; scaleX = thumbScale; scaleY = thumbScale },
                shape = CircleShape, color = colors.primary) {
                Icon(Icons.Default.DeviceHub, null, Modifier.size(32.dp).padding(6.dp))
            }
        }
    }
}

internal class RelayEntrance(val origin: Offset, val time: State<Float>) {
    var target by mutableStateOf(origin)
    fun phase(start: Float, end: Float): Float =
        FastOutSlowInEasing.transform(((time.value - start) / (end - start)).coerceIn(0f, 1f))
}

internal val LocalRelayEntrance = staticCompositionLocalOf<RelayEntrance?> { null }

internal fun Modifier.reveal(entrance: RelayEntrance?, delay: Float) =
    if (entrance == null) this else graphicsLayer {
        val f = entrance.phase(delay, delay + .35f)
        alpha = f
        translationY = (1f - f) * 18.dp.toPx()
    }


@Composable
internal fun RelayScene(entrance: RelayEntrance?, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalRelayEntrance provides entrance) {
        Box(Modifier.fillMaxSize()) {
            content()
            if (entrance != null && entrance.time.value < .57f) {
                Surface(Modifier.align(AbsoluteAlignment.TopLeft).graphicsLayer {
                    val f = entrance.phase(0f, .47f)
                    val start = entrance.origin
                    val end = entrance.target
                    translationX = start.x + (end.x - start.x) * f - size.width / 2
                    translationY = start.y + (end.y - start.y) * f - size.height / 2 -
                        26.dp.toPx() * 4f * f * (1f - f)
                    scaleX = 1f + .78f * f
                    scaleY = scaleX
                    alpha = 1f - entrance.phase(.36f, .55f)
                }, shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                    Icon(Icons.Default.DeviceHub, null, Modifier.size(32.dp).padding(6.dp))
                }
            }
        }
    }
}
