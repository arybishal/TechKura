package com.arybishal.techkura.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/**
 * iPhone Liquid Glass System (LiquidGlassKit, from Luma Gallery v0.2.0)
 * adapted to TechKura: light/white surfaces, blue accent, red logo only.
 * Tokens (alpha/blur/lens) are the kit values — never hard-code elsewhere.
 *
 * GLASS TOPOLOGY (crash-safe, never break): a glass element must never be
 * inside the layer it records. TechKuraApp records ONLY the screen content
 * with Modifier.layerBackdrop(backdrop); the glass masthead and the
 * floating glass dock are siblings ABOVE that layer — the only two
 * real-blur surfaces. In-content cards/chips/search/Listen bar and
 * dialogs/sheets/update card use translucent tint, never drawBackdrop.
 */
object GlassTokens {
    const val SurfaceAlpha = 0.38f      // onDrawSurface rect over real blur
    const val FallbackAlpha = 0.78f     // plain translucent fallback
    const val CardAlpha = 1f         // in-content cards
    const val PanelAlpha = 0.72f        // panels / Listen bar / toast
    const val ChipAlpha = 0.58f         // filter chips, search field
    const val DialogAlpha = 0.96f       // dialogs/sheets/menus
    const val HighlightAlpha = 0.35f    // top edge highlight
    const val BorderAlphaLight = 0.55f
    val BarShadow = 12.dp
    val CardShadow = 0.dp
    val BlurRadius = 10.dp
    val LensHeight = 26.dp
    val LensAmount = 40.dp
    val ButtonBlurRadius = 4.dp
    val ButtonLensHeight = 12.dp
    val ButtonLensAmount = 24.dp
    const val MinBlurApi = 31           // RenderEffect
    const val MinLensApi = 33           // RuntimeShader

    val GlassSurface = Color(0xFFFAFAFA)
    val GlassBorder = Color.White.copy(alpha = BorderAlphaLight)
    val Accent = Color(0xFF0A84FF)      // iOS blue — TechKura blue accent
}

data class GlassConfig(val enabled: Boolean = true, val intensity: Float = 1f)

val LocalGlassConfig = staticCompositionLocalOf { GlassConfig() }

/** Real liquid glass when supported + enabled, else plain translucent.
 *  The ONLY place drawBackdrop is called. */
@Composable
fun Modifier.glassSurface(
    backdrop: Backdrop?,
    shape: Shape,
    blurRadius: Dp = GlassTokens.BlurRadius,
    lensHeight: Dp = GlassTokens.LensHeight,
    lensAmount: Dp = GlassTokens.LensAmount,
    surfaceAlpha: Float = GlassTokens.SurfaceAlpha,
): Modifier {
    val config = LocalGlassConfig.current
    val useBackdrop = config.enabled && backdrop != null &&
        Build.VERSION.SDK_INT >= GlassTokens.MinBlurApi
    return if (useBackdrop) {
        val intensity = config.intensity.coerceIn(0.4f, 1.6f)
        val surface = GlassTokens.GlassSurface.copy(alpha = surfaceAlpha)
        this.shadow(GlassTokens.BarShadow, shape, clip = false)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur((blurRadius.value * intensity).dp.toPx())
                    if (Build.VERSION.SDK_INT >= GlassTokens.MinLensApi) {
                        lens(
                            (lensHeight.value * intensity).dp.toPx(),
                            (lensAmount.value * intensity).dp.toPx(),
                        )
                    }
                },
                onDrawSurface = { drawRect(surface) },
            ).border(1.dp, GlassTokens.GlassBorder, shape)
    } else {
        this.shadow(GlassTokens.BarShadow, shape, clip = false)
            .clip(shape)
            .background(
                GlassTokens.GlassSurface.copy(alpha = GlassTokens.FallbackAlpha), shape)
            .border(1.dp, GlassTokens.GlassBorder, shape)
    }
}

/** Translucent glass-look card for use INSIDE recorded content. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val glassOn = LocalGlassConfig.current.enabled
    var m = modifier
        .shadow(GlassTokens.CardShadow, shape, clip = false)
        .clip(shape)
        .background(
            GlassTokens.GlassSurface.copy(
                alpha = if (glassOn) GlassTokens.CardAlpha else 0.97f),
            shape)
        .border(1.dp, GlassTokens.GlassBorder, shape)
    if (onClick != null) m = m.clickable(role = Role.Button, onClick = onClick)
    Box(m) { content() }
}

/** Translucent panel (Listen bar, toast, sheet sections): tint only —
 *  these live inside recorded content or separate windows. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    content: @Composable () -> Unit,
) {
    val glassOn = LocalGlassConfig.current.enabled
    Box(
        modifier
            .shadow(GlassTokens.CardShadow, shape, clip = false)
            .clip(shape)
            .background(
                GlassTokens.GlassSurface.copy(
                    alpha = if (glassOn) GlassTokens.PanelAlpha else 0.97f),
                shape)
            .border(1.dp, GlassTokens.GlassBorder, shape)
    ) { content() }
}

/** Filter chip: ChipAlpha glass pill, accent when selected. */
@Composable
fun GlassChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (selected) GlassTokens.Accent.copy(alpha = 0.88f)
                else GlassTokens.GlassSurface.copy(alpha = GlassTokens.ChipAlpha),
                RoundedCornerShape(999.dp),
            )
            .border(1.dp, if (selected) GlassTokens.Accent else GlassTokens.GlassBorder,
                RoundedCornerShape(999.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else TK.Ink, maxLines = 1)
    }
}

