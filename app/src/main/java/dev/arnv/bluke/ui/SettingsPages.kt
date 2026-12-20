package dev.arnv.bluke.ui

import androidx.compose.animation.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/** Animate between pages using the same motion scheme as the controls inside them. */
@Composable
internal fun <T> SettingsPages(target: T, root: T, content: @Composable (T) -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = target,
        label = "Settings navigation",
        transitionSpec = {
            val direction = if (targetState == root) AnimatedContentTransitionScope.SlideDirection.End
                else AnimatedContentTransitionScope.SlideDirection.Start
            (slideIntoContainer(direction, motion.defaultSpatialSpec()) { it / 5 } +
                fadeIn(motion.defaultEffectsSpec())) togetherWith
                (slideOutOfContainer(direction, motion.fastSpatialSpec()) { it / 5 } +
                    fadeOut(motion.fastEffectsSpec()))
        },
    ) { page -> content(page) }
}
