package com.suiyu.domain

import java.time.*
import java.time.temporal.ChronoUnit.DAYS
import java.util.UUID
import kotlinx.serialization.Serializable

enum class Kind(val label: String) {
  ANNIVERSARY("纪念日"),
  BIRTHDAY("生日"),
  COUNTDOWN("倒计时"),
  PROGRESS("时间进度"),
}

enum class Cycle(val label: String) {
  ONCE("不重复"),
  DAY("每天"),
  WEEK("每周"),
  MONTH("公历月"),
  YEAR("每年"),
}

enum class ShortRule(val label: String) {
  LAST("取月末"),
  SKIP("跳过"),
  AFTER("次月初一"),
}

enum class State {
  ACTIVE,
  ARCHIVED,
  TRASH,
}

enum class CardLayout(val label: String) {
  SPLIT("左右分栏"),
  JOURNAL("左侧日记"),
  CENTER("居中大字"),
  CORNER("右下留白"),
  REVERSE("计数在左"),
  POSTER("数字海报");

  fun forWidth(width: Float) =
      if (width < 210f && (this == SPLIT || this == REVERSE)) CENTER else this
}

@Serializable
data class Event(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val date: String,
    val kind: Kind = Kind.ANNIVERSARY,
    val end: String? = null,
    val lunar: Boolean = false,
    val repeat: Cycle = Cycle.YEAR,
    val interval: Int = 1,
    val until: String? = null,
    val onlyLeap: Boolean = false,
    val shortRule: ShortRule = ShortRule.LAST,
    val skip: Set<String> = emptySet(),
    val inclusive: Boolean = false,
    val down: Boolean = false,
    val unknownYear: Boolean = false,
    val time: String? = null,
    val zone: String? = null,
    val milestone: Int? = null,
    val reminders: Set<Int> = emptySet(),
    val remindTime: String = "09:00",
    val exact: Boolean = false,
    val notes: String = "",
    val tags: List<String> = emptyList(),
    val art: Int = 0,
    val photo: String? = null,
    val pinned: Boolean = false,
    val rank: Long = System.currentTimeMillis(),
    val state: State = State.ACTIVE,
    val deletedAt: Long? = null,
    val revision: Long = 0,
    val weekdays: Set<Int> = emptySet(),
    val lunarYearEnd: Boolean = false,
    val remindMilestone: Boolean = false,
    val layout: CardLayout = CardLayout.SPLIT,
    val solidColor: Int? = null,
) {
  val start
    get() = LocalDate.parse(date)

  val zoneId
    get() = zone?.let(ZoneId::of) ?: ZoneId.systemDefault()

  fun today(instant: Instant = Instant.now()): LocalDate = instant.atZone(zoneId).toLocalDate()

  fun validate() {
    UUID.fromString(id)
    require(title.isNotBlank() && title.length <= 80 && notes.length <= 4000) {
      "请填写 1–80 字的标题，备注不超过 4000 字"
    }
    require(start.year in 1901..2100 && art in 0..20 && interval in 1..999) { "日期或间隔超出范围" }
    require(!unknownYear || (kind == Kind.BIRTHDAY && repeat == Cycle.YEAR))
    if (kind == Kind.PROGRESS)
        require(
            end != null &&
                LocalDate.parse(end) >= start &&
                LocalDate.parse(end).year <= 2100 &&
                repeat == Cycle.ONCE,
        ) {
          "结束日期不能早于开始日期"
        }
    if (until != null)
        require(LocalDate.parse(until) >= start && LocalDate.parse(until).year <= 2100) {
          "请检查重复截止日"
        }
    require(weekdays.all { it in 1..7 } && (weekdays.isEmpty() || repeat == Cycle.WEEK)) {
      "请检查重复星期"
    }
    require(!lunarYearEnd || (lunar && repeat == Cycle.YEAR)) { "除夕按农历年重复" }
    require(!remindMilestone || (milestone != null && !unknownYear && reminders.isNotEmpty())) {
      "里程碑提醒需要设置天数与提醒时间"
    }
    if (milestone != null) require(milestone in 1..99999) { "里程碑应在第 1 至 99999 天之间" }
    if (time != null) LocalTime.parse(time)
    if (zone != null) ZoneId.of(zone)
    LocalTime.parse(remindTime)
    require(reminders.all { it in 0..365 } && tags.size <= 20 && tags.all { it.length <= 32 }) {
      "请检查提前天数与标签长度"
    }
    require(photo == null || photo.matches(Regex("[a-f0-9]{64}")))
    skip.forEach { LocalDate.parse(it) }
  }
}

data class Summary(
    val main: String,
    val other: String,
    val next: LocalDate?,
    val progress: Int? = null,
)

