package com.hexrush.hexvoice

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The HexVoice logo: a hexagon with five sound bars. Bars dance when animate = true.
@Composable
fun HexLogo(logoSize: Dp, animate: Boolean = true) {
    val t = rememberInfiniteTransition(label = "logo")
    val phase by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    Canvas(Modifier.size(logoSize)) {
        val w = this.size.width
        val cx = w / 2f
        val cy = w / 2f
        val r = w * 0.46f
        val hex = Path()
        for (i in 0..5) {
            val a = (-90.0 + 60.0 * i) * PI / 180.0
            val x = cx + r * cos(a).toFloat()
            val y = cy + r * sin(a).toFloat()
            if (i == 0) hex.moveTo(x, y) else hex.lineTo(x, y)
        }
        hex.close()
        drawPath(
            hex,
            brush = Brush.linearGradient(
                listOf(Color(0xFFFF4D6D), Color(0xFFE51E46), Color(0xFF9E1232))
            ),
            style = Stroke(width = w * 0.06f, join = StrokeJoin.Round)
        )
        val base = floatArrayOf(0.16f, 0.30f, 0.44f, 0.30f, 0.16f)
        for (i in 0 until 5) {
            val k = if (animate) {
                0.7f + 0.3f * sin(2.0 * PI * (phase + i * 0.17)).toFloat()
            } else 1f
            val h = base[i] * w * k
            val x = cx + (i - 2) * w * 0.095f
            drawLine(
                Color.White,
                Offset(x, cy - h / 2f),
                Offset(x, cy + h / 2f),
                strokeWidth = w * 0.056f,
                cap = StrokeCap.Round
            )
        }
    }
}
