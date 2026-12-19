package com.suiyu.domain

import com.nlf.calendar.Lunar
import com.nlf.calendar.LunarMonth
import com.nlf.calendar.Solar
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit.DAYS
import java.time.temporal.ChronoUnit.MONTHS
import kotlin.math.abs

private val monthNames = listOf("正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊")
private const val DIGITS = "一二三四五六七八九十"

data class LunarDay(val year: Int, val month: Int, val day: Int) {
  val monthName
    get() = (if (month < 0) "闰" else "") + monthNames[abs(month) - 1] + "月"

  val dayName
    get() =
        when (day) {
          10 -> "初十"
          20 -> "二十"
          30 -> "三十"
          else -> listOf("初", "十", "廿")[day / 10] + DIGITS[day % 10 - 1]
        }

  val label
    get() = monthName + dayName

  fun solar(): LocalDate {
    val value = Lunar.fromYmd(year, month, day).solar
    return LocalDate.of(value.year, value.month, value.day)
  }

  fun inYear(target: Int, onlyLeap: Boolean, skipShort: Boolean): LocalDate? {
    val actual =
        LunarMonth.fromYm(target, month)
            ?: if (month < 0 && !onlyLeap) LunarMonth.fromYm(target, -month) else null
    if (actual == null || (skipShort && day > actual.dayCount)) return null
    return LunarDay(target, actual.month, minOf(day, actual.dayCount)).solar()
  }
}

fun LocalDate.chinese(): LunarDay =
    Solar.fromYmd(year, monthValue, dayOfMonth).lunar.let { LunarDay(it.year, it.month, it.day) }

fun lunarMonths(year: Int) =
    (1..12).flatMap { m -> if (LunarMonth.fromYm(year, -m) == null) listOf(m) else listOf(m, -m) }

fun lunarDays(year: Int, month: Int) = LunarMonth.fromYm(year, month).dayCount

// 每一轮从原始锚点推导，避免短月造成后续日期漂移。
fun Event.next(from: LocalDate): LocalDate? {
  val base = LocalDate.parse(date)
  val cutoff = until?.let(LocalDate::parse) ?: LocalDate.of(2100, 12, 31)
  val cursor = maxOf(from, base)
  if (cursor > cutoff) return null
  val stride = interval.toLong()
  require(stride in 1..999)
  val anchor = if (lunar && repeat == Cycle.YEAR) base.chinese() else null
  val offset =
      when (repeat) {
        Cycle.ONCE -> 0L
        Cycle.DAY -> DAYS.between(base, cursor)
        Cycle.WEEK -> DAYS.between(base, cursor) / 7
        Cycle.MONTH -> MONTHS.between(YearMonth.from(base), YearMonth.from(cursor))
        Cycle.YEAR ->
            (if (anchor == null) cursor.year - base.year else cursor.chinese().year - anchor.year)
                .toLong()
      }
  if (repeat == Cycle.WEEK && weekdays.isNotEmpty()) {
    val monday = base.minusDays(base.dayOfWeek.value - 1L)
    var week = monday.plusWeeks(DAYS.between(monday, cursor) / 7 / stride * stride)
    val ordered = weekdays.sorted()
    while (week <= cutoff) {
      for (weekday in ordered) {
        val day = week.plusDays(weekday - 1L)
        if (day in cursor..cutoff && day.toString() !in skip) return day
      }
      week = week.plusWeeks(stride)
    }
    return null
  }
  var step = offset / stride * stride
  // 月末顺延到下月一日时，该日仍属于上一个周期。
  if (repeat == Cycle.MONTH && shortRule == ShortRule.AFTER && step > 0 && cursor.dayOfMonth == 1)
      step -= stride
  while (step <= 74000) {
    val candidate =
        when (repeat) {
          Cycle.ONCE -> if (step == 0L) base else return null
          Cycle.DAY -> base.plusDays(step)
          Cycle.WEEK -> base.plusWeeks(step)
          Cycle.MONTH -> base.plusMonths(step)
          Cycle.YEAR ->
              if (anchor != null) {
                val year = anchor.year + step.toInt()
                if (year > 2100) return null
                if (lunarYearEnd) LunarDay(year + 1, 1, 1).solar().minusDays(1)
                else anchor.inYear(year, onlyLeap, shortRule == ShortRule.SKIP)
              } else base.plusYears(step)
        }
    step += stride
    if (candidate == null) continue
    if (candidate > cutoff) return null
    val adjusted =
        if (
            anchor == null &&
                repeat in listOf(Cycle.MONTH, Cycle.YEAR) &&
                candidate.dayOfMonth != base.dayOfMonth
        ) {
          when (shortRule) {
            ShortRule.SKIP -> continue
            ShortRule.AFTER -> candidate.plusDays(1)
            ShortRule.LAST -> candidate
          }
        } else candidate
    if (adjusted in cursor..cutoff && adjusted.toString() !in skip) return adjusted
  }
  return null
}

fun Event.occursOn(day: LocalDate): Boolean = calendarOccurrence(day) == day

data class WeekOverview(val start: LocalDate, val counts: List<Int>, val distinctEvents: Int)

// Calendar cells use local calendar dates. Count a repeating event only once in the weekly summary.
fun weekOverview(today: LocalDate, events: List<Event>): WeekOverview {
  val counts = IntArray(7)
  val last = today.plusDays(6)
  var total = 0
  for (event in events) {
    if (event.state != State.ACTIVE) continue
    if (event.kind == Kind.PROGRESS) {
      val first = maxOf(today, event.start)
      val end = minOf(last, LocalDate.parse(event.end))
      if (first > end) continue
      for (index in DAYS.between(today, first).toInt()..DAYS.between(today, end).toInt()) counts[
          index]++
    } else {
      var day = event.next(today) ?: continue
      if (day > last) continue
      while (day <= last) {
        counts[DAYS.between(today, day).toInt()]++
        if (
            day == last ||
                event.repeat == Cycle.ONCE ||
                event.repeat == Cycle.YEAR ||
                event.repeat == Cycle.MONTH
        )
            break
        day = event.next(day.plusDays(1)) ?: break
      }
    }
    total++
  }
  return WeekOverview(today, counts.toList(), total)
}

fun Event.upcoming(from: LocalDate, limit: Int = 3) =
    generateSequence(next(from)) { next(it.plusDays(1)) }.take(limit).toList()

fun LocalDate.shiftDays(days: Long, includeStart: Boolean): LocalDate =
    plusDays(if (includeStart) days - days.compareTo(0L) else days)

fun LocalDate.distanceTo(end: LocalDate, includeStart: Boolean): Long =
    abs(DAYS.between(this, end)) + if (includeStart) 1 else 0
