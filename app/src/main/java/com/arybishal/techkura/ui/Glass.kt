package com.arybishal.techkura.ui

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * FileSpace v0.3.0 transparent glass, copied verbatim (user order
 * 2026-12-27: exact same, not lighter) — tokens/alphas/AGSL lens/
 * blur/rim/topology/drag/toggle identical; only accent adapted to
 * TechKura blue, red logo exception. No solid white backing behind
 * masthead/dock: content recorded, glass siblings above draw it
 * back through RenderEffect blur (API 31+) + AGSL lens (API 33+).
 * Max 2 real-blur surfaces; cards/chips/buttons tint.
 */
object GlassTokens {
    const val SurfaceAlpha = 0.62f // raised v0.2.1: readability over busy content
    const val FallbackAlpha = 0.94f
    const val CardAlpha = 0.96f // near-opaque single surface v0.2.1
    const val PanelAlpha = 0.92f
    const val ChipAlpha = 0.94f
    const val DialogAlpha = 0.97f
    const val HighlightAlpha = 0.35f
    const val BorderAlphaLight = 0.55f
    const val BorderAlphaDark = 0.22f
    val BlurRadius = 6.dp // v2.2.5 ANR: cheaper blur, same transparent look
    val LensHeight = 24.dp // kit v2 R1
    val LensAmount = 36.dp
    val ButtonBlurRadius = 4.dp
    val ButtonLensHeight = 16.dp
    val ButtonLensAmount = 30.dp
    val BarShadow = 0.dp // kit v2 R3
    val CardShadow = 0.dp
    const val MinBlurApi = 31
    const val MinLensApi = 33
    const val MinIntensity = 0.4f
    const val MaxIntensity = 1.6f
    const val RimAlpha = 0.45f
    const val SelectedAlpha = 0.22f
    val GlassSurface = Color(0xFFFAFAFA)
    val GlassBorder = Color.White.copy(alpha = BorderAlphaLight)
    val Accent = Color(0xFF0A84FF)
}

data class GlassConfig(val enabled: Boolean = true, val intensity: Float = 1f)

val LocalGlassConfig = staticCompositionLocalOf { GlassConfig() }

/** Frame watchdog: if real blur/lens makes frames slow on this
 *  phone, glass auto-degrades to translucent tint (still glassy,
 *  no recording/blur cost) instead of hanging. Set by TechKuraApp. */
object GlassPerf { var degraded by mutableStateOf(false) }

fun clampGlassIntensity(v: Float): Float =
    if (v.isNaN()) 1f else v.coerceIn(GlassTokens.MinIntensity, GlassTokens.MaxIntensity)

/** Real recorded blur only when glass is on, a backdrop sibling
 *  exists, and the platform has RenderEffect blur (API 31+). */
fun shouldUseRealBlur(sdkInt: Int, enabled: Boolean, hasBackdrop: Boolean): Boolean =
    enabled && hasBackdrop && sdkInt >= GlassTokens.MinBlurApi

fun shouldUseLens(sdkInt: Int, enabled: Boolean, hasBackdrop: Boolean): Boolean =
    shouldUseRealBlur(sdkInt, enabled, hasBackdrop) && sdkInt >= GlassTokens.MinLensApi

/** Blur radius in px for a token radius at a user intensity. */
fun glassBlurPx(radiusDp: Float, intensity: Float, density: Float): Float =
    radiusDp * clampGlassIntensity(intensity) * density

/** Alpha a tint surface uses: kit alpha when glass is on, near-opaque
 *  when off (readability kill-switch). */
fun glassTintAlpha(kitAlpha: Float, enabled: Boolean): Float =
    if (enabled) kitAlpha else 0.97f

/** Glass surface base colour adapted to the FileSpace theme:
 *  kit #FAFAFA light / #121212 dark (AMOLED keeps #121212 so glass
 *  stays visible on true black). */
@Composable
fun glassSurfaceColor(): Color {
    val bg = MaterialTheme.colorScheme.background
    val dark = (0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue) < 0.5f
    return if (dark) Color(0xFF121212) else Color(0xFFFAFAFA)
}

