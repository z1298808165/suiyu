package com.suiyu

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import com.suiyu.domain.*
import java.time.*

// Delegate to the user's calendar. They choose the account and confirm the insert.
internal fun calendarInsert(event: Event, now: Instant): Intent? {
  val progress = event.kind == Kind.PROGRESS
  val day = if (event.repeat == Cycle.ONCE) event.start else event.occurrence(now) ?: return null
  val allDay = event.time == null || progress
  val zone = if (allDay) ZoneOffset.UTC else event.zoneId
  val begin = if (allDay) day.atStartOfDay(zone) else event.atDate(day)
  val finish =
      when {
        progress -> LocalDate.parse(event.end).plusDays(1).atStartOfDay(zone)
        allDay -> begin.plusDays(1)
        else -> begin.plusHours(1)
      }
  return Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
    putExtra(CalendarContract.Events.TITLE, event.title)
    putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, allDay)
    putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin.toInstant().toEpochMilli())
    putExtra(CalendarContract.EXTRA_EVENT_END_TIME, finish.toInstant().toEpochMilli())
    putExtra(CalendarContract.Events.EVENT_TIMEZONE, if (allDay) "UTC" else zone.id)
  }
}

internal fun Context.addToCalendar(event: Event) {
  val intent = calendarInsert(event, Instant.now())
  val message =
      if (intent == null) "没有可添加的下一次日程"
      else
          try {
            startActivity(intent)
            return
          } catch (_: ActivityNotFoundException) {
            "未找到支持添加日程的日历应用，请安装或启用系统日历。"
          } catch (_: SecurityException) {
            "系统不允许打开日历，请在设置中检查日历应用。"
          }
  Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
