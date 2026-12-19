package com.suiyu.design

import android.view.SoundEffectConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.NumberPickerDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Miuix NumberPicker 的刻度反馈封装：官方组件负责磁吸停靠、惯性滑动与越过数字时的触感震动， 这里补上拨盘刻度声（拖动越界时逐格响，松手落位再响一次）。 */
@Composable
fun TickWheel(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    modifier: Modifier = Modifier,
    label: (Int) -> String = { it.toString() },
    visibleItemCount: Int = 5,
    wrapAround: Boolean = false,
    itemHeight: Dp = 42.dp,
    enabled: Boolean = true,
    tag: String? = null,
) {
  val view = LocalView.current
  val latest by rememberUpdatedState(onValueChange)
  val latestValue by rememberUpdatedState(value)
  val density = LocalDensity.current
  val step = with(density) { itemHeight.toPx() }.coerceAtLeast(1f)
  val tick =
      Modifier.pointerInput(enabled, step) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
          var lastY = down.position.y
          var acc = 0f
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            val dy = change.position.y - lastY
            lastY = change.position.y
            if (dy != 0f) {
              acc += dy
              while (abs(acc) >= step) {
                val dir = if (acc > 0f) 1 else -1
                acc -= dir * step
                view.playSoundEffect(SoundEffectConstants.CLICK)
              }
            }
            if (!change.pressed) break
          }
        }
      }
  NumberPicker(
      value = value,
      onValueChange = { next ->
        if (next != latestValue) {
          view.playSoundEffect(SoundEffectConstants.CLICK)
          latest(next)
        }
      },
      modifier =
          modifier
              .fillMaxWidth()
              .then(tick)
              .then(if (tag != null) Modifier.testTag(tag) else Modifier),
      enabled = enabled,
      range = range,
      label = label,
      visibleItemCount = visibleItemCount,
      wrapAround = wrapAround,
      colors = NumberPickerDefaults.colors(),
      textStyle = MiuixTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
      itemHeight = itemHeight,
  )
}
