package com.whatsin.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.whatsin.app.ui.theme.LocalWhatsInExtras
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------
// Hard offset shadow (the "sticker" look)
// ---------------------------------------------------------------------------

fun Modifier.popShadow(shape: Shape, color: Color, offset: Dp = 4.dp): Modifier =
    this.drawBehind {
        val o = offset.toPx()
        val outline = shape.createOutline(size, layoutDirection, this)
        translate(left = o, top = o) {
            fillOutline(outline, color)
        }
    }

private fun DrawScope.fillOutline(outline: Outline, color: Color) {
    when (outline) {
        is Outline.Rectangle -> drawRect(color, outline.rect.topLeft, outline.rect.size)
        is Outline.Rounded -> drawPath(Path().apply { addRoundRect(outline.roundRect) }, color)
        is Outline.Generic -> drawPath(outline.path, color)
    }
}

// ---------------------------------------------------------------------------
// Card
// ---------------------------------------------------------------------------

@Composable
fun PopCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    container: Color = MaterialTheme.colorScheme.surface,
    shadowOffset: Dp = 5.dp,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val x = LocalWhatsInExtras.current
    Column(
        modifier = modifier
            .padding(end = shadowOffset, bottom = shadowOffset)
            .popShadow(shape, x.shadow, shadowOffset)
            .background(container, shape)
            .border(2.dp, x.border, shape)
            .padding(contentPadding),
        content = content
    )
}

// ---------------------------------------------------------------------------
// Button: presses down into its own shadow, optional glitter sweep
// ---------------------------------------------------------------------------

@Composable
fun PopButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    enabled: Boolean = true,
    loading: Boolean = false,
    glitter: Boolean = false,
    height: Dp = 56.dp
) {
    val x = LocalWhatsInExtras.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shadow = 5.dp
    val lift by animateDpAsState(
        targetValue = if (pressed) 0.dp else shadow,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "lift"
    )
    val shape = RoundedCornerShape(18.dp)

    Box(modifier = modifier.padding(end = shadow, bottom = shadow)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .offset {
                    val d = (shadow - lift).roundToPx()
                    IntOffset(d, d)
                }
                .popShadow(shape, x.shadow, lift)
                .background(if (enabled) container else container.copy(alpha = 0.55f), shape)
                .border(2.dp, x.border, shape)
                .clip(shape)
                .then(if (glitter && enabled) Modifier.glitterSweep() else Modifier)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled && !loading,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.5.dp,
                    color = contentColor
                )
            } else {
                Text(
                    text = text,
                    color = contentColor,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Chip (gender etc.)
// ---------------------------------------------------------------------------

@Composable
fun PopChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val x = LocalWhatsInExtras.current
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) cs.primary else cs.surface, label = "chipBg")
    val fg by animateColorAsState(if (selected) cs.onPrimary else cs.onSurface, label = "chipFg")
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(48.dp)
            .background(bg, shape)
            .border(2.dp, x.border, shape)
            .clip(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = fg, style = MaterialTheme.typography.labelLarge)
    }
}

// ---------------------------------------------------------------------------
// Glitter: diagonal shimmer sweep
// ---------------------------------------------------------------------------

@Composable
fun Modifier.glitterSweep(periodMs: Int = 3200, strength: Float = 0.5f): Modifier {
    val transition = rememberInfiniteTransition(label = "sweep")
    val p by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodMs, easing = LinearEasing)),
        label = "sweepP"
    )
    return this.drawWithContent {
        drawContent()
        val prog = p * 1.8f // last ~45% of the cycle is a pause between sweeps
        if (prog <= 1f) {
            val w = size.width
            val h = size.height
            val band = w * 0.3f
            val cx = -band + (w + 2 * band) * prog
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = strength),
                        Color.Transparent
                    ),
                    start = Offset(cx - band, 0f),
                    end = Offset(cx + band, h * 0.5f)
                )
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Glitter: twinkling 4-point stars
// ---------------------------------------------------------------------------