@Composable
fun glassBorderColor(): Color {
    val bg = MaterialTheme.colorScheme.background
    val dark = (0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue) < 0.5f
    // Light: white border on white was invisible (v0.2.1 screenshot);
    // depth from a faint dark hairline instead. Dark keeps kit white.
    return if (dark) Color.White.copy(alpha = GlassTokens.BorderAlphaDark)
           else Color.Black.copy(alpha = 0.10f)
}

/** Recorded content layer handle. Created per screen that has real
 *  glass siblings; [contentPos] tracks where the recorded layer sits
 *  so a sibling can draw the exact region behind itself. */
class GlassBackdrop(val layer: GraphicsLayer) {
    var contentPos: Offset by mutableStateOf(Offset.Zero)
    var hasContentPos: Boolean by mutableStateOf(false)
}

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

/** Wrap ONLY the scrollable content layer. Glass siblings go ABOVE
 *  this in the same parent — never inside it. */
fun Modifier.recordGlassContent(backdrop: GlassBackdrop): Modifier =
    if (GlassPerf.degraded) this else this.onGloballyPositioned {
        backdrop.contentPos = it.positionInRoot()
        backdrop.hasContentPos = true
    }.drawWithContent {
        // Guarded (Samachar v1.9.0 lesson): any recording fault
        // falls back to plain content, never a launch crash.
        val ok = runCatching {
            backdrop.layer.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop.layer)
        }.isSuccess
        if (!ok) drawContent()
    }

private const val LENS_SHADER = """
uniform shader content;
uniform float2 size;
uniform float lensHeight;
uniform float lensAmount;
half4 main(float2 coord) {
    float edge = min(min(coord.x, size.x - coord.x),
                     min(coord.y, size.y - coord.y));
    float t = clamp(edge / max(lensHeight, 1.0), 0.0, 1.0);
    float bend = (1.0 - t) * (1.0 - t) * lensAmount;
    float2 center = size * 0.5;
    float2 dir = coord - center;
    float len = max(length(dir), 0.001);
    // Strong concave/convex rim bend (v0.2.1 user point): content
    // behind magnifies/bends at edges+corners, water-like. Was
    // 0.35x = invisible on white; 0.9x with squared falloff.
    float2 sampleCoord = coord - (dir / len) * bend * 0.9;
    return content.eval(sampleCoord);
}
"""

/**
 * The one glass surface modifier (kit glassSurface). With a
 * [backdrop] sibling + API 31+ + glass on: real blur (vibrancy +
 * blur + lens on API 33+) of the recorded content behind this
 * element, kit SurfaceAlpha tint over it, 1dp border, top highlight.
 * Otherwise: plain translucent tint at FallbackAlpha. Any platform
 * effect failure falls back to tint — glass can never crash launch.
 */
