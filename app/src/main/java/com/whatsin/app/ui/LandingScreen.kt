package com.whatsin.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whatsin.app.ui.components.PopButton
import com.whatsin.app.ui.components.PopCard
import com.whatsin.app.ui.components.SparkleField
import com.whatsin.app.ui.components.ThemeToggleButton
import com.whatsin.app.ui.components.popIn
import com.whatsin.app.ui.components.popShadow
import com.whatsin.app.ui.components.starPath
import com.whatsin.app.ui.theme.Ink
import com.whatsin.app.ui.theme.LocalThemeController
import com.whatsin.app.ui.theme.LocalWhatsInExtras
import com.whatsin.app.ui.theme.Mango
import com.whatsin.app.ui.theme.ScallopShape
import com.whatsin.app.ui.theme.ThemeMode
import com.whatsin.app.ui.theme.TicketShape
import com.whatsin.app.ui.theme.VerdictAvoid
import com.whatsin.app.ui.theme.VerdictGood
import com.whatsin.app.ui.theme.VerdictOkay
import kotlinx.coroutines.delay

@Composable
fun LandingScreen(
    onGetStarted: () -> Unit,
    onLoginClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalThemeController.current
    val x = LocalWhatsInExtras.current
    val cs = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // ---- Top bar ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .popIn(0),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LogoMark()
            Spacer(Modifier.width(10.dp))
            Text(
                text = "WhatsIn",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = cs.onBackground
            )
            Spacer(Modifier.weight(1f))
            ThemeToggleButton(
                isDark = theme.isDark,
                onClick = { theme.setMode(if (theme.isDark) ThemeMode.LIGHT else ThemeMode.DARK) }
            )
        }

        // ---- Headline ----
        Column(
            modifier = Modifier.popIn(1),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.fillMaxWidth()) {
                SparkleField(
                    modifier = Modifier
                        .matchParentSize(),
                    count = 8,
                    seed = 11,
                    xFrom = 0.62f
                )
                Text(
                    text = buildAnnotatedString {
                        append("Know what's\n")
                        withStyle(SpanStyle(background = x.marker, color = Ink)) { append(" really in ") }
                        append("\nyour snack.")
                    },
                    style = MaterialTheme.typography.displayMedium,
                    color = cs.onBackground
                )
            }
            Text(
                text = "Scan any Indian packaged snack. We decode hidden sugars, INS codes and sneaky front-of-pack claims, then tell you straight: Good, Okay or Avoid.",
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurfaceVariant
            )
        }

        // ---- Live scanning label ----
        LabelScanCard(modifier = Modifier.popIn(2))

        // ---- Features ----
        Text(
            text = "What you get",
            style = MaterialTheme.typography.headlineSmall,
            color = cs.onBackground,
            modifier = Modifier
                .popIn(3)
                .padding(top = 6.dp)
        )

        FeatureTile(
            index = 4,
            badge = "1",
            badgeColor = cs.primary,
            badgeTextColor = cs.onPrimary,
            container = cs.primaryContainer,
            contentColor = cs.onPrimaryContainer,
            title = "Barcode + label OCR",
            description = "Scan a barcode in a second, or snap the ingredient panel when a local snack isn't in the database."
        )
        FeatureTile(
            index = 5,
            badge = "2",
            badgeColor = Mango,
            badgeTextColor = Ink,
            container = cs.secondaryContainer,
            contentColor = cs.onSecondaryContainer,
            title = "Verdicts made for you",
            description = "Clear Good / Okay / Avoid scores that consider your age, with family profiles for diabetes, BP and Veg/Jain on the way."
        )
        FeatureTile(
            index = 6,
            badge = "3",
            badgeColor = cs.tertiary,
            badgeTextColor = cs.onTertiary,
            container = cs.tertiaryContainer,
            contentColor = cs.onTertiaryContainer,
            title = "Better swaps, free AI chat",
            description = "Find cheaper, healthier ₹/100 g alternatives, track your monthly basket and ask questions in plain language."
        )

        // ---- Calls to action ----
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .popIn(7)
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PopButton(
                text = "Create my account",
                onClick = onGetStarted,
                modifier = Modifier.fillMaxWidth(),
                glitter = true
            )
            PopButton(
                text = "I already have an account",
                onClick = onLoginClick,
                modifier = Modifier.fillMaxWidth(),
                container = cs.surface,
                contentColor = cs.onSurface
            )
            Text(
                text = "Informational guidance only, not medical advice.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Logo
// ---------------------------------------------------------------------------

@Composable
private fun LogoMark() {
    val x = LocalWhatsInExtras.current
    val shape = ScallopShape(bumps = 10, depth = 0.08f)
    Box(
        modifier = Modifier
            .size(44.dp)
            .background(Mango, shape)
            .border(2.dp, x.border, shape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(22.dp)) {
            drawPath(starPath(size.width / 2f, size.height / 2f, size.minDimension / 2f), Ink)
        }
    }
}

// ---------------------------------------------------------------------------
// Feature tile
// ---------------------------------------------------------------------------

@Composable
private fun FeatureTile(
    index: Int,
    badge: String,
    badgeColor: Color,
    badgeTextColor: Color,
    container: Color,
    contentColor: Color,
    title: String,
    description: String
) {
    val x = LocalWhatsInExtras.current
    val badgeShape = ScallopShape(bumps = 8, depth = 0.09f)
    PopCard(
        modifier = Modifier
            .fillMaxWidth()
            .popIn(index),
        container = container
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(badgeColor, badgeShape)
                    .border(2.dp, x.border, badgeShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badge,
                    color = badgeTextColor,
                    style = MaterialTheme.typography.titleLarge
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.88f)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// The hero: a food-label ticket that gets "scanned" and stamped with a verdict
// ---------------------------------------------------------------------------

private enum class Tone { GOOD, OKAY, AVOID }

private data class Sample(
    val name: String,
    val sugar: String,
    val salt: String,
    val fat: String,
    val flags: String,
    val score: Int,
    val label: String,
    val tone: Tone
)

private val SAMPLES = listOf(
    Sample("Masala Munch Chips", "3.1 g", "1.9 g", "14 g", "INS 621 · Palm oil · Maida", 38, "AVOID", Tone.AVOID),
    Sample("Oats & Honey Bar", "11 g", "0.3 g", "4 g", "Invert syrup · Honey · Oats", 58, "OKAY", Tone.OKAY),
    Sample("Roasted Chana", "1 g", "0.5 g", "0.6 g", "Chana · Salt", 92, "GOOD", Tone.GOOD)
)

@Composable
private fun LabelScanCard(modifier: Modifier = Modifier) {
    val x = LocalWhatsInExtras.current
    val cs = MaterialTheme.colorScheme

    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3600)
            index = (index + 1) % SAMPLES.size
        }
    }
    val sample = SAMPLES[index]

    val transition = rememberInfiniteTransition(label = "hero")
    val scan by transition.animateFloat(
        initialValue = 0.05f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            tween(2400, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "scanLine"
    )
    val bob by transition.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            tween(1800, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "bob"
    )

    val shape = TicketShape(corner = 26.dp, notchRadius = 13.dp, notchAt = 0.7f)
    val glitter = x.glitter
    val dashColor = x.border.copy(alpha = 0.45f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
            .graphicsLayer { rotationZ = -1.6f }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 6.dp, bottom = 6.dp)
                .height(218.dp)
                .popShadow(shape, x.shadow, 6.dp)
                .background(cs.surface, shape)
                .border(2.dp, x.border, shape)
                .clip(shape)
                .drawWithContent {
                    drawContent()
                    // tear-off dashed line between the two notches
                    val y = size.height * 0.7f
                    drawLine(
                        color = dashColor,
                        start = Offset(26.dp.toPx(), y),
                        end = Offset(size.width - 26.dp.toPx(), y),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
                    )
                    // glitter scan line
                    val sy = size.height * scan
                    val glow = 46.dp.toPx()
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                glitter[1].copy(alpha = 0.28f),
                                Color.Transparent
                            ),
                            startY = sy - glow,
                            endY = sy + glow
                        ),
                        topLeft = Offset(0f, sy - glow),
                        size = Size(size.width, glow * 2)
                    )
                    drawLine(
                        brush = Brush.horizontalGradient(glitter),
                        start = Offset(0f, sy),
                        end = Offset(size.width, sy),
                        strokeWidth = 3.dp.toPx()
                    )
                }
        ) {
            AnimatedContent(
                targetState = sample,
                transitionSpec = {
                    (fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 8 }) togetherWith
                        fadeOut(tween(180))
                },
                label = "sample",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 22.dp, end = 22.dp, top = 20.dp)
            ) { s ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "JUST SCANNED",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary
                    )
                    Text(
                        text = s.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface,
                        modifier = Modifier.padding(end = 70.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NutrientPill("Sugar", s.sugar)
                        NutrientPill("Salt", s.salt)
                        NutrientPill("Sat. fat", s.fat)
                    }
                    Text(
                        text = s.flags,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Scored from per-100 g label data",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 22.dp, bottom = 18.dp)
            )
        }

        // Verdict sticker
        AnimatedContent(
            targetState = sample,
            transitionSpec = {
                (scaleIn(spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.2f) +
                    fadeIn(tween(150))) togetherWith
                    (scaleOut(tween(160), targetScale = 0.6f) + fadeOut(tween(120)))
            },
            label = "sticker",
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 4.dp, y = (-20).dp)
                .graphicsLayer {
                    rotationZ = 12f
                    translationY = bob.dp.toPx()
                }
        ) { s ->
            VerdictSticker(score = s.score, label = s.label, tone = s.tone)
        }
    }
}

@Composable
private fun NutrientPill(label: String, value: String) {
    val x = LocalWhatsInExtras.current
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .background(cs.surfaceVariant, shape)
            .border(1.5.dp, x.border.copy(alpha = 0.6f), shape)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
    }
}

@Composable
private fun VerdictSticker(score: Int, label: String, tone: Tone) {
    val x = LocalWhatsInExtras.current
    val shape = ScallopShape(bumps = 14, depth = 0.06f)
    val (fill, textColor) = when (tone) {
        Tone.AVOID -> VerdictAvoid to Color.White
        Tone.OKAY -> VerdictOkay to Ink
        Tone.GOOD -> VerdictGood to Ink
    }
    Box(
        modifier = Modifier
            .size(94.dp)
            .popShadow(shape, x.shadow, 4.dp)
            .background(fill, shape)
            .border(2.dp, x.border, shape),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                color = textColor,
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp, lineHeight = 32.sp)
            )
            Text(
                text = label,
                color = textColor,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
