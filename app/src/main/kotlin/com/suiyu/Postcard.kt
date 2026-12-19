package com.suiyu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suiyu.design.*
import com.suiyu.domain.WeekOverview
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val Palette.dawn
  get() = lerp(tint, Color(0xFFF08E70), if (dark) .16f else .32f)

@Composable
internal fun OverviewHero(
    today: LocalDate,
    lunar: String,
    holiday: UpcomingHoliday?,
    festival: Pair<LocalDate, String>?,
    week: WeekOverview?,
    empty: Boolean,
    selectedDay: LocalDate?,
    onDayClick: (LocalDate) -> Unit,
) {
  val p = palette
  val date = remember(today) { today.format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)) }
  val weekday = "星期" + "一二三四五六日"[today.dayOfWeek.value - 1]
  val caption =
      when {
        holiday == null ->
            festival?.let { (day, name) ->
              val gap = java.time.temporal.ChronoUnit.DAYS.between(today, day)
              if (gap == 0L) "今天 · $name" else "距${name}还有 $gap 天"
            } ?: "${today.year} 年的第 ${today.dayOfYear} 天"
        holiday.ongoing -> "${Holidays.short(holiday.name)}假期中 · 好好休息"
        else -> "距${Holidays.short(holiday.name)}假期还有 ${holiday.days} 天"
      }
  Card(
      modifier = Modifier.fillMaxWidth().testTag(if (empty) "hero.empty" else "hero"),
      cornerRadius = PanelCorner() + 2.dp,
      insideMargin = PaddingValues(0.dp),
      colors = CardDefaults.defaultColors(color = p.card, contentColor = p.text),
  ) {
    Box(Modifier.fillMaxWidth()) {
      Lakeside(Modifier.matchParentSize(), p)
      Column(
          Modifier.fillMaxWidth(.73f).padding(start = 20.dp, top = 18.dp, bottom = 25.dp),
          verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Text(date, style = MiuixTheme.textStyles.title1.semi(), color = p.ink)
        Text(
            if (lunar.isBlank()) weekday else "$weekday  ·  农历$lunar",
            color = p.ink,
            style = bodyTextStyle(),
        )
        Caption(caption, color = p.ink.copy(alpha = .86f))
      }
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
          Modifier.fillMaxWidth().padding(horizontal = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("未来七天", style = bodyTextStyle().semi(), color = p.text, modifier = Modifier.weight(1f))
        val summary =
            when {
              week == null || empty -> "点日期查看日历"
              selectedDay != null ->
                  "已筛选 ${selectedDay.monthValue}月${selectedDay.dayOfMonth}日 · 再点取消"
              week.distinctEvents == 0 -> "暂无安排"
              week.counts.first() > 0 ->
                  "今天 ${week.counts.first()} 项  ·  七天共 ${week.distinctEvents} 项"
              else -> "共 ${week.distinctEvents} 项安排"
            }
        Caption(summary, color = p.hint)
      }
      Row(Modifier.fillMaxWidth()) {
        repeat(7) { index ->
          val day = today.plusDays(index.toLong())
          val count = week?.counts?.get(index) ?: 0
          val first = index == 0
          val filtered = selectedDay == day
          val fill =
              if (filtered) p.primary
              else if (first && selectedDay == null) p.tint else Color.Transparent
          val fg = if (filtered) MiuixTheme.colorScheme.onPrimary else p.text
          val sub = if (filtered) fg.copy(alpha = .86f) else p.hint
          val dotColor = if (filtered) MiuixTheme.colorScheme.onPrimary else p.primary
          val shape = RoundedCornerShape(16.dp)
          val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
          Column(
              Modifier.weight(1f)
                  .clip(shape)
                  .background(fill)
                  .testTag("week.$index")
                  .clickable(
                      role = Role.Button,
                      onClickLabel = if (filtered) "取消筛选" else "筛选当天事项",
                  ) {
                    onDayClick(day)
                  }
                  .semantics(mergeDescendants = true) {
                    selected = filtered
                    contentDescription =
                        "${day.monthValue}月${day.dayOfMonth}日，${if (first) "今天，" else ""}$count 项安排"
                  }
                  .padding(vertical = 7.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            val label = if (first) "今" else "一二三四五六日"[day.dayOfWeek.value - 1].toString()
            Text(label, color = sub, fontSize = 12.sp, maxLines = 1)
            Text(
                day.dayOfMonth.toString(),
                color = fg,
                style = cardTextStyle().semi(),
                fontSize = (17f / fontScale).sp,
                maxLines = 1,
            )
            Row(Modifier.height(5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
              repeat(count.coerceAtMost(3)) {
                Spacer(Modifier.size(4.dp).background(dotColor, CircleShape))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun Lakeside(modifier: Modifier, p: Palette) {
  Canvas(modifier) { drawLakeside(p) }
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLakeside(p: Palette) {
  val w = size.width
  val h = size.height
  val center = Offset(w * .805f, h * .43f)
  val r = minOf(w * .095f, h * .2f)
  val sun = if (p.dark) Color(0xffffdaaa) else Color(0xffff9950)
  val water = lerp(p.primary, p.ink, .3f)
  drawRect(Brush.horizontalGradient(listOf(p.tint, p.dawn, lerp(p.dawn, sun, .24f))))
  drawCircle(sun.copy(alpha = .14f), r * 1.63f, center)
  drawCircle(sun.copy(alpha = .20f), r * 1.29f, center)
  drawCircle(
      Brush.verticalGradient(listOf(Color(0xffffe8a2), sun), center.y - r, center.y + r),
      r,
      center,
  )
  fun ridge(start: Float, peak: Float, dip: Float, end: Float, color: Color) {
    val path =
        Path().apply {
          moveTo(0f, h * start)
          cubicTo(.46f * w, h * 1.05f, .55f * w, h * peak, .72f * w, h * dip)
          cubicTo(.85f * w, h * (dip + .10f), .93f * w, h * end, w, h * end)
          lineTo(w, h)
          lineTo(0f, h)
          close()
        }
    drawPath(path, color)
  }
  ridge(.99f, .25f, .64f, .34f, water.copy(alpha = .15f))
  ridge(.93f, .53f, .72f, .51f, water.copy(alpha = .22f))
  ridge(1f, .87f, .83f, .65f, water.copy(alpha = .29f))
  repeat(6) { i ->
    val y = h * (.747f + .04f * i)
    val x = center.x + (i % 3 - 1) * .18f * r
    val dx = r * (.84f - .1f * i)
    drawLine(
        sun.copy(alpha = .85f),
        Offset(x - dx, y),
        Offset(x + dx, y),
        w * .0038f,
        StrokeCap.Round,
    )
  }
  for ((x, y, scale) in
      listOf(Triple(.61f, .24f, .21f), Triple(.665f, .17f, .14f), Triple(.92f, .29f, .13f))) {
    val a = w * x
    val b = h * y
    val d = r * scale
    val wings =
        Path().apply {
          moveTo(a - d, b - d * .38f)
          quadraticTo(a - d * .25f, b - d * .35f, a, b + d * .24f)
          quadraticTo(a + d * .35f, b - d * .4f, a + d, b - d * .6f)
        }
    drawPath(
        wings,
        p.ink.copy(alpha = .56f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(w * .0034f, cap = StrokeCap.Round),
    )
  }
}