@Composable
fun Modifier.glassSurface(
    backdrop: GlassBackdrop?,
    shape: Shape,
    blurRadius: Dp = GlassTokens.BlurRadius,
    lensHeight: Dp = GlassTokens.LensHeight,
    lensAmount: Dp = GlassTokens.LensAmount,
    surfaceAlpha: Float = GlassTokens.SurfaceAlpha,
    shadow: Dp = GlassTokens.BarShadow,
): Modifier {
    val config = LocalGlassConfig.current
    val surface = glassSurfaceColor()
    val border = glassBorderColor()
    val effectLayer = rememberGraphicsLayer()
    var surfacePos by remember { mutableStateOf(Offset.Zero) }
    var hasSurfacePos by remember { mutableStateOf(false) }
    val lensShader = remember {
        if (Build.VERSION.SDK_INT >= GlassTokens.MinLensApi) {
            runCatching { RuntimeShader(LENS_SHADER) }.getOrNull()
        } else null
    }
    val realBlur = !GlassPerf.degraded && shouldUseRealBlur(
        Build.VERSION.SDK_INT, config.enabled, backdrop != null) &&
        backdrop!!.hasContentPos && hasSurfacePos
    val intensity = clampGlassIntensity(config.intensity)
    val density = LocalDensity.current.density

    // NO shadow under translucent glass (v0.2.1): it showed as a
    // grey frame + white inner band on cards/circles/bars.
    var m: Modifier = this
    if (backdrop != null) {
        m = m.onGloballyPositioned {
            surfacePos = it.positionInRoot(); hasSurfacePos = true
        }
    }
    m = m.drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = Path().apply {
            when (outline) {
                is Outline.Rounded -> addRoundRect(outline.roundRect)
                is Outline.Rectangle -> addRect(outline.rect)
                is Outline.Generic -> addPath(outline.path)
            }
        }
        var drewBlur = false
        if (realBlur && backdrop != null && size.width > 0f && size.height > 0f) {
            drewBlur = runCatching {
                val blurPx = glassBlurPx(blurRadius.value, intensity, density)
                    .coerceAtLeast(0.1f)
                var effect: RenderEffect = RenderEffect.createBlurEffect(
                    blurPx, blurPx, Shader.TileMode.CLAMP)
                // Vibrancy: gentle saturation lift, chained under blur.
                val cm = ColorMatrix().apply { setSaturation(1.25f) }
                effect = RenderEffect.createChainEffect(
                    effect,
                    RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm)))
                if (lensShader != null &&
                    shouldUseLens(Build.VERSION.SDK_INT, config.enabled, true)) {
                    lensShader.setFloatUniform("size", size.width, size.height)
                    lensShader.setFloatUniform("lensHeight",
                        glassBlurPx(lensHeight.value, intensity, density))
                    lensShader.setFloatUniform("lensAmount",
                        glassBlurPx(lensAmount.value, intensity, density))
                    effect = RenderEffect.createChainEffect(
                        RenderEffect.createRuntimeShaderEffect(lensShader, "content"),
                        effect)
                }
                val offset = surfacePos - backdrop.contentPos
                effectLayer.record(
                    IntSize(size.width.roundToInt().coerceAtLeast(1),
                        size.height.roundToInt().coerceAtLeast(1))) {
                    translate(-offset.x, -offset.y) { drawLayer(backdrop.layer) }
                }
                effectLayer.renderEffect = effect.asComposeRenderEffect()
                clipPath(path) {
                    drawLayer(effectLayer)
                    drawRect(surface.copy(alpha = surfaceAlpha))
                }
                true
            }.getOrDefault(false)
        }
        if (!drewBlur) {
            clipPath(path) {
                drawRect(surface.copy(
                    alpha = glassTintAlpha(GlassTokens.FallbackAlpha, config.enabled)))
            }
        }
        // Specular rim (v0.2.1): bright edge stroke so the lens
        // rim reads over folder rows/text, not only on white.
        drawPath(path, Color.White.copy(alpha = 0.45f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 1.5f * density))
    }
    return m.border(1.dp, border, shape)
}

/** Translucent glass tint for in-content surfaces (cards, chips,
 *  search, panels inside recorded content): kit alpha + border +
 *  highlight, never recorded blur. */
@Composable
fun Modifier.glassTint(
    shape: Shape,
    alpha: Float = GlassTokens.CardAlpha,
    shadow: Dp = GlassTokens.CardShadow,
): Modifier {
    val config = LocalGlassConfig.current
    val surface = glassSurfaceColor()
    val border = glassBorderColor()
    // Light theme: #FAFAFA at card alpha over white is invisible, so
    // tint from the theme container colour family instead (kit
    // colours adapt to the app theme); dark keeps kit #121212.
    val bg = MaterialTheme.colorScheme.background
    val dark = (0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue) < 0.5f
    val tintBase = MaterialTheme.colorScheme.surfaceContainerLow
    // No shadow: depth via border + alpha only (v0.2.1 defect fix).
    return this
        .clip(shape)
        .background(tintBase.copy(alpha = glassTintAlpha(alpha, config.enabled)), shape)
        .border(1.dp, border, shape)
}


/** In-content glass card: FileSpace glassTint, CardAlpha verbatim. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var m = modifier.glassTint(shape, GlassTokens.CardAlpha)
    if (onClick != null) m = m.clickable(role = Role.Button, onClick = onClick)
    Box(m) { content() }
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    content: @Composable () -> Unit,
) {
    Box(modifier.glassTint(shape, GlassTokens.PanelAlpha)) { content() }
}

/** Filter chip: FileSpace ChipAlpha tint, accent selected, never wraps. */
@Composable
fun GlassChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 40.dp)
            .then(if (selected) Modifier.clip(RoundedCornerShape(999.dp))
                .background(GlassTokens.Accent.copy(alpha = 0.88f), RoundedCornerShape(999.dp))
                .border(1.dp, GlassTokens.Accent, RoundedCornerShape(999.dp))
            else Modifier.glassTint(RoundedCornerShape(999.dp), GlassTokens.ChipAlpha))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else TK.Ink,
            maxLines = 1, softWrap = false)
    }
}

