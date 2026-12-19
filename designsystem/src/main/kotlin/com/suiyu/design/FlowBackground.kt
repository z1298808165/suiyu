package com.suiyu.design

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import top.yukonga.miuix.kmp.material.RuntimeShader
import top.yukonga.miuix.kmp.material.asBrush
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

/** 流彩背景：OS3 网格流场实现，浅色/深色各自使用独立色板， 着色器不可用时回退到同一色板意图的径向渐变，保证任何设备都有可读层次。 */
private object FlowConfig {
  class Preset(
      val points: FloatArray,
      val colors1: FloatArray,
      val colors2: FloatArray,
      val colors3: FloatArray,
      val colorInterpPeriod: Float,
      val lightOffset: Float,
      val saturateOffset: Float,
      val pointOffset: Float,
  )

  private val Light =
      Preset(
          points =
              floatArrayOf(0.8f, 0.2f, 1.0f, 0.8f, 0.9f, 1.0f, 0.2f, 0.9f, 1.0f, 0.2f, 0.2f, 1.0f),
          colors1 =
              floatArrayOf(
                  1.0f,
                  0.9f,
                  0.94f,
                  1.0f,
                  1.0f,
                  0.84f,
                  0.89f,
                  1.0f,
                  0.97f,
                  0.73f,
                  0.82f,
                  1.0f,
                  0.64f,
                  0.65f,
                  0.98f,
                  1.0f,
              ),
          colors2 =
              floatArrayOf(
                  0.58f,
                  0.74f,
                  1.0f,
                  1.0f,
                  1.0f,
                  0.9f,
                  0.93f,
                  1.0f,
                  0.74f,
                  0.76f,
                  1.0f,
                  1.0f,
                  0.97f,
                  0.77f,
                  0.84f,
                  1.0f,
              ),
          colors3 =
              floatArrayOf(
                  0.98f,
                  0.86f,
                  0.9f,
                  1.0f,
                  0.6f,
                  0.73f,
                  0.98f,
                  1.0f,
                  0.92f,
                  0.93f,
                  1.0f,
                  1.0f,
                  0.56f,
                  0.69f,
                  1.0f,
                  1.0f,
              ),
          colorInterpPeriod = 5.0f,
          lightOffset = 0.1f,
          saturateOffset = 0.2f,
          pointOffset = 0.2f,
      )

  private val Dark =
      Preset(
          points =
              floatArrayOf(0.8f, 0.2f, 1.0f, 0.8f, 0.9f, 1.0f, 0.2f, 0.9f, 1.0f, 0.2f, 0.2f, 1.0f),
          colors1 =
              floatArrayOf(
                  0.2f,
                  0.06f,
                  0.88f,
                  0.4f,
                  0.3f,
                  0.14f,
                  0.55f,
                  0.5f,
                  0.0f,
                  0.64f,
                  0.96f,
                  0.5f,
                  0.11f,
                  0.16f,
                  0.83f,
                  0.4f,
              ),
          colors2 =
              floatArrayOf(
                  0.07f,
                  0.15f,
                  0.79f,
                  0.5f,
                  0.62f,
                  0.21f,
                  0.67f,
                  0.5f,
                  0.06f,
                  0.25f,
                  0.84f,
                  0.5f,
                  0.0f,
                  0.2f,
                  0.78f,
                  0.5f,
              ),
          colors3 =
              floatArrayOf(
                  0.58f,
                  0.3f,
                  0.74f,
                  0.4f,
                  0.27f,
                  0.18f,
                  0.6f,
                  0.5f,
                  0.66f,
                  0.26f,
                  0.62f,
                  0.5f,
                  0.12f,
                  0.16f,
                  0.7f,
                  0.6f,
              ),
          colorInterpPeriod = 8.0f,
          lightOffset = 0.0f,
          saturateOffset = 0.17f,
          pointOffset = 0.4f,
      )