/** Plain icon button for inside glass bars / cards (no own backdrop). */
@Composable
fun BarIconButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    badge: Int = 0,
    onClick: () -> Unit,
) {
    Box(modifier.size(48.dp)) {
        Box(
            Modifier.size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint ?: TK.Ink,
                modifier = Modifier.size(24.dp))
        }
        if (badge > 0) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp)
                .clip(RoundedCornerShape(10.dp)).background(TK.Red)
                .padding(horizontal = 6.dp, vertical = 1.dp)) {
                Text(if (badge > 99) "99+" else "$badge", color = Color.White,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Pill glass button; primary = accent. Tint only (backdrop=null) when
 *  inside recorded content or a separate window. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (primary) GlassTokens.Accent.copy(alpha = if (enabled) 0.88f else 0.35f)
                else GlassTokens.GlassSurface.copy(alpha = GlassTokens.ChipAlpha),
                RoundedCornerShape(999.dp),
            )
            .border(1.dp, if (primary) GlassTokens.Accent else GlassTokens.GlassBorder,
                RoundedCornerShape(999.dp))
            .clickable(role = Role.Button, enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null,
                tint = if (primary) Color.White else TK.Ink,
                modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text, style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (primary) Color.White else TK.Ink,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** iOS-style switch (kit LumaSwitch, 0.82 scale). */
@Composable
fun GlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, description: String) {
    // Translucent iPhone glass toggle: spring thumb with overshoot.
    val fraction by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = 0.55f, stiffness = 380f),
        label = "glassToggle")
    Box(
        Modifier.size(width = 54.dp, height = 32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (checked) GlassTokens.Accent.copy(alpha = 0.75f)
                else TK.Muted.copy(alpha = 0.35f),
                RoundedCornerShape(999.dp))
            .border(1.dp, GlassTokens.GlassBorder, RoundedCornerShape(999.dp))
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = (3 + 22 * fraction).dp)
                .size(26.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f), CircleShape)
                .border(1.dp, GlassTokens.GlassBorder, CircleShape))
    }
}

/**
 * iOS-style slider from the kit (continuous track, visible 26dp thumb,
 * 48dp target, tap + drag) — used for glass intensity.
 */
@Composable
fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    fun valueAt(xPx: Float, widthPx: Float): Float {
        val thumbPx = with(density) { 26.dp.toPx() }
        val usable = (widthPx - thumbPx).coerceAtLeast(1f)
        val f = ((xPx - thumbPx / 2f) / usable).coerceIn(0f, 1f)
        return valueRange.start + f * span
    }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
                setProgress { target ->
                    onValueChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                    onValueChangeFinished?.invoke()
                    true
                }
            }
            .pointerInput(valueRange) {
                detectTapGestures { offset ->
                    onValueChange(valueAt(offset.x, size.width.toFloat()))
                    onValueChangeFinished?.invoke()
                }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        onValueChange(valueAt(offset.x, size.width.toFloat()))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onValueChange(valueAt(change.position.x, size.width.toFloat()))
                    },
                    onDragEnd = { onValueChangeFinished?.invoke() },
                    onDragCancel = { onValueChangeFinished?.invoke() },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val trackWidth = maxWidth
        Box(
            Modifier.fillMaxWidth().height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(TK.Muted.copy(alpha = 0.35f)),
        )
        val fillWidth = 13.dp + (trackWidth - 26.dp) * fraction
        Box(
            Modifier.width(fillWidth).height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(GlassTokens.Accent),
        )
        Box(
            Modifier
                .offset(x = (trackWidth - 26.dp) * fraction)
                .size(26.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White, CircleShape)
                .border(1.dp, TK.Hairline, CircleShape),
        )
    }
}

/** Translucent glass toolbar tint for bars INSIDE recorded content
 *  (reader top bar, screen top bars) — never drawBackdrop there. */
@Composable
fun Modifier.glassTintBar(shape: Shape = RoundedCornerShape(999.dp)): Modifier {
    val glassOn = LocalGlassConfig.current.enabled
    return this
        .shadow(GlassTokens.CardShadow, shape, clip = false)
        .clip(shape)
        .background(
            GlassTokens.GlassSurface.copy(
                alpha = if (glassOn) GlassTokens.PanelAlpha else 0.97f),
            shape)
        .border(1.dp, GlassTokens.GlassBorder, shape)
}
