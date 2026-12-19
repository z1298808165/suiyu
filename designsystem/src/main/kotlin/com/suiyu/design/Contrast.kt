package com.suiyu.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

internal fun contrast(a: Color, b: Color): Float {
  val first = a.luminance() + 0.05f
  val second = b.luminance() + 0.05f
  return maxOf(first, second) / minOf(first, second)
}

internal data class ButtonColors(val fill: Color, val ink: Color)

internal fun buttonColors(primary: Color, dark: Boolean): ButtonColors {
  val paper = if (dark) Color(0xFF101416) else Color.White
  val strong = if (dark) Color.White else Color(0xFF0F1519)
  val fill = primary.copy(alpha = if (dark) 0.22f else 0.14f).compositeOver(paper)
  val tinted = primary.copy(alpha = 0.54f).compositeOver(strong)
  // 给玻璃合成和字体栅格化留出余量。
  return ButtonColors(fill, if (contrast(tinted, fill) >= 6f) tinted else strong)
}