fun starPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    moveTo(cx, cy - r)
    quadraticTo(cx, cy, cx + r, cy)
    quadraticTo(cx, cy, cx, cy + r)
    quadraticTo(cx, cy, cx - r, cy)
    quadraticTo(cx, cy, cx, cy - r)
    close()
}

private class Sparkle(val x: Float, val y: Float, val size: Float, val phase: Float)

@Composable
fun SparkleField(
    modifier: Modifier = Modifier,
    count: Int = 10,
    seed: Int = 3,
    xFrom: Float = 0f
) {
    val colors = LocalWhatsInExtras.current.glitter
    val sparkles = remember(count, seed, xFrom) {
        val r = Random(seed)
        List(count) {
            Sparkle(
                x = xFrom + r.nextFloat() * (1f - xFrom),
                y = r.nextFloat(),
                size = 5f + r.nextFloat() * 11f,
                phase = r.nextFloat()
            )
        }
    }
    val transition = rememberInfiniteTransition(label = "sparkles")
    val p by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing)),
        label = "sparkleP"
    )
    Canvas(modifier) {
        sparkles.forEachIndexed { i, s ->
            val ph = (p + s.phase) % 1f
            val k = sin(ph * 2f * PI.toFloat()) * 0.5f + 0.5f
            val radius = s.size.dp.toPx() * (0.45f + 0.65f * k)
            drawPath(
                path = starPath(s.x * size.width, s.y * size.height, radius),
                color = colors[i % colors.size].copy(alpha = 0.25f + 0.75f * k * k)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Entrance animation: slides up with a springy overshoot, staggered by index
// ---------------------------------------------------------------------------

@Composable
fun Modifier.popIn(index: Int, stepMs: Int = 90): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index * stepMs.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow)
        )
    }
    return this.graphicsLayer {
        val v = progress.value
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - v) * 56.dp.toPx()
        val s = 0.94f + 0.06f * v
        scaleX = s
        scaleY = s
    }
}

// ---------------------------------------------------------------------------
// Sun / moon toggle
// ---------------------------------------------------------------------------

@Composable
fun ThemeToggleButton(
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val x = LocalWhatsInExtras.current
    val shape = CircleShape
    val container by animateColorAsState(
        if (isDark) Color(0xFF3A2C8F) else Color(0xFFFFB020),
        label = "toggleBg"
    )
    val iconColor = if (isDark) Color(0xFFF4EEFF) else Color(0xFF1D1630)
    val rot by animateFloatAsState(
        targetValue = if (isDark) 360f else 0f,
        animationSpec = tween(650),
        label = "toggleRot"
    )
    Box(
        modifier = modifier
            .padding(end = 3.dp, bottom = 3.dp)
            .size(46.dp)
            .popShadow(shape, x.shadow, 3.dp)
            .background(container, shape)
            .border(2.dp, x.border, shape)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val c = center
            val m = size.minDimension
            rotate(rot) {
                if (!isDark) {
                    drawCircle(iconColor, radius = m * 0.24f, center = c)
                    for (i in 0 until 8) {
                        val a = i * (PI / 4).toFloat()
                        val r1 = m * 0.36f
                        val r2 = m * 0.5f
                        drawLine(
                            color = iconColor,
                            start = Offset(c.x + r1 * cos(a), c.y + r1 * sin(a)),
                            end = Offset(c.x + r2 * cos(a), c.y + r2 * sin(a)),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                } else {
                    val big = m * 0.46f
                    val outer = Path().apply { addOval(Rect(center = c, radius = big)) }
                    val cut = Path().apply {
                        addOval(
                            Rect(
                                center = Offset(c.x + big * 0.55f, c.y - big * 0.35f),
                                radius = big * 0.85f
                            )
                        )
                    }
                    drawPath(Path.combine(PathOperation.Difference, outer, cut), iconColor)
                }
            }
        }
    }
}
