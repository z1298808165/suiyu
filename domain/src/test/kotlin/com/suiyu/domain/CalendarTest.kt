package com.suiyu.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CalendarTest {
  private val today = LocalDate.parse("2026-12-17")
  private val event = Event(title = "相识", date = "2021-03-01")

  @Test
  fun calendarSectionsUseTheSelectedDateAcrossZones() {
    val day = LocalDate.of(2026, 12, 18)
    val birthday =
        event.copy(
            kind = Kind.BIRTHDAY,
            date = day.toString(),
            zone = "Asia/Shanghai",
            lunar = true,
        )
    val now = java.time.Instant.parse("2026-12-18T16:30:00Z")
    assertEquals(day.plusDays(1), birthday.today(now))
    assertEquals("今天", birthday.section(birthday.calendarOccurrence(day), day))
    val progress = event.copy(kind = Kind.PROGRESS, repeat = Cycle.ONCE, end = "2027-01-01")
    assertEquals("今天", progress.section(progress.calendarOccurrence(day), day))
    assertEquals(2, weekOverview(day, listOf(birthday, progress)).counts.first())
  }

  @Test
  fun weekCoversEmptySingleAndRecurringDaysAcrossYear() {
    val first = LocalDate.of(2026, 12, 30)
    assertEquals(List(7) { 0 }, weekOverview(first, emptyList()).counts)
    val daily = event.copy(repeat = Cycle.DAY, skip = setOf("2027-01-01"))
    val trip =
        event.copy(
            kind = Kind.PROGRESS,
            date = "2026-12-29",
            end = "2026-12-31",
            repeat = Cycle.ONCE,
        )
    val newYear = event.copy(date = "2020-01-01")
    val items =
        listOf(
            daily,
            trip,
            newYear,
            newYear.copy(state = State.TRASH),
            daily.copy(state = State.ARCHIVED),
            newYear.copy(date = "2027-01-06", repeat = Cycle.ONCE),
        )
    assertEquals(1, weekOverview(first, listOf(daily)).distinctEvents)
    val week = weekOverview(first, items)
    assertEquals(3, week.distinctEvents)
    assertEquals(listOf(2, 2, 1, 1, 1, 1, 1), week.counts)
    week.counts.forEachIndexed { index, count ->
      assertEquals(
          items.count { it.state == State.ACTIVE && it.occursOn(first.plusDays(index.toLong())) },
          count,
      )
    }
  }

  @Test
  fun dateCalculatorIncludesStartInBothDirections() {
    val start = LocalDate.of(2024, 3, 1)
    assertEquals(start, start.shiftDays(0, true))
    assertEquals(start, start.shiftDays(-1, true))
    assertEquals(LocalDate.of(2024, 2, 29), start.shiftDays(-2, true))
    assertEquals(LocalDate.of(2024, 3, 2), start.shiftDays(2, true))
    assertEquals(1L, start.distanceTo(start, true))
    assertEquals(0L, start.distanceTo(start, false))
    for (n in listOf(-366L, -7L, 1L, 7L, 366L)) {
      for (inclusive in listOf(false, true)) {
        assertEquals(kotlin.math.abs(n), start.distanceTo(start.shiftDays(n, inclusive), inclusive))
      }
    }
  }

  @Test
  fun cardLayoutFallback() {
    for (style in CardLayout.entries) {
      val narrow =
          if (style == CardLayout.SPLIT || style == CardLayout.REVERSE) CardLayout.CENTER else style
      assertEquals(narrow, style.forWidth(209f))
      assertEquals(style, style.forWidth(210f))
      assertEquals(style, style.forWidth(360f))
    }
  }

  @Test
  fun cardLayoutPersistence() {
    val json = kotlinx.serialization.json.Json
    val base = Event(title = "相识", date = "2021-03-01")
    assertEquals(CardLayout.SPLIT, base.layout)
    assertNull(base.solidColor)
    for (style in CardLayout.entries) {
      val custom = base.copy(layout = style, solidColor = 0xff214452.toInt())
      assertEquals(custom, json.decodeFromString<Event>(json.encodeToString(custom)))
    }
  }

  @Test
  fun dualCounter() {
    val summary = event.summary(today)
    assertEquals("已过 2117 天", summary.main)
    assertEquals("2027-03-01", summary.next.toString())
    assertEquals("还有 74 天", summary.other)
    assertEquals("第 2118 天", event.copy(inclusive = true).summary(today).main)
  }

  @Test
  fun lunar() {
    assertEquals("2025-07-25", LunarDay(2025, -6, 1).solar().toString())
    assertEquals(LunarDay(2025, -6, 1), LocalDate.parse("2025-07-25").chinese())
    assertEquals("2027-01-15", event.copy(date = "2026-01-26", lunar = true).next(today).toString())
    assertEquals("2027-02-06", event.copy(date = "2026-02-17", lunar = true).next(today).toString())
  }

  @Test
  fun endOfMonthAndExceptions() {
    val monthly = event.copy(date = "2024-01-31", repeat = Cycle.MONTH)
    assertEquals("2024-02-29", monthly.next(LocalDate.parse("2024-02-01")).toString())
    assertEquals("2024-03-31", monthly.next(LocalDate.parse("2024-03-01")).toString())
    assertEquals("2028-03-01", event.copy(skip = setOf("2027-03-01")).next(today).toString())
  }

  @Test
  fun shortMonthAndLeapDay() {
    val monthly = event.copy(date = "2025-01-31", repeat = Cycle.MONTH, shortRule = ShortRule.AFTER)
    val march = LocalDate.parse("2025-03-01")
    assertEquals(march, monthly.next(march))
    assertEquals(march.plusDays(30), monthly.next(march.plusDays(1)))
    val leap = event.copy(date = "2024-02-29")
    val from = LocalDate.parse("2025-01-01")
    assertEquals("2025-02-28", leap.next(from).toString())
    assertEquals("2025-03-01", leap.copy(shortRule = ShortRule.AFTER).next(from).toString())
    assertEquals("2028-02-29", leap.copy(shortRule = ShortRule.SKIP).next(from).toString())
  }

  @Test
  fun lunarYearEndAndWeekly() {
    val eve = event.copy(date = "2024-02-09", lunar = true, lunarYearEnd = true)
    assertEquals(
        listOf("2024-02-09", "2025-01-28", "2026-02-16"),
        eve.upcoming(eve.start).map { it.toString() },
    )
    val weekly =
        event.copy(date = "2026-12-16", repeat = Cycle.WEEK, interval = 2, weekdays = setOf(1, 5))
    assertEquals(
        listOf("2026-12-18", "2026-12-28", "2027-01-01"),
        weekly.upcoming(today).map { it.toString() },
    )
  }

  @Test
  fun milestoneAndLocalTime() {
    val e =
        event.copy(
            zone = "Asia/Shanghai",
            milestone = 2200,
            remindMilestone = true,
            reminders = setOf(1, 0),
        )
    val now = java.time.Instant.parse("2026-12-17T06:54:00Z")
    assertEquals("2027-03-09", e.milestoneDate.toString())
    assertEquals(
        "2027-03-08T01:00:00Z",
        e.planReminders(now).first { it.key == "mark.1" }.at.toString(),
    )
    assertEquals(4, e.planReminders(now).size)
    assertTrue(e.copy(state = State.ARCHIVED).planReminders(now).isEmpty())
    val dst =
        event.copy(
            date = "2026-03-08",
            zone = "America/New_York",
            remindTime = "02:30",
            repeat = Cycle.ONCE,
        )
    assertEquals(
        "2026-03-08T07:30:00Z",
        dst.reminderAfter(java.time.Instant.parse("2026-03-08T00:00:00Z"), 0).toString(),
    )
  }

  @Test
  fun inclusivePeriod() {
    val period =
        event.copy(
            kind = Kind.PROGRESS,
            date = today.toString(),
            end = "2026-12-19",
            repeat = Cycle.ONCE,
        )
    assertEquals(33, period.summary(today.plusDays(1)).progress)
    assertEquals(100, period.summary(today.plusDays(3)).progress)
  }
}
