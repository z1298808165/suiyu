package com.suiyu

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

// 以短边为基准，保持蜡烛、花瓣和烟花在宽卡与窄卡上的比例。
internal fun DrawScope.celebration(art: Int, poster: Boolean = false) {
  val w = size.width
  val h = size.height
  val colors =
      when (art) {
        18 -> listOf(Color(0xffffecd3), Color(0xffffb298), Color(0xffff506b))
        19 -> listOf(Color(0xfffff1bf), Color(0xffffdb68), Color(0xffff8553))
        else -> listOf(Color(0xff121841), Color(0xff35246c), Color(0xff9b327d))
      }
  drawRect(Brush.linearGradient(colors, Offset.Zero, Offset(w, h * .4f)))
  val sceneHeight = if (poster) minOf(148f * density, h) else h
  val unit = minOf(w, sceneHeight) / 240f
  val x = if (poster) w / 2 else minOf(w * .73f, w - 85 * unit)
  val y = if (!poster && h > w * 1.3f) h * .68f else sceneHeight * .5f
  repeat(18) { i ->
    val p = Offset(w * ((i * 37 + 3) % 98) / 100, h * ((i * 53 + 8) % 98) / 100)
    val tint =
        if (art == 20 || i % 3 == 0) Color.White
        else if (i % 2 == 0) Color(0xffff324b) else Color(0xff008e87)
    rotate(39f * i, p) {
      drawLine(
          tint.copy(alpha = if (art == 20) .65f else .8f),
          p,
          p + Offset(unit * (2 + i % 5), 0f),
          unit * 2.5f,
          StrokeCap.Round,
      )
    }
  }
  if (art == 20) {
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, Color(0xff101638)),
            startY = h * .7f,
            endY = h,
        ),
    )
    burst(
        Offset(w * (if (poster) .21f else .45f), sceneHeight * .32f),
        46 * unit,
        Color(0xff6cfff6),
    )
    burst(Offset(x, sceneHeight * .46f), 92 * unit, Color(0xffffc24b))
    burst(Offset(w * .84f, sceneHeight * .55f), 56 * unit, Color(0xffff669f))
    repeat(28) { i ->
      val p = Offset(w * (.72f + (i * 17 % 29 - 14) / 100f), h * (.8f + i / 145f))
      drawLine(
          if (i % 2 == 0) Color(0x90ff996a) else Color(0x90ff51a0),
          p,
          p + Offset((i % 8 + 3) * unit, 0f),
          2 * unit,
      )
    }
    return
  }
  translate(x, y) {
    scale(unit, pivot = Offset.Zero) {
      drawCircle(Color(0x50fff8de), 101f, Offset.Zero)
      if (art == 18) berryCake() else bouquet()
    }
  }
}

private fun DrawScope.berryCake() {
  val cream = Color(0xfffff6db)
  val red = Color(0xffdc1746)
  drawOval(Color(0xff137c88), Offset(-87f, 51f), Size(174f, 28f))
  drawOval(Color(0xff73e8dc), Offset(-87f, 46f), Size(174f, 26f))
  drawRoundRect(red, Offset(-70f, -10f), Size(140f, 72f), CornerRadius(13f))
  drawRoundRect(Color(0xffff8b91), Offset(-70f, -10f), Size(140f, 63f), CornerRadius(12f))
  drawRoundRect(cream, Offset(-70f, 30f), Size(140f, 9f), CornerRadius(4f))
  repeat(7) { i -> drawCircle(cream, 11f, Offset(i * 20f - 60f, 5f + 5 * (i % 2))) }
  drawOval(cream, Offset(-71f, -23f), Size(142f, 37f))
  for (i in -1..1) {
    val x = 27f * i
    val y = if (i == 0) -68f else -53f
    drawRoundRect(
        if (i == 0) red else Color(0xff0aa7ae),
        Offset(x - 4f, y),
        Size(8f, -y - 9),
        CornerRadius(2f),
    )
    repeat(4) { n ->
      drawLine(cream, Offset(x - 4f, y + 10 + n * 10), Offset(x + 4f, y + 5 + n * 10), 3f)
    }
    drawCircle(Color(0x60ffea5e), 17f, Offset(x, y - 13))
    drawOval(Color(0xffff7028), Offset(x - 6f, y - 25f), Size(12f, 21f))
    drawCircle(Color(0xfffff188), 4.5f, Offset(x, y - 10))
  }
  for (i in -2..2) {
    val x = 25f * i
    val y = -3f - 2 * i * i
    drawCircle(red, 10f, Offset(x, y))
    drawCircle(Color(0xffff8a73), 3f, Offset(x - 3, y - 4))
    drawOval(Color(0xff008369), Offset(x - 1, y - 13), Size(12f, 6f))
  }
}

private fun DrawScope.bouquet() {
  val knot = Offset(0f, 51f)
  for (i in -3..3) rotate(i * 19f, knot) {
    drawLine(Color(0xff007460), Offset(0f, -60f), Offset(0f, 94f), 4f, StrokeCap.Round)
    drawOval(
        if (i % 2 == 0) Color(0xff009580) else Color(0xff006650),
        Offset(-13f, -72f),
        Size(26f, 75f),
    )
  }
  val scarlet = Color(0xffec1e3f)
  val pink = Color(0xffff4083)
  val white = Color(0xfffff8e7)
  fun flower(x: Float, y: Float, radius: Float, color: Color) {
    val center = Offset(x, y)
    repeat(8) { i ->
      rotate(i * 45f + x, center) {
        drawOval(color, center - Offset(.34f * radius, radius), Size(.68f * radius, radius))
      }
    }
    drawCircle(Color(0xff962138), radius * .34f, center)
    drawCircle(Color(0xffffc820), radius * .23f, center)
  }
  flower(-51f, -35f, 34f, pink)
  flower(-10f, -64f, 38f, scarlet)
  flower(41f, -50f, 27f, white)
  flower(49f, -5f, 38f, Color(0xffee174f))
  flower(-30f, 3f, 24f, white)
  flower(1f, -15f, 35f, Color(0xffff6224))
  flower(14f, 22f, 17f, pink)
  for (sign in listOf(-1f, 1f)) scale(sign, 1f, pivot = knot) {
    drawPath(
        Path().apply {
          moveTo(0f, 51f)
          cubicTo(55f, 9f, 66f, 80f, 0f, 51f)
          cubicTo(22f, 57f, 32f, 83f, 65f, 69f)
          lineTo(60f, 84f)
          cubicTo(24f, 92f, 23f, 64f, 0f, 60f)
          close()
        },
        scarlet,
    )
  }
  drawCircle(Color(0xffbd153e), 8f, knot)
}

private fun DrawScope.burst(center: Offset, radius: Float, tint: Color) {
  drawCircle(
      Brush.radialGradient(listOf(tint.copy(alpha = .6f), Color.Transparent), center, radius),
      radius,
      center,
  )
  repeat(36) { i ->
    rotate(i * 10f, center) {
      val end = center - Offset(0f, radius * (.72f + (i * 17 % 7) * .05f))
      drawLine(
          if (i % 3 == 0) Color.White else tint,
          center - Offset(0f, .23f * radius),
          end,
          radius * .016f,
          StrokeCap.Round,
      )
      drawCircle(Color(0xfffff4bc), radius * .022f, end - Offset(0f, .09f * radius))
    }
  }
  drawCircle(Color(0xfffff8d7), radius * .09f, center)
}
