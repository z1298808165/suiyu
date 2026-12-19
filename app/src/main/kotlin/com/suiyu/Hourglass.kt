package com.suiyu

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

private val reposeSlope = 0.62f

private fun frac(value: Float): Float = ((value % 1f) + 1f) % 1f

// 沙漏外轮廓：上下两个喇叭形玻璃腔在中间细颈相接。
private fun bulbPath(
    cx: Float,
    mid: Float,
    outer: Float,
    neck: Float,
    top: Float,
    bottom: Float,
): Path {
  val ch = (bottom - top) / 2f
  val shoulder = (outer - neck) * 0.34f
  return Path().apply {
    moveTo(cx - outer, top)
    lineTo(cx + outer, top)
    cubicTo(cx + outer, top + ch * 0.46f, cx + neck + shoulder, mid - ch * 0.11f, cx + neck, mid)
    cubicTo(
        cx + neck + shoulder,
        mid + ch * 0.11f,
        cx + outer,
        bottom - ch * 0.46f,
        cx + outer,
        bottom,
    )
    lineTo(cx - outer, bottom)
    cubicTo(cx - outer, bottom - ch * 0.46f, cx - neck - shoulder, mid + ch * 0.11f, cx - neck, mid)
    cubicTo(cx - neck - shoulder, mid - ch * 0.11f, cx - outer, top + ch * 0.46f, cx - outer, top)
    close()
  }
}