/** Glass icon button inside bars/cards: FileSpace chip tint circle. */
@Composable
fun BarIconButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    badge: Int = 0,
    size: Dp = 48.dp,
    onClick: () -> Unit,
) {
    Box(modifier.size(size)) {
        Box(
            Modifier.size(size)
                .glassTint(CircleShape, GlassTokens.ChipAlpha)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint ?: TK.Ink,
                modifier = Modifier.size(size * 0.52f))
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

/** Pill glass button: FileSpace chip tint / accent primary. */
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
        modifier.heightIn(min = 48.dp)
            .then(if (primary) Modifier.clip(RoundedCornerShape(999.dp))
                .background(GlassTokens.Accent.copy(alpha = if (enabled) 0.88f else 0.35f),
                    RoundedCornerShape(999.dp))
                .border(1.dp, GlassTokens.Accent, RoundedCornerShape(999.dp))
            else Modifier.glassTint(RoundedCornerShape(999.dp), GlassTokens.ChipAlpha))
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
        Text(text, style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (primary) Color.White else TK.Ink,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Tint bar inside recorded content (reader/settings top bars). */
@Composable
fun Modifier.glassTintBar(shape: Shape = RoundedCornerShape(999.dp)): Modifier =
    this.glassTint(shape, GlassTokens.PanelAlpha)

/** iPhone glass toggle (v0.2.1): translucent track, glass thumb
 *  with lens rim highlight, spring slide, tap + drag thumb.
 *  Single surface, readable light/dark. */
@Composable
fun GlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit,
                description: String = "") {
    val config = LocalGlassConfig.current
    val offset by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = 0.75f, stiffness = 600f), label = "glassSwitch")
    var dragX by remember { mutableStateOf<Float?>(null) }
    Box(
        Modifier.size(width = 51.dp, height = 48.dp)
            .semantics {
                contentDescription = description
                role = Role.Switch
            }
            .pointerInput(checked) {
                detectTapGestures { onCheckedChange(!checked) }
            }
            .pointerInput(checked) {
                detectHorizontalDragGestures(
                    onDragStart = { dragX = it.x },
                    onHorizontalDrag = { change, _ ->
                        change.consume(); dragX = change.position.x },
                    onDragEnd = {
                        val x = dragX ?: 0f
                        onCheckedChange(x > size.width / 2f); dragX = null },
                    onDragCancel = { dragX = null },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // Translucent glass track.
        Box(Modifier.size(width = 51.dp, height = 31.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (checked) GlassTokens.Accent.copy(
                    alpha = if (config.enabled) 0.62f else 1f) // kit v2 R13
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (config.enabled) 0.34f else 0.45f),
                RoundedCornerShape(999.dp))
            .border(1.dp, Color.White.copy(alpha = 0.45f),
                RoundedCornerShape(999.dp)))
        // Glass thumb with lens rim.
        Box(Modifier.offset(x = 2.dp + offset)
            .size(27.dp)
            .shadow(2.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White.copy(
                alpha = if (config.enabled) 0.94f else 1f), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape))
    }
}

/** iOS-style slider (kit LumaSlider): continuous track, visible
 *  26dp thumb, 48dp target, tap + drag, accessibility progress. */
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
        modifier.fillMaxWidth().height(48.dp)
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
        Box(Modifier.fillMaxWidth().height(6.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)))
        Box(Modifier.size(width = 13.dp + (trackWidth - 26.dp) * fraction, height = 6.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xFF0A84FF)))
        Box(Modifier.offset(x = (trackWidth - 26.dp) * fraction)
            .size(26.dp)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White, CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
    }
}

/** Tab-pill drag: fraction across pill -> tab index (midpoint
 *  crossing switches highlight; release commits). Pure/tested. */
fun tabIndexForFraction(fraction: Float, count: Int): Int =
    if (count <= 1) 0 else (fraction.coerceIn(0f, 0.999f) * count).toInt()
        .coerceIn(0, count - 1)
