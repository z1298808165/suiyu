package com.suiyu.domain

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class EventClockTest {
  private val goal = Instant.parse("2026-12-20T01:00:00Z")
  private val event =
      Event(
          title = "相聚",
          date = "2026-12-20",
          time = "09:00",
          zone = "Asia/Shanghai",
          down = true,
          repeat = Cycle.ONCE,
      )

  @Test
  fun exactThresholdsAndRounding() {
    for ((seconds, label) in
        listOf(
            86401L to "还有 1 天",
            86400L to "还有 24 小时",
            3601L to "还有 2 小时",
            3600L to "还有 60 分钟",
            61L to "还有 2 分钟",
            60L to "还有 60 秒",
            1L to "还有 1 秒",
        )) {
      val now = goal.minusSeconds(seconds)
      assertEquals(label, event.clock(now).label(now))
    }
    assertEquals("已过 0 天", event.clock(goal).label(goal))
    assertEquals(1, event.clock(goal).parts(goal.plusSeconds(1))!!.seconds)
  }

  @Test
  fun nextWakeupDoesNotPollEachSecond() {
    for ((seconds, boundary) in
        listOf(86401L to 86400L, 86400L to 3600L, 3600L to 60L, 60L to 0L)) {
      val now = goal.minusSeconds(seconds)
      assertEquals(goal.minusSeconds(boundary), event.clock(now).nextRefresh(now))
    }
    assertNull(event.clock(goal).nextRefresh(goal))
  }

  @Test
  fun annualDateAndTimedRecurrence() {
    val yearly = event.copy(repeat = Cycle.YEAR)
    assertEquals(LocalDate.of(2027, 12, 20), yearly.occurrence(goal))
    assertEquals("就是今天", yearly.copy(time = null).clock(goal).label(goal))
    val ongoing = yearly.copy(down = false)
    assertEquals("已过 1 天", ongoing.clock(goal.plusSeconds(86400)).label(goal.plusSeconds(86400)))
    assertTrue(ongoing.clock(goal.plusSeconds(86400), reversed = true).countdown)
    assertTrue(
        ongoing
            .copy(kind = Kind.BIRTHDAY, unknownYear = true)
            .clock(goal, reversed = true)
            .countdown,
    )
  }

  @Test
  fun calendarMonthAndLeapYear() {
    val start = ZonedDateTime.parse("2024-02-29T10:20:15+08:00[Asia/Shanghai]")
    assertEquals(ClockParts(1, 0, 0, 0, 0, 0), clockParts(start, start.plusYears(1)))
    assertEquals(
        ClockParts(1, 2, 3, 4, 5, 6),
        clockParts(
            start,
            start.plusMonths(14).plusDays(3).plusHours(4).plusMinutes(5).plusSeconds(6),
        ),
    )
    val endMonth = start.minusMonths(1).withDayOfMonth(31)
    assertEquals(1, clockParts(endMonth, start).months)
  }

  @Test
  fun daylightSavingDay() {
    val start = ZonedDateTime.parse("2026-03-08T00:00:00-05:00[America/New_York]")
    assertEquals(23L, Duration.between(start, start.plusDays(1)).toHours())
    assertEquals(ClockParts(0, 0, 1, 0, 0, 0), clockParts(start, start.plusDays(1)))
  }

  @Test
  fun reminderIsLocalAndRespectsSkippedDatesAndArchive() {
    val item = event.copy(repeat = Cycle.DAY, reminders = setOf(0, 1), skip = setOf("2026-12-21"))
    val plans = item.planReminders(goal)
    assertEquals(listOf(goal.plusSeconds(86400), goal.plusSeconds(172800)), plans.map { it.at })
    assertTrue(item.copy(state = State.ARCHIVED).planReminders(goal).isEmpty())
    assertTrue(item.copy(state = State.TRASH).planReminders(goal).isEmpty())
  }
}
