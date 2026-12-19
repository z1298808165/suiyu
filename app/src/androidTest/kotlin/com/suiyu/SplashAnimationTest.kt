package com.suiyu

import android.graphics.drawable.AnimatedVectorDrawable
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 直接播放闪屏 AVD 并用系统截图采样（走真实硬件渲染路径），验证品牌标识的完整时间线： 日历与爱心逐笔描出 → 爱心只轻微放大一次 → 环绕曲线扫过 → 约 1 秒后静置、不循环。
 * 采样需要细粒度，测试期间会临时放大系统动画时长缩放（结束后恢复原值）。
 */
@RunWith(AndroidJUnit4::class)
class SplashAnimationTest {
  @get:Rule val rule = createAndroidComposeRule<MainActivity>()

  private val size = 480
  private val unit = size / 108f

  private inner class Shot(val px: IntArray) {
    fun cream(x: Int, y: Int): Boolean {
      val p = px[y * size + x]
      return ((p shr 16) and 0xFF) > 225 && ((p shr 8) and 0xFF) > 215 && (p and 0xFF) > 200
    }
  }

  private fun snap(): Shot {
    val bmp = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
    val out = IntArray(size * size)
    bmp.getPixels(out, 0, size, (bmp.width - size) / 2, (bmp.height - size) / 2, size, size)
    bmp.recycle()
    return Shot(out)
  }

  private fun count(s: Shot, x0: Float, y0: Float, x1: Float, y1: Float): Int {
    var n = 0
    for (y in (y0 * unit).toInt().coerceAtLeast(0) until (y1 * unit).toInt().coerceAtMost(size)) {
      for (x in (x0 * unit).toInt().coerceAtLeast(0) until (x1 * unit).toInt().coerceAtMost(size)) {
        if (s.cream(x, y)) n++
      }
    }
    return n
  }

  /** 爱心区域避开日历线条与环绕曲线，只统计爱心自身的包围盒。 */
  private fun box(s: Shot, x0: Float, y0: Float, x1: Float, y1: Float): IntArray {
    var left = Int.MAX_VALUE
    var top = Int.MAX_VALUE
    var right = -1
    var bottom = -1
    for (y in (y0 * unit).toInt().coerceAtLeast(0) until (y1 * unit).toInt().coerceAtMost(size)) {
      for (x in (x0 * unit).toInt().coerceAtLeast(0) until (x1 * unit).toInt().coerceAtMost(size)) {
        if (s.cream(x, y)) {
          if (x < left) left = x
          if (x > right) right = x
          if (y < top) top = y
          if (y > bottom) bottom = y
        }
      }
    }
    return intArrayOf(left, top, right, bottom)
  }

  private data class Sample(
      val t: Long,
      val total: Int,
      val heartW: Int,
      val heartH: Int,
      val orbit: Int,
      val sparkle: Int,
  ) {
    override fun toString() =
        "${t}ms:total=$total,heart=${heartW}x$heartH,orbit=$orbit,star=$sparkle"
  }

  private fun measure(s: Shot, t: Long): Sample {
    val heart = box(s, 42f, 45f, 65.5f, 63.6f)
    return Sample(
        t = t,
        total = count(s, 0f, 0f, 108f, 108f),
        heartW = (heart[2] - heart[0]).coerceAtLeast(0),
        heartH = (heart[3] - heart[1]).coerceAtLeast(0),
        orbit = count(s, 20f, 60f, 40f, 78f),
        sparkle = count(s, 73f, 29f, 86f, 43f),
    )
  }

  private fun shell(command: String) {
    InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).close()
  }

  @Test
  fun drawsCalmlyThenRests() {
    val resolver = rule.activity.contentResolver
    val key = android.provider.Settings.Global.ANIMATOR_DURATION_SCALE
    val originalScale = android.provider.Settings.Global.getFloat(resolver, key, 1f)
    // 采样需要细粒度：慢设备上以 8 倍速放慢一遍 1 秒动画，结束后恢复用户设置。
    val scale = if (originalScale < 6f) 8f else originalScale
    if (scale != originalScale) {
      shell("settings put global animator_duration_scale $scale")
      Thread.sleep(600)
    }
    try {
      runTimeline(scale)
    } finally {
      if (scale != originalScale)
          shell("settings put global animator_duration_scale $originalScale")
    }
  }

  private fun runTimeline(scale: Float) {
    val avd = rule.activity.getDrawable(R.drawable.ic_launcher_splash) as AnimatedVectorDrawable
    val view =
        ImageView(rule.activity).apply {
          scaleType = ImageView.ScaleType.FIT_CENTER
          setImageDrawable(avd)
        }
    val root =
        FrameLayout(rule.activity).apply {
          setBackgroundColor(0xFFF27F83.toInt())
          addView(view, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
        }
    rule.runOnUiThread {
      // 用独立 ImageView 替换 Compose 内容，避免首屏流彩动画抢帧影响采样。
      rule.activity.setContentView(root)
    }
    // 等 Activity 启动后的数据加载与首帧任务安静下来，再起播采样。
    repeat(25) { Thread.sleep(80) }
    val blank = snap()
    assertTrue("sample area must be clean brand coral", count(blank, 0f, 0f, 108f, 108f) == 0)

    fun at(ms: Long) = (ms * scale).toLong()
    val started = System.nanoTime()
    fun elapsed() = (System.nanoTime() - started) / 1_000_000L
    rule.runOnUiThread { avd.start() }

    // 慢速模拟器上首帧调度可能晚到；以第一次出现笔画的时刻作为动画起点。
    var origin = -1L
    while (elapsed() < at(4500)) {
      if (count(snap(), 0f, 0f, 108f, 108f) > 0) {
        origin = elapsed()
        break
      }
      Thread.sleep(10)
    }
    assertTrue("splash drawable never drew a stroke", origin >= 0)

    val samples = ArrayList<Sample>()
    samples += measure(snap(), 0L)
    var next = 100L
    while (true) {
      val wait = at(next) - (elapsed() - origin)
      if (wait > 0) Thread.sleep(wait)
      val t = ((elapsed() - origin) / scale).toLong()
      if (t > 1350L) break
      samples += measure(snap(), t)
      next = t + 50L
    }
    val final = samples.last()
    val partials = samples.filter { it.total in 1 until (final.total * 0.8).toInt() }
    val steadyStart = samples.indexOfLast { it.t < 950L } + 1
    val steady = samples.subList(steadyStart.coerceAtMost(samples.size - 1), samples.size)
    val steadyHeartW = steady.map { it.heartW }.average()
    val peak = samples.maxByOrNull { it.heartW }!!
    val heartDrawn = samples.any { it.heartW > 30 && it.heartH > 20 }
    val hasOrbit = samples.any { it.orbit > 0 } && final.orbit > 0
    val hasSparkle = final.sparkle > 0

    assertTrue(
        "must draw progressively instead of jumping to the end: $samples",
        partials.isNotEmpty(),
    )
    assertTrue("heart must be drawn: $samples", heartDrawn)
    assertTrue(
        "heart must breathe in once: peak=$peak steadyWidth=$steadyHeartW ${samples}",
        peak.heartW >= steadyHeartW + 1.5,
    )
    assertTrue("orbit must sweep through the left front: $samples", hasOrbit)
    assertTrue("sparkle must appear: $samples", hasSparkle)
    assertTrue(
        "final mark must settle by ~1s and stay still: ${samples.takeLast(5)}",
        steady.all {
          abs(it.total - final.total) <= final.total / 40 && abs(it.heartW - steadyHeartW) <= 2.0
        },
    )
  }
}
