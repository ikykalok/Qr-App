package com.ikylalok.qr.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.ikylalok.qr.ui.theme.QrColors

@Composable
fun Backdrop(modifier: Modifier = Modifier) {
    val gridPath = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        drawRect(color = QrColors.Lilac)

        // Four layered atmospheric radial gradients matching Backdrop.tsx
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFF6CEE0).copy(alpha = 0.58f), Color.Transparent),
                center = Offset(w * 0.14f, h * 0.58f),
                radius = maxOf(w, h) * 0.56f,
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFBEEEF0).copy(alpha = 0.52f), Color.Transparent),
                center = Offset(w * 0.88f, h * 0.36f),
                radius = maxOf(w, h) * 0.48f,
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFC4ECEE).copy(alpha = 0.45f), Color.Transparent),
                center = Offset(w * 0.22f, h * 0.92f),
                radius = maxOf(w, h) * 0.50f,
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFE2CCF2).copy(alpha = 0.52f), Color.Transparent),
                center = Offset(w * 0.78f, h * 0.84f),
                radius = maxOf(w, h) * 0.46f,
            )
        )

        // Curved perspective grid lines matching Backdrop.tsx
        gridPath.reset()
        val cols = 18
        val rows = 12
        for (i in 0..cols) {
            val t = i.toFloat() / cols
            val xEdge = t * w
            val curve = (0.5f - t) * (w * (190f / 1440f))
            val cx = xEdge + curve
            gridPath.moveTo(xEdge, 0f)
            gridPath.quadraticTo(cx, h * 0.5f, xEdge, h)
        }
        for (i in 0..rows) {
            val t = i.toFloat() / rows
            val yEdge = t * h
            val curve = (0.5f - t) * (h * (130f / 900f))
            val cy = yEdge + curve
            gridPath.moveTo(0f, yEdge)
            gridPath.quadraticTo(w * 0.5f, cy, w, yEdge)
        }
        drawPath(
            path = gridPath,
            color = QrColors.Ink.copy(alpha = 0.065f),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}
