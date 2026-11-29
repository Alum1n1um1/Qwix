package com.example.qwix.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Un dé dessiné avec ses points. [value] = 0 → face inconnue ("?"). */
@Composable
fun DieFace(
    value: Int,
    background: Color,
    pipColor: Color,
    modifier: Modifier = Modifier,
    dieSize: Dp = 44.dp
) {
    val shape = RoundedCornerShape(dieSize * 0.2f)
    Box(
        modifier = modifier
            .size(dieSize)
            .shadow(3.dp, shape)
            .background(background, shape)
            .border(1.dp, Color.Black.copy(alpha = 0.25f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (value !in 1..6) {
            Text("?", color = pipColor, fontWeight = FontWeight.Bold)
            return@Box
        }
        Canvas(Modifier.fillMaxSize().padding(dieSize * 0.14f)) {
            val r = size.minDimension * 0.11f
            val w = size.width
            val h = size.height
            fun pip(x: Float, y: Float) = drawCircle(pipColor, r, Offset(w * x, h * y))
            val a = 0.18f
            val m = 0.5f
            val b = 0.82f
            if (value % 2 == 1) pip(m, m)
            if (value >= 2) { pip(a, a); pip(b, b) }
            if (value >= 4) { pip(b, a); pip(a, b) }
            if (value == 6) { pip(a, m); pip(b, m) }
        }
    }
}

@Preview
@Composable
private fun DieFacePreview() {
    DieFace(5, Color.White, Color.Black)
}
