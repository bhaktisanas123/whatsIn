package com.whatsin.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

val WhatsInShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

/** A food-label / receipt ticket: rounded rectangle with a semicircle notch cut into each side. */
class TicketShape(
    private val corner: Dp = 24.dp,
    private val notchRadius: Dp = 12.dp,
    private val notchAt: Float = 0.7f
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { corner.toPx() }
        val r = with(density) { notchRadius.toPx() }
        val cy = size.height * notchAt

        val base = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(c, c)))
        }
        val left = Path().apply { addOval(Rect(Offset(-r, cy - r), Size(2 * r, 2 * r))) }
        val right = Path().apply { addOval(Rect(Offset(size.width - r, cy - r), Size(2 * r, 2 * r))) }

        val step1 = Path.combine(PathOperation.Difference, base, left)
        val result = Path.combine(PathOperation.Difference, step1, right)
        return Outline.Generic(result)
    }
}

/** A wavy-edged sticker/badge circle. */
class ScallopShape(
    private val bumps: Int = 12,
    private val depth: Float = 0.07f
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val base = min(cx, cy) / (1f + depth)
        val path = Path()
        val steps = 180
        for (i in 0..steps) {
            val a = (i.toFloat() / steps) * 2f * PI.toFloat()
            val r = base * (1f + depth * cos(bumps * a))
            val x = cx + r * cos(a)
            val y = cy + r * sin(a)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}
