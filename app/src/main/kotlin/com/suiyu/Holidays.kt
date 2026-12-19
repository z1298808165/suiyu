package com.suiyu

import android.content.Context
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable data class HolidayEntry(val name: String, val date: String, val isOffDay: Boolean)

@Serializable private data class HolidayYear(val days: List<HolidayEntry> = emptyList())

data class UpcomingHoliday(
    val name: String,
    val start: LocalDate,
    val end: LocalDate,
    val days: Long,
    val ongoing: Boolean,
)

/** 离线内置的中国法定节假日与调休数据（NateScarlet/holiday-cn，MIT）。 */
object Holidays {
  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
  }
  @Volatile private var cache: Map<LocalDate, HolidayEntry>? = null
  private val lock = Any()

  fun all(context: Context): Map<LocalDate, HolidayEntry> {
    cache?.let {
      return it
    }
    synchronized(lock) {
      cache?.let {
        return it
      }
      val map = linkedMapOf<LocalDate, HolidayEntry>()
      val app = context.applicationContext
      try {
        app.assets
            .list("holidays")
            .orEmpty()
            .filter { it.endsWith(".json") }
            .sorted()
            .forEach { name ->
              val raw = app.assets.open("holidays/$name").bufferedReader().use { it.readText() }
              json.decodeFromString<HolidayYear>(raw).days.forEach { entry ->
                try {
                  map[LocalDate.parse(entry.date)] = entry
                } catch (_: Exception) {
                  // 忽略格式异常的单个日期。
                }
              }
            }
      } catch (_: Exception) {
        // 资源读取失败时保留已解析的条目。
      }
      cache = map
      return map
    }
  }

  fun entry(context: Context, date: LocalDate): HolidayEntry? = all(context)[date]

  /** 日历格子中的标注：节假日首日显示简称，假期内显示“休”，调休上班显示“班”。 */
  fun cellLabel(context: Context, date: LocalDate): String? {
    val e = entry(context, date) ?: return null
    if (!e.isOffDay) return "班"
    val previous = entry(context, date.minusDays(1))
    if (previous != null && previous.isOffDay && previous.name == e.name) return "休"
    return short(e.name)
  }

  fun short(name: String): String =
      when {
        name.contains("春节") -> "春节"
        name.contains("国庆") && name.contains("中秋") -> "国庆·中秋"
        name.contains("国庆") -> "国庆"
        name.contains("劳动") -> "劳动"
        name.contains("端午") -> "端午"
        name.contains("清明") -> "清明"
        name.contains("中秋") -> "中秋"
        name.contains("元旦") -> "元旦"
        name.contains("除夕") -> "除夕"
        else -> name.take(2)
      }

  /** 下一个假期（或正在进行的假期）及倒计时天数。 */
  fun upcoming(context: Context, today: LocalDate): UpcomingHoliday? {
    val map = all(context)
    if (map.isEmpty() || today.year > 2100) return null
    val candidate =
        map.values
            .filter { it.isOffDay && LocalDate.parse(it.date) >= today }
            .minByOrNull { LocalDate.parse(it.date) } ?: return null
    val first = LocalDate.parse(candidate.date)
    var start = first
    while (true) {
      val prev = map[start.minusDays(1)] ?: break
      if (!prev.isOffDay || prev.name != candidate.name) break
      start = start.minusDays(1)
    }
    var end = first
    while (true) {
      val next = map[end.plusDays(1)] ?: break
      if (!next.isOffDay || next.name != candidate.name) break
      end = end.plusDays(1)
    }
    val ongoing = today in start..end
    return UpcomingHoliday(
        candidate.name,
        start,
        end,
        if (ongoing) 0 else ChronoUnit.DAYS.between(today, start),
        ongoing,
    )
  }
}
