package com.arybishal.techkura.ui

import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Design tokens (v2.3.0, skills comparison P1): one source for
 * spacing / radius / motion instead of magic dp per screen.
 * Values match the shipped look; screens migrate to these names.
 */
object Space {
    val xs = 4.dp; val sm = 8.dp; val md = 12.dp; val lg = 16.dp
    val xl = 24.dp; val screen = 14.dp
    /** Clearance so content/chips never sit under the glass masthead. */
    val mastheadClearance = 130.dp
    val dockClearance = 96.dp
    /** Minimum touch target (accessibility), visuals may stay smaller. */
    val touchTarget = 48.dp
}

object Radius {
    val chip = 999.dp; val card = 22.dp; val panel = 26.dp
    val thumb = 16.dp; val small = 10.dp
}

object Motion {
    const val PRESS_MS = 120          // press feedback, ease-out
    const val ENTER_MS = 200          // entrances, ease-out, UI < 300ms
    const val EXIT_MS = 160           // exits slightly faster, same path
    const val SHEET_MS = 300
    const val PRESS_SCALE = 0.97f
    const val DOCK_FLICK_VELOCITY = 900f   // px/s: flick commits tab
    const val SHEET_DISMISS_VELOCITY = 1100f
}

/** True when the user (Settings toggle) or the system (animator
 *  duration scale 0) asked for reduced motion. */
val LocalReducedMotion = staticCompositionLocalOf { false }

@Composable
fun systemReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (_: Exception) { false }
    }
}

/**
 * Press feedback on pointer-down (skills: scale 0.97, 100-160ms,
 * transform only). Reduced motion = no scale, ripple only.
 */
@Composable
fun Modifier.pressable(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClick: () -> Unit,
): Modifier {
    val reduced = LocalReducedMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) Motion.PRESS_SCALE else 1f,
        animationSpec = tween(Motion.PRESS_MS), label = "pressScale")
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled, role = role, onClick = onClick)
}

/** Light haptic for meaningful commits only (dock snap, save, toggle). */
@Composable
fun rememberHaptic(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    val reduced = LocalReducedMotion.current
    return remember(haptics, reduced) {
        { if (!reduced) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
}

/** Skeleton placeholder, same size as the card it stands in for
 *  (layout-shift rule: reserve space, never spinner-then-jump). */
@Composable
fun SkeletonCard(modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    var alpha by remember { mutableFloatStateOf(0.55f) }
    LaunchedEffect(reduced) {
        if (reduced) { alpha = 0.7f; return@LaunchedEffect }
        while (true) {
            alpha = if (alpha > 0.7f) 0.45f else 0.85f
            delay(650)
        }
    }
    val bar = TK.ChipBg.copy(alpha = alpha)
    GlassCard(modifier = modifier.fillMaxWidth()
        .padding(horizontal = Space.screen, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.weight(1f)) {
                Box(Modifier.width(90.dp).height(10.dp)
                    .clip(RoundedCornerShape(5.dp)).background(bar))
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth(0.92f).height(16.dp)
                    .clip(RoundedCornerShape(5.dp)).background(bar))
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(0.7f).height(16.dp)
                    .clip(RoundedCornerShape(5.dp)).background(bar))
                Spacer(Modifier.height(12.dp))
                Box(Modifier.width(70.dp).height(10.dp)
                    .clip(RoundedCornerShape(5.dp)).background(bar))
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(84.dp).clip(RoundedCornerShape(Radius.thumb))
                .background(bar))
        }
    }
}

@Composable
fun SkeletonList(count: Int = 4) {
    Column { repeat(count) { SkeletonCard() } }
}
