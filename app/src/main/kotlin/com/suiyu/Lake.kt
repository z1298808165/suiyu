package com.suiyu

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform

internal fun DrawScope.lake(dark: Boolean) {
  val water = if (dark) Color(0xFF477F85) else Color(0xFF66AAA9)
  val sun = if (dark) Color(0xFFF2D7A2) else Color(0xFFFFB75D)
  withTransform({ scale(size.width / 365f, size.height / 218f, Offset.Zero) }) {
    drawCircle(sun.copy(alpha = 0.17f), 39f, Offset(289f, 66f))
    drawCircle(sun, 26f, Offset(289f, 66f))
    for (i in 0..2) {
      val dy = i * 20f
      val ridge =
          Path().apply {
            moveTo(0f, 120f + dy)
            cubicTo(190f, 193f, 260f, 80f + dy, 280f, 96f + dy)
            quadraticTo(315f, 95f + dy, 365f, 42f + dy)
            lineTo(365f, 218f)
            lineTo(0f, 218f)
            close()
          }
      drawPath(ridge, water.copy(alpha = 0.26f + i * 0.17f))
    }
    drawRect(water, Offset(0f, 155f), Size(365f, 63f))
    for (i in 0..28) {
      val origin = Offset((i * 127 % 365).toFloat(), 157f + i * 2f)
      drawLine(Color.White.copy(alpha = 0.36f), origin, origin + Offset(20f, 0f), 1f)
    }
    drawPath(
        Path().apply {
          moveTo(247f, 166f)
          lineTo(266f, 125f)
          lineTo(266f, 166f)
          close()
          moveTo(270f, 166f)
          lineTo(270f, 140f)
          lineTo(284f, 166f)
          close()
        },
        Color.White,
    )
    drawPath(
        Path().apply {
          moveTo(243f, 169f)
          lineTo(288f, 169f)
          lineTo(280f, 176f)
          lineTo(250f, 176f)
          close()
        },
        Color(0xFF254653),
    )
  }
}
