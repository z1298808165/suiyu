package com.suiyu.domain

import java.time.*
import java.time.temporal.ChronoUnit

/** A day-only event is reached at local midnight and remains today's event for the whole day. */
fun Event.atDate(day: LocalDate): ZonedDateTime =
    if (time == null) day.atStartOfDay(zoneId) else day.atTime(LocalTime.parse(time)).atZone(zoneId)

fun Event.occurrence(now: Instant, candidate: LocalDate? = next(today(now))): LocalDate? {
  if (candidate == null || time == null || now < atDate(candidate).toInstant()) return candidate
  return if (repeat == Cycle.ONCE) null else next(candidate.plusDays(1))
}

data class ClockParts(
    val years: Int,
    val months: Int,
    val days: Int,
    val hours: Int,
    val minutes: Int,
    val seconds: Int,
)

// Anchor months to the original day, including leap days and end-of-month clamping.
fun clockParts(from: ZonedDateTime, to: ZonedDateTime): ClockParts {
  require(!to.isBefore(from))
  var months = ChronoUnit.MONTHS.between(YearMonth.from(from), YearMonth.from(to))
  if (months > 0 && from.plusMonths(months).isAfter(to)) months--
  val anchor = from.plusMonths(months)
  var days = ChronoUnit.DAYS.between(anchor.toLocalDate(), to.toLocalDate())
  if (days > 0 && anchor.plusDays(days).isAfter(to)) days--
  val seconds = Duration.between(anchor.plusDays(days), to).seconds.toInt()
  return ClockParts(
      (months / 12).toInt(),
      (months % 12).toInt(),
      days.toInt(),
      seconds / 3600,
      seconds / 60 % 60,
      seconds % 60,
  )
}

fun countdownLabel(seconds: Long, calendarDays: Long): String =
    when {
      seconds <= 0 -> "已到达"
      seconds <= 60 -> "还有 $seconds 秒"
      seconds <= 3600 -> "还有 ${(seconds + 59) / 60} 分钟"
      seconds <= 86400 -> "还有 ${(seconds + 3599) / 3600} 小时"
      else -> "还有 $calendarDays 天"
    }

/** Resolve calendar recurrences once per date or target transition, never on each tick. */
data class EventClock(
    val event: Event,
    val summary: Summary,
    val origin: ZonedDateTime,
    val goal: ZonedDateTime?,
    val countdown: Boolean,
) {
  fun remaining(now: Instant): Long = (goal?.toEpochSecond() ?: now.epochSecond) - now.epochSecond

  fun label(now: Instant): String {
    val local = now.atZone(origin.zone)
    if (event.kind == Kind.PROGRESS) return summary.main
    if (!countdown) {
      val days = ChronoUnit.DAYS.between(origin.toLocalDate(), local.toLocalDate()).coerceAtLeast(0)
      return if (event.inclusive) "第 ${days + 1} 天" else "已过 $days 天"
    }
    val target = goal ?: return "已结束"
    if (remaining(now) <= 0 && event.time == null) return "就是今天"
    return countdownLabel(
        remaining(now),
        ChronoUnit.DAYS.between(local.toLocalDate(), target.toLocalDate()),
    )
  }

  fun parts(now: Instant): ClockParts? {
    val local = now.truncatedTo(ChronoUnit.SECONDS).atZone(origin.zone)
    if (countdown) return goal?.let { clockParts(minOf(local, it), it) }
    return clockParts(origin, maxOf(origin, local))
  }

  fun nextRefresh(now: Instant): Instant? {
    if (!countdown || goal == null) return null
    val seconds = remaining(now)
    if (seconds <= 0) return null
    val boundary =
        when {
          seconds > 86400 -> 86400L
          seconds > 3600 -> 3600L
          seconds > 60 -> 60L
          else -> 0L
        }
    return goal.toInstant().minusSeconds(boundary)
  }
}

fun Event.clock(
    now: Instant,
    reversed: Boolean = false,
    summary: Summary = summary(today(now)),
): EventClock {
  val origin = atDate(start)
  val future = now.isBefore(origin.toInstant())
  if (kind == Kind.PROGRESS) {
    val finish = LocalDate.parse(end).plusDays(1).atStartOfDay(origin.zone)
    val target = if (future) origin else finish
    return EventClock(this, summary, origin, target, true)
  }
  val target = occurrence(now, summary.next)?.let(::atDate)
  val downwards =
      when {
        unknownYear || future -> true
        target == null -> false
        else -> down xor reversed
      }
  return EventClock(this, summary, origin, target, downwards)
}
