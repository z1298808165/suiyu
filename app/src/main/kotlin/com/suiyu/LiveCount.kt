package com.suiyu

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.suiyu.domain.*
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import top.yukonga.miuix.kmp.basic.Text

private val LocalTick =
    staticCompositionLocalOf<androidx.compose.runtime.State<Instant>> { error("Missing clock") }

@Composable
internal fun ClockHost(content: @Composable () -> Unit) {
  val owner = LocalLifecycleOwner.current
  val tick =
      produceState(Instant.now(), owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
          while (isActive) {
            value = Instant.now()
            delay(1000L - value.toEpochMilli() % 1000L)
          }
        }
      }
  CompositionLocalProvider(LocalTick provides tick, content = content)
}

@Composable
internal fun LiveFace(
    event: Event,
    summary: Summary,
    mono: Boolean,
    compact: Boolean = false,
    large: Boolean = false,
    reversed: Boolean = false,
) {
  var visible by remember { mutableStateOf(true) }
  val now = if (visible) LocalTick.current.value else remember { Instant.now() }
  val day = event.today(now)
  val passed = remember(event, day) { event.atDate(day).toInstant() } <= now
  val clock =
      remember(event, summary, reversed, day, passed) {
        val current = if (summary.next?.isBefore(day) == true) event.summary(day) else summary
        event.clock(now, reversed, current)
      }
  Column(
      Modifier.fillMaxWidth().onGloballyPositioned { visible = !it.boundsInWindow().isEmpty },
      verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
  ) {
    EventFace(
        event,
        clock.label(now),
        mono,
        compact,
        large,
        rolling = true,
        descending = clock.countdown,
    )
    val ink = if (event.lightText()) Color.White else Color(0xff30252a)
    val localDay = now.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val goal = clock.goal
    if (day != localDay && goal != null && clock.countdown) {
      val zone = if (event.zone == "Asia/Shanghai") "北京时间" else goal.zone.id
      val date = goal.toLocalDate()
      Caption("按${zone}计时 · 目标 ${date.year}年${date.monthValue}月${date.dayOfMonth}日", color = ink)
    }
    clock.parts(now)?.let { ElapsedStrip(it, clock.countdown, ink, large) }
  }
}

@Composable
private fun ElapsedStrip(parts: ClockParts, descending: Boolean, ink: Color, large: Boolean) {
  val values =
      listOf(parts.years, parts.months, parts.days, parts.hours, parts.minutes, parts.seconds)
  val partsText = values.mapIndexed { i, number ->
    number.toString().padStart(if (i == 0) 1 else 2, '0')
  }
  val units = "年月日时分秒"
  val description =
      (if (descending) "剩余" else "已过") +
          partsText.mapIndexed { i, value -> value + units[i] }.joinToString("")
  val fill =
      if (ink == Color.White) Color.Black.copy(alpha = .28f) else Color.White.copy(alpha = .48f)
  BoxWithConstraints(
      Modifier.fillMaxWidth()
          .background(fill, RoundedCornerShape(12.dp))
          .padding(vertical = 6.dp, horizontal = 4.dp)
          .clearAndSetSemantics { contentDescription = description },
  ) {
    val width = maxWidth.value / LocalDensity.current.fontScale
    val columns = if (width < 225) 3 else 6
    val size = minOf(if (large) 19f else 16f, width / columns / 2.3f).coerceAtLeast(12f).sp
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      partsText.indices.chunked(columns).forEach { indices ->
        Row(Modifier.fillMaxWidth()) {
          indices.forEach { i ->
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
              Digits(partsText[i], size, ink, descending, true)
              Text(
                  units[i].toString(),
                  color = ink.copy(alpha = .82f),
                  fontSize = (size.value * .69f).coerceAtLeast(10f).sp,
              )
            }
          }
        }
      }
    }
  }
}

private val number = Regex("[0-9]+")

@Composable
internal fun RollingLabel(
    label: String,
    size: TextUnit,
    factor: Float,
    ink: Color,
    descending: Boolean,
    mono: Boolean,
) {
  val match = number.find(label)
  val style = TextStyle(fontSize = size / factor, fontWeight = FontWeight.Medium)
  if (match == null) {
    Text(label, style = style, color = ink)
    return
  }
  Row(
      Modifier.clearAndSetSemantics { contentDescription = label },
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label.substring(0, match.range.first), style = style, color = ink)
    Digits(match.value, size, ink, descending, mono)
    Text(label.substring(match.range.last + 1), style = style, color = ink)
  }
}

@Composable
private fun Digits(value: String, size: TextUnit, ink: Color, descending: Boolean, mono: Boolean) {
  val style =
      TextStyle(
          fontSize = size,
          lineHeight = size * 1.2f,
          fontWeight = FontWeight.Bold,
          fontFeatureSettings = "tnum",
          fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
      )
  Row {
    // Preserve the units column across carries such as 99 → 100.
    value.forEachIndexed { i, digit ->
      key(value.lastIndex - i) {
        AnimatedContent(
            digit,
            modifier = Modifier.clipToBounds(),
            label = "数位",
            transitionSpec = {
              val sign = if (descending) -1 else 1
              slideInVertically(tween(210)) { sign * it } togetherWith
                  slideOutVertically(tween(210)) { -sign * it }
            },
        ) { current ->
          Text(current.toString(), style = style, color = ink, maxLines = 1)
        }
      }
    }
  }
}
