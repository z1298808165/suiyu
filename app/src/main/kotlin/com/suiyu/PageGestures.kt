package com.suiyu

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** 概览与日历之间的横滑切换；日历网格内的横滑由月份翻页优先消费。 */
@Composable
fun Modifier.tabGestures(tab: Int, enabled: Boolean, navigate: (Int) -> Unit): Modifier {
  val change = rememberUpdatedState(navigate)
  val current = rememberUpdatedState(tab)
  if (!enabled) return this
  return this.pointerInput(enabled) {
    var distance = 0f
    detectHorizontalDragGestures(
        onDragStart = { distance = 0f },
        onHorizontalDrag = { _, delta -> distance += delta },
        onDragCancel = { distance = 0f },
        onDragEnd = {
          val threshold = minOf(size.width * .24f, 96.dp.toPx())
          when {
            current.value == 0 && distance < -threshold -> change.value(1)
            current.value == 1 && distance > threshold -> change.value(0)
          }
        },
    )
  }
}