  /** 岁予默认主题：暖珊瑚粉、奶油白与杏桃色柔和流动，避免首屏出现品牌外的蓝紫色。 */
  private val BrandLight =
      Preset(
          points =
              floatArrayOf(0.8f, 0.2f, 1.0f, 0.8f, 0.9f, 1.0f, 0.2f, 0.9f, 1.0f, 0.2f, 0.2f, 1.0f),
          colors1 =
              floatArrayOf(
                  0.95f,
                  0.50f,
                  0.51f,
                  1.0f,
                  1.0f,
                  0.98f,
                  0.96f,
                  1.0f,
                  0.99f,
                  0.80f,
                  0.78f,
                  1.0f,
                  0.98f,
                  0.62f,
                  0.58f,
                  1.0f,
              ),
          colors2 =
              floatArrayOf(
                  1.0f,
                  0.78f,
                  0.66f,
                  1.0f,
                  1.0f,
                  0.94f,
                  0.88f,
                  1.0f,
                  0.97f,
                  0.67f,
                  0.70f,
                  1.0f,
                  0.99f,
                  0.86f,
                  0.80f,
                  1.0f,
              ),
          colors3 =
              floatArrayOf(
                  0.97f,
                  0.56f,
                  0.57f,
                  1.0f,
                  1.0f,
                  0.90f,
                  0.84f,
                  1.0f,
                  0.95f,
                  0.50f,
                  0.55f,
                  1.0f,
                  1.0f,
                  0.82f,
                  0.72f,
                  1.0f,
              ),
          colorInterpPeriod = 6.0f,
          lightOffset = 0.06f,
          saturateOffset = 0.14f,
          pointOffset = 0.18f,
      )

  /** 品牌深色：深暖梅子底色与珊瑚余晖。 */
  private val BrandDark =
      Preset(
          points =
              floatArrayOf(0.8f, 0.2f, 1.0f, 0.8f, 0.9f, 1.0f, 0.2f, 0.9f, 1.0f, 0.2f, 0.2f, 1.0f),
          colors1 =
              floatArrayOf(
                  0.42f,
                  0.16f,
                  0.19f,
                  0.5f,
                  0.24f,
                  0.10f,
                  0.12f,
                  0.45f,
                  0.46f,
                  0.20f,
                  0.20f,
                  0.45f,
                  0.20f,
                  0.10f,
                  0.13f,
                  0.4f,
              ),
          colors2 =
              floatArrayOf(
                  0.30f,
                  0.12f,
                  0.15f,
                  0.45f,
                  0.48f,
                  0.22f,
                  0.20f,
                  0.4f,
                  0.22f,
                  0.10f,
                  0.14f,
                  0.45f,
                  0.52f,
                  0.24f,
                  0.24f,
                  0.35f,
              ),
          colors3 =
              floatArrayOf(
                  0.45f,
                  0.18f,
                  0.21f,
                  0.45f,
                  0.20f,
                  0.10f,
                  0.13f,
                  0.4f,
                  0.36f,
                  0.14f,
                  0.17f,
                  0.5f,
                  0.40f,
                  0.18f,
                  0.16f,
                  0.4f,
              ),
          colorInterpPeriod = 8.0f,
          lightOffset = 0.0f,
          saturateOffset = 0.17f,
          pointOffset = 0.4f,
      )

  fun get(dark: Boolean, brand: Boolean = false): Preset =
      when {
        brand && dark -> BrandDark
        brand -> BrandLight
        dark -> Dark
        else -> Light
      }
}

private const val FLOW_FRAG =
    """
uniform vec2 uResolution;
uniform float uAnimTime;
uniform vec4 uBound;
uniform float uTranslateY;
uniform vec3 uPoints[4];
uniform vec2 uPointsAnim[4];
uniform vec4 uColors[4];
uniform float uAlphaMulti;
uniform float uNoiseScale;
uniform float uPointRadiusMulti;
uniform float uSaturateOffset;
uniform float uLightOffset;

vec3 rgb2hsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    float e = 1.0e-10;
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
}

vec3 hsv2rgb(vec3 c) {
    vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
    return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
}

float hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.13);
    p3 += dot(p3, p3.yzx + 3.333);
    return fract((p3.x + p3.y) * p3.z);
}

float perlin(vec2 x) {
    vec2 i = floor(x); vec2 f = fract(x);
    float a = hash(i); float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0)); float d = hash(i + vec2(1.0, 1.0));
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(a, b, u.x) + (c - a) * u.y * (1.0 - u.x) + (d - b) * u.x * u.y;
}

float gradientNoise(in vec2 uv) {
    return fract(52.9829189 * fract(dot(uv, vec2(0.06711056, 0.00583715))));
}

vec4 main(vec2 fragCoord){
    vec2 vUv = fragCoord/uResolution;
    vUv.y = 1.0-vUv.y;
    vec2 uv = vUv;
    uv -= vec2(0., uTranslateY);
    uv.xy -= uBound.xy;
    uv.xy /= uBound.zw;

    vec4 color = vec4(0.0);
    float noiseValue = perlin(vUv * uNoiseScale + vec2(-uAnimTime, -uAnimTime));

    for (int i = 0; i < 4; i++){
        vec4 pointColor = uColors[i];
        pointColor.rgb *= pointColor.a;
        vec2 point = uPointsAnim[i];
        float rad = uPoints[i].z * uPointRadiusMulti;
        float d = distance(uv, point);
        float pct = smoothstep(rad, 0., d);
        color.rgb = mix(color.rgb, pointColor.rgb, pct);
        color.a = mix(color.a, pointColor.a, pct);
    }

    float oppositeNoise = smoothstep(0., 1., noiseValue);
    color.rgb /= color.a;
    vec3 hsv = rgb2hsv(color.rgb);
    hsv.y = mix(hsv.y, 0.0, oppositeNoise * uSaturateOffset);
    color.rgb = hsv2rgb(hsv);
    color.rgb += oppositeNoise * uLightOffset;
    color.a = clamp(color.a, 0., 1.);
    color.a *= uAlphaMulti;
    color += (10.0 / 255.0) * gradientNoise(fragCoord.xy) - (5.0 / 255.0);
    return vec4(color.rgb * color.a, color.a);
}
"""