/** 专注倒计时沙漏：上方沙量随进度按漏斗截面积减少，下方按约 32° 休止角堆成圆锥， 运行时细沙从颈口连续落下；暂停时沙面与沙流立即静止。所有变化只由真实的 used/target 驱动。 */
@Composable
internal fun FocusHourglass(progress: Float, running: Boolean, modifier: Modifier = Modifier) {
  val p = palette
  val fraction = progress.coerceIn(0f, 1f)
  var phase by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(running) {
    if (!running) return@LaunchedEffect
    var last = 0L
    while (true) {
      withFrameNanos { frame ->
        if (last != 0L) phase = (phase + (frame - last) / 1_000_000_000f) % 64f
        last = frame
      }
    }
  }
  val sand = p.primary
  val sandLight = lerp(sand, Color.White, 0.34f)
  val sandDeep = lerp(sand, Color.Black, 0.18f)
  val glassLine = p.text.copy(alpha = 0.28f)
  val glassFill = p.page.copy(alpha = 0.55f)
  val capColor = p.text.copy(alpha = 0.78f)
  val highlight = Color.White.copy(alpha = if (p.dark) 0.26f else 0.72f)

  Canvas(modifier) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val capH = h * 0.052f
    val top = capH * 1.18f
    val bottom = h - capH * 1.18f
    val mid = (top + bottom) / 2f
    val outer = w * 0.38f
    val neck = w * 0.052f
    val wall = w * 0.026f

    val outerPath = bulbPath(cx, mid, outer, neck, top, bottom)
    val innerPath = bulbPath(cx, mid, outer - wall, neck * 0.8f, top + wall, bottom - wall)
    drawPath(outerPath, glassFill)

    val innerTop = top + wall
    val innerBottom = bottom - wall
    val topSpan = mid - innerTop
    val v = 1f - fraction
    // 上方沙面：体积分数按喇叭腔截面积换算成高度（宽口段下降慢，靠近细颈时下降快）。
    val surface = mid - topSpan * 0.97f * v.pow(0.62f)
    // 下方沙堆：休止角固定的圆锥，被玻璃壁自然裁切。
    val pileHeight = (innerBottom - mid) * 0.95f * fraction.pow(0.92f)
    val pileTop = innerBottom - pileHeight
    val dip = if (running && v in 0.02f..0.985f) topSpan * 0.055f else 0f

    clipPath(innerPath) {
      if (v > 0.004f) {
        val dipW = max(w * 0.055f, (outer - wall - neck) * 0.26f)
        val fill =
            Path().apply {
              moveTo(cx - outer - wall * 2f, surface)
              lineTo(cx - dipW, surface)
              if (dip > 0f) quadraticTo(cx, surface + dip * 2f, cx + dipW, surface)
              else lineTo(cx + dipW, surface)
              lineTo(cx + outer + wall * 2f, surface)
              lineTo(cx + outer + wall * 2f, mid + 2f)
              lineTo(cx - outer - wall * 2f, mid + 2f)
              close()
            }
        drawPath(
            fill,
            Brush.verticalGradient(listOf(sandLight, sand, sandDeep), startY = surface, endY = mid),
        )
      }
      if (pileHeight > 0.5f) {
        val halfBase = pileHeight / reposeSlope
        val heap =
            Path().apply {
              moveTo(cx - halfBase, innerBottom + 2f)
              lineTo(cx, pileTop)
              lineTo(cx + halfBase, innerBottom + 2f)
              close()
            }
        drawPath(
            heap,
            Brush.verticalGradient(
                listOf(sandLight, sand, sandDeep),
                startY = pileTop,
                endY = innerBottom,
            ),
        )
      }
      // 细沙颗粒纹理：落在沙面与沙堆内部才绘制。
      val dotR = (w * 0.0105f).coerceAtLeast(1.1f)
      for (i in 0 until 20) {
        val px =
            cx - (outer - wall) + frac(sin(i * 12.9898f + 1.3f) * 43758.547f) * (outer - wall) * 2f
        val py = innerTop + frac(sin(i * 78.233f + 0.7f) * 12543.85f) * (innerBottom - innerTop)
        val inTop = py > surface + dip + dotR && py < mid
        val inPile =
            py > pileTop + dotR &&
                py < innerBottom &&
                abs(px - cx) <= (innerBottom - py) / reposeSlope
        if (inTop || inPile) {
          val shade = if (i % 3 == 0) sandLight.copy(alpha = 0.5f) else sandDeep.copy(alpha = 0.26f)
          drawCircle(shade, dotR * (0.7f + 0.5f * frac(sin(i * 3.7f))), Offset(px, py))
        }
      }
      if (running && v > 0.004f) {
        val endY = max(mid + 2f, pileTop)
        drawLine(
            sand.copy(alpha = 0.88f),
            Offset(cx, mid - 2f),
            Offset(cx, endY),
            strokeWidth = (w * 0.03f).coerceAtLeast(2f),
            cap = StrokeCap.Round,
        )
        val grains = 9
        for (i in 0 until grains) {
          val k = frac(phase * 1.7f + i / grains.toFloat())
          val gy = mid + (endY - mid) * k
          val jitter = sin(phase * 2.6f + i * 1.9f) * w * 0.012f * (1f - k * 0.8f)
          drawCircle(
              sandLight.copy(alpha = 0.92f - k * 0.25f),
              max(1.1f, w * 0.012f),
              Offset(cx + jitter, gy),
          )
        }
      }
    }

    drawPath(outerPath, glassLine, style = Stroke(width = 1.4.dp.toPx()))
    val upperCh = mid - top
    val lowerCh = bottom - mid
    val upperLight =
        Path().apply {
          moveTo(cx - outer * 0.62f, top + upperCh * 0.22f)
          cubicTo(
              cx - outer * 0.78f,
              top + upperCh * 0.32f,
              cx - outer * 0.58f,
              top + upperCh * 0.58f,
              cx - neck * 2.4f,
              mid - upperCh * 0.16f,
          )
        }
    drawPath(upperLight, highlight, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    val lowerLight =
        Path().apply {
          moveTo(cx - outer * 0.64f, bottom - lowerCh * 0.20f)
          cubicTo(
              cx - outer * 0.80f,
              bottom - lowerCh * 0.32f,
              cx - outer * 0.60f,
              bottom - lowerCh * 0.58f,
              cx - neck * 2.4f,
              mid + lowerCh * 0.16f,
          )
        }
    drawPath(
        lowerLight,
        highlight.copy(alpha = highlight.alpha * 0.75f),
        style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round),
    )

    val capW = outer * 2.04f
    val capR = CornerRadius(capH * 0.42f, capH * 0.42f)
    drawRoundRect(capColor, Offset(cx - capW / 2f, capH * 0.12f), Size(capW, capH * 0.96f), capR)
    drawRoundRect(
        capColor,
        Offset(cx - capW / 2f, h - capH * 1.08f),
        Size(capW, capH * 0.96f),
        capR,
    )
    drawRoundRect(
        highlight.copy(alpha = highlight.alpha * 0.5f),
        Offset(cx - outer * 0.72f, capH * 0.26f),
        Size(outer * 1.44f, capH * 0.16f),
        CornerRadius(capH * 0.08f, capH * 0.08f),
    )
  }
}