fun Event.summary(today: LocalDate): Summary {
  val elapsed = DAYS.between(start, today)
  if (kind == Kind.PROGRESS) {
    val finish = LocalDate.parse(end)
    val span = DAYS.between(start, finish) + 1
    val percent = (elapsed.coerceIn(0, span) * 100 / span).toInt()
    val text =
        when {
          elapsed < 0 -> "还有 ${-elapsed} 天开始"
          elapsed >= span -> "已完成"
          else -> "第 ${elapsed + 1} 天 · 共 $span 天"
        }
    return Summary(
        "$percent%",
        text,
        if (elapsed < 0) start else finish.takeUnless { it < today },
        percent,
    )
  }
  val target = next(today)
  val up = if (inclusive) "第 ${elapsed + 1} 天" else "已过 $elapsed 天"
  val remain =
      when (target) {
        null -> "已结束"
        today -> "就是今天"
        else -> "还有 ${DAYS.between(today, target)} 天"
      }
  if (unknownYear) return Summary(remain, "生日", target)
  if (elapsed < 0) return Summary(remain, "尚未开始", target)
  if (target == null) return Summary(up, "已结束", null)
  return if (down) Summary(remain, up, target) else Summary(up, remain, target)
}

fun Event.reminderAfter(now: Instant, before: Int): Instant? {
  val timeOfDay = LocalTime.parse(remindTime)
  val search = today(now).plusDays(before.toLong())
  val dates = if (kind == Kind.PROGRESS) listOf(LocalDate.parse(end)) else upcoming(search, 2)
  return dates
      .map { it.minusDays(before.toLong()).atTime(timeOfDay).atZone(zoneId).toInstant() }
      .firstOrNull { it > now }
}

val Event.milestoneDate: LocalDate?
  get() = milestone?.takeUnless { unknownYear }?.let { start.plusDays(it - 1L) }

data class PlannedReminder(val key: String, val at: Instant, val milestone: Boolean)

fun Event.planReminders(now: Instant): List<PlannedReminder> {
  if (state != State.ACTIVE || reminders.isEmpty()) return emptyList()
  return buildList {
    for (before in reminders) {
      val regular = reminderAfter(now, before)
      val mark =
          if (remindMilestone)
              milestoneDate
                  ?.minusDays(before.toLong())
                  ?.atTime(LocalTime.parse(remindTime))
                  ?.atZone(zoneId)
                  ?.toInstant()
          else null
      if (regular != null) add(PlannedReminder(before.toString(), regular, false))
      if (mark != null && mark > now) add(PlannedReminder("mark.$before", mark, true))
    }
  }
      .sortedBy { it.at }
}

fun Event.matches(query: String, filters: List<String>, all: Boolean): Boolean {
  val text = query.trim()
  return (filters.isEmpty() ||
      if (all) tags.containsAll(filters) else filters.any { it in tags }) &&
      (text.isEmpty() ||
          title.contains(text, true) ||
          notes.contains(text, true) ||
          tags.any { it.contains(text, true) })
}

// The overview groups by the date selected in the local calendar. Counters use the event's zone.
fun Event.calendarOccurrence(day: LocalDate): LocalDate? =
    when {
      kind != Kind.PROGRESS -> next(day)
      day < start -> start
      day <= LocalDate.parse(end) -> day
      else -> null
    }

fun Event.section(calendarDate: LocalDate?, day: LocalDate): String =
    when {
      pinned -> "置顶"
      calendarDate == day -> "今天"
      calendarDate != null && calendarDate <= day.plusDays(30) -> "未来 30 天"
      else -> "长期记录"
    }

@Serializable
data class FocusLog(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val date: String,
    val seconds: Long,
)

@Serializable
data class Preferences(
    val appearance: String = "AUTO",
    val dynamic: Boolean = false,
    val glass: Boolean = true,
    val privateMode: Boolean = false,
    val compact: Boolean = false,
    val mono: Boolean = false,
    val manual: Boolean = false,
    val accent: Int = 0xFFF27F83.toInt(),
    val style: String = "TonalSpot",
    val spec2025: Boolean = false,
    val predictive: Boolean = true,
    val swipeBack: Boolean = true,
    val swipeTabs: Boolean = true,
    val scale: Int = 100,
    val progressive: Boolean = true,
    val dock: Dock = Dock.GLASS,
)

enum class Dock(val label: String) {
  CLASSIC("经典贴边"),
  ORIGINAL("Original 悬浮"),
  GLASS("Glass 悬浮"),
}

/** 随备份一起携带的备份配置：本地目录、WebDAV 地址/账号/应用密码、自动备份周期等。 存放于加密归档内部，恢复时可把备份页的设置一并还原。 */
@Serializable
data class BackupPreferences(
    val localEnabled: Boolean = false,
    val localFolder: String = "",
    val webdavEnabled: Boolean = false,
    val webdavServer: String = "",
    val webdavUser: String = "",
    val webdavCredential: String = "",
    val autoBackup: Boolean = false,
    val period: Int = 7,
    val keep: Int = 7,
    val unmetered: Boolean = true,
)

@Serializable
data class Snapshot(
    val format: Int = 1,
    val events: List<Event>,
    val sessions: List<FocusLog>,
    val prefs: Preferences,
    val backup: BackupPreferences,
)