/** 只在 draw 阶段更新 uniform，不触发重组。 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class FlowPainter(private val dark: Boolean, brand: Boolean) {
  private val preset = FlowConfig.get(dark, brand)
  private val shader by lazy {
    RuntimeShader(FLOW_FRAG).apply {
      setFloatUniform("uTranslateY", 0f)
      setFloatUniform("uNoiseScale", 1.5f)
      setFloatUniform("uPointRadiusMulti", 1f)
      setFloatUniform("uAlphaMulti", 1f)
      setFloatUniform("uPoints", preset.points)
      setFloatUniform("uLightOffset", preset.lightOffset)
      setFloatUniform("uSaturateOffset", preset.saturateOffset)
      setFloatUniform("uBound", floatArrayOf(0f, 0f, 1f, 1f))
    }
  }
  private val brush
    get() = shader.asBrush()

  private val resolution = FloatArray(2)
  private val bound = FloatArray(4)
  private val colors = FloatArray(16)
  private val points = FloatArray(8)
  private var lastAnimTime = Float.NaN
  private var lastPointsTime = Float.NaN
  private var lastColorStage = Float.NaN
  private var lastBoundKey = Float.NaN

  fun draw(scope: DrawScope, time: Float, stage: Float, alpha: Float, fullSize: Boolean = true) {
    val w = scope.size.width
    val h = scope.size.height
    if (resolution[0] != w || resolution[1] != h) {
      resolution[0] = w
      resolution[1] = h
      shader.setFloatUniform("uResolution", resolution)
    }
    // 满屏时效果带占高度 80%，横屏按宽高比居中展开。
    val boundKey = w * 4099f + h * 31f + if (fullSize) 1f else 0f
    if (lastBoundKey != boundKey) {
      val ratio = if (fullSize) .8f else .5f
      if (w <= h) {
        bound[0] = 0f
        bound[1] = 1f - ratio
        bound[2] = 1f
        bound[3] = ratio
      } else {
        val aspect = w / h
        bound[0] = 0f
        bound[1] = 1f - ratio / 2f - aspect / 2f
        bound[2] = 1f
        bound[3] = aspect
      }
      shader.setFloatUniform("uBound", bound)
      lastBoundKey = boundKey
    }
    if (lastColorStage != stage) {
      val base = floor(stage)
      val fraction = stage - base
      val start = colorsForCycle(base.toInt())
      val end = colorsForCycle(base.toInt() + 1)
      for (i in 0 until 16) {
        colors[i] = start[i] + (end[i] - start[i]) * fraction
      }
      shader.setFloatUniform("uColors", colors)
      lastColorStage = stage
    }
    if (lastAnimTime != time) {
      shader.setFloatUniform("uAnimTime", time)
      lastAnimTime = time
    }
    if (lastPointsTime != time) {
      val offset = preset.pointOffset
      for (i in 0 until 4) {
        val x = preset.points[i * 3]
        val y = preset.points[i * 3 + 1]
        val animX = x + sin(time + y) * offset
        val animY = y + cos(time + animX) * offset
        points[i * 2] = animX
        points[i * 2 + 1] = animY
      }
      shader.setFloatUniform("uPointsAnim", points)
      lastPointsTime = time
    }
    scope.drawRect(brush = brush, alpha = alpha.coerceIn(0f, 1f))
  }

  private fun colorsForCycle(index: Int): FloatArray =
      when (index.mod(4)) {
        1 -> preset.colors1
        3 -> preset.colors3
        else -> preset.colors2
      }
}

/** 无着色器时的回退：与网格流场同色相的柔和径向色块。 */
private fun DrawScope.drawFlowFallback(
    page: Color,
    primary: Color,
    secondary: Color,
    dark: Boolean,
    phase: Float,
    intensity: Float,
) {
  drawRect(page)
  if (intensity <= 0f) return
  val w = size.width
  val h = size.height
  val span = maxOf(w, h)
  val strong = if (dark) 1.08f else 1f
  fun blob(center: Offset, radius: Float, color: Color, alpha: Float) {
    drawRect(
        Brush.radialGradient(
            0f to color.copy(alpha = (alpha * strong * intensity).coerceIn(0f, 0.60f)),
            0.55f to color.copy(alpha = (alpha * 0.55f * strong * intensity).coerceIn(0f, 0.34f)),
            1f to Color.Transparent,
            center = center,
            radius = radius,
        ),
    )
  }
  val base = if (dark) 0.48f else 0.42f
  blob(
      Offset(w * (-0.04f + phase * 0.22f), h * (0.04f + phase * 0.08f)),
      span * 0.82f,
      primary,
      base,
  )
  blob(
      Offset(w * (1.04f - phase * 0.22f), h * (0.22f + phase * 0.10f)),
      span * 0.76f,
      secondary,
      base * 0.95f,
  )
  blob(
      Offset(w * (0.16f + phase * 0.18f), h * (0.98f - phase * 0.08f)),
      span * 0.72f,
      secondary,
      base * 0.88f,
  )
  blob(
      Offset(w * (0.86f - phase * 0.15f), h * (0.84f + phase * 0.06f)),
      span * 0.60f,
      primary,
      base * 0.78f,
  )
}

