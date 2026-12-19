package com.suiyu

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

/** 深浅色切换过渡：切换前用 PixelCopy 抓取当前窗口画面，切换后用从右上角 不断扩大的透明圆抹去旧画面，圆内逐步露出新主题，边界外再叠几圈向外扩散并淡出的水波环。 */
class ThemeRevealState {
  private var frame: ImageBitmap? = null
  private var fallbackColor: Color = Color(0xFFFEF2EF)

  /** 每次需要播一次揭示动画时自增；[ThemeSwitchTransition] 以此为 key。 */
  var requestId by mutableStateOf(0)

  /** 异步抓取窗口画面，完成后在 [onReady] 里再改主题：否则抓到的可能已经是新主题画面。 [fallback] 仅在 PixelCopy 失败时作为旧画面的兜底底色。 */
  fun capture(window: Window, fallback: Color, onReady: () -> Unit) {
    fallbackColor = fallback
    captureCurrentFrame(window, onReady)
  }

  private fun captureCurrentFrame(window: Window, onReady: () -> Unit) {
    val root = window.decorView
    val width = root.width
    val height = root.height
    val bitmap =
        if (width > 0 && height > 0) {
          runCatching { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }.getOrNull()
        } else {
          null
        }
    if (bitmap == null) {
      frame = null
      onReady()
      return
    }
    val requested = runCatching {
      PixelCopy.request(
          window,
          bitmap,
          { result ->
            if (result == PixelCopy.SUCCESS) {
              frame = bitmap.asImageBitmap()
            } else {
              Log.w(TAG, "theme reveal: PixelCopy failed, result=$result")
              frame = null
            }
            onReady()
          },
          Handler(Looper.getMainLooper()),
      )
    }
    if (requested.isFailure) {
      Log.w(TAG, "theme reveal: PixelCopy request threw", requested.exceptionOrNull())
      frame = null
      onReady()
    }
  }

  /** 取走快照，避免同一帧被重复用于下一次切换。 */
  fun take(): ImageBitmap? = frame.also { frame = null }

  fun fallback(): Color = fallbackColor

  private companion object {
    const val TAG = "Suiyu"
  }
}

/** 供设置页触发揭示过渡；在主题层之外提供，避免切换主题时状态被重建。 */
val LocalThemeReveal = staticCompositionLocalOf<ThemeRevealState?> { null }

/** 慢起、匀速展开，让"从右上角一个小圆点扩到全屏"看得清。 */
private const val THEME_REVEAL_DURATION_MS = 760

@Composable
fun ThemeSwitchTransition(reveal: ThemeRevealState, content: @Composable () -> Unit) {
  // content 始终留在同一组合槽位，换主题只重组内容、不重建页面。
  content()
  val requestId = reveal.requestId
  if (requestId > 0) {
    key(requestId) {
      val frame = remember { reveal.take() }
      val fallback = remember { reveal.fallback() }
      val progress = remember { Animatable(0f) }
      var finished by remember { mutableStateOf(false) }
      LaunchedEffect(Unit) {
        progress.animateTo(
            1f,
            tween(THEME_REVEAL_DURATION_MS, easing = CubicBezierEasing(0.32f, 0f, 0.12f, 1f)),
        )
        finished = true
      }
      if (!finished) {
        Box(
            Modifier.fillMaxSize()
                .revealMask(progress = progress, frame = frame, fallback = fallback),
        )
      }
    }
  }
}

/** 旧画面 + 右上角扩大的透明圆 + 边界外的水波环：整个 Box 走离屏合成，BlendMode.Clear 只清掉本图层 里的旧画面，圆外仍是旧画面、圆内透出下方的新主题。 */
private fun Modifier.revealMask(
    progress: Animatable<Float, *>,
    frame: ImageBitmap?,
    fallback: Color,
): Modifier =
    this.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
          val fraction = progress.value.coerceIn(0f, 1f)
          if (frame != null) drawImage(frame) else drawRect(fallback)
          // 旧画面随揭示进度轻微压暗，让扫过的边界更清晰；从 0 渐入，起始帧无跳变。
          drawRect(Color.Black.copy(alpha = 0.18f * fraction))
          val maxRadius = hypot(size.width, size.height)
          val center = Offset(size.width, 0f)
          val radius = maxRadius * fraction
          drawCircle(
              color = Color.Black,
              radius = radius,
              center = center,
              blendMode = BlendMode.Clear,
          )
          val ringCount = 4
          val strokeBase = 2.dp.toPx()
          for (index in 1..ringCount) {
            val ringAlpha =
                (0.34f - 0.065f * (index - 1)) * (1f - fraction).coerceIn(0f, 1f) * 1.15f
            if (ringAlpha <= 0.004f) continue
            val spread = maxRadius * (0.012f * index) * (0.55f + fraction * 0.85f)
            drawCircle(
                color = Color.White.copy(alpha = ringAlpha.coerceIn(0f, 1f)),
                radius = radius + spread,
                center = center,
                style = Stroke(width = strokeBase * (1f - 0.12f * (index - 1)).coerceAtLeast(0.5f)),
            )
          }
        }