@Composable
private fun rememberFlowState(
    dark: Boolean,
    animated: Boolean,
    brand: Boolean,
): Pair<FlowPainter?, Animatable<Float, AnimationVector1D>> {
  val supported =
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && isRuntimeShaderSupported()
  val painter =
      remember(dark, brand, supported) { if (supported) FlowPainter(dark, brand) else null }
  val stage = remember(dark) { Animatable(0f) }
  LaunchedEffect(animated, dark, brand, supported) {
    if (!animated || !supported) {
      stage.snapTo(0f)
      return@LaunchedEffect
    }
    stage.snapTo(0f)
    val periodMs = (FlowConfig.get(dark, brand).colorInterpPeriod * 500).toLong()
    var target = floor(stage.value) + 1f
    while (isActive) {
      delay(periodMs)
      stage.animateTo(target, spring(dampingRatio = 0.9f, stiffness = 35f))
      target += 1f
    }
  }
  return painter to stage
}

/** 引导页、关于页与页面背景共用的流彩背景；支持浅色/深色与动画。 */
@Composable
fun FlowBackground(
    page: Color,
    primary: Color,
    secondary: Color,
    dark: Boolean,
    modifier: Modifier = Modifier,
    animated: Boolean = false,
    intensity: Float = 1f,
    fullSize: Boolean = true,
    brand: Boolean = false,
) {
  val motion = animated && android.animation.ValueAnimator.areAnimatorsEnabled()
  val (painter, stage) = rememberFlowState(dark, motion, brand)
  val time =
      produceState(0f, motion, dark, brand) {
        if (!motion || painter == null) {
          value = 0f
          return@produceState
        }
        val origin = withInfiniteAnimationFrameNanos { it }
        while (isActive) {
          withInfiniteAnimationFrameNanos { now -> value = (now - origin) / 1_000_000_000f }
        }
      }
  if (painter == null) {
    Canvas(modifier) {
      drawFlowFallback(
          page,
          primary,
          secondary,
          dark,
          if (motion) time.value * 0.3f else 0.36f,
          intensity,
      )
    }
    return
  }
  Canvas(modifier) {
    drawRect(page)
    if (intensity > 0f) {
      painter.draw(
          this,
          if (motion) time.value else 0f,
          if (motion) stage.value else 0f,
          intensity,
          fullSize,
      )
    }
  }
}
