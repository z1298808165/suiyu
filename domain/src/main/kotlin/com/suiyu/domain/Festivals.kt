package com.suiyu.domain

import com.nlf.calendar.Solar
import java.time.LocalDate

// 仅保留常见节日与全部二十四节气；农历库还包含大量纪念日，过滤掉以免日历格子被占满。
private val solarFestivals =
    mapOf(
        "元旦节" to "元旦",
        "情人节" to "情人节",
        "妇女节" to "妇女节",
        "植树节" to "植树节",
        "愚人节" to "愚人节",
        "劳动节" to "劳动节",
        "青年节" to "青年节",
        "母亲节" to "母亲节",
        "儿童节" to "儿童节",
        "父亲节" to "父亲节",
        "建党节" to "建党节",
        "建军节" to "建军节",
        "教师节" to "教师节",
        "国庆节" to "国庆",
        "万圣节" to "万圣节",
        "感恩节" to "感恩节",
        "平安夜" to "平安夜",
        "圣诞节" to "圣诞节",
    )

private val lunarFestivals =
    mapOf(
        "除夕" to "除夕",
        "春节" to "春节",
        "元宵节" to "元宵",
        "龙头节" to "龙抬头",
        "端午节" to "端午",
        "七夕节" to "七夕",
        "中秋节" to "中秋",
        "重阳节" to "重阳",
        "腊八节" to "腊八",
    )

/** 当天最值得显示的节气/节日简称：节气优先（如清明、冬至），其次农历节日，再次公历节日。 */
fun LocalDate.festivalMark(): String? {
  val solar = Solar.fromYmd(year, monthValue, dayOfMonth)
  solar.lunar.jieQi
      .takeIf { it.isNotBlank() }
      ?.let {
        return it
      }
  solar.lunar.festivals
      .firstNotNullOfOrNull { lunarFestivals[it] }
      ?.let {
        return it
      }
  solar.festivals
      .firstNotNullOfOrNull { solarFestivals[it] }
      ?.let {
        return it
      }
  return null
}

/** 从今天起（含今天）最近的一个节气或节日，最多向后查找 [maxDays] 天。 */
fun LocalDate.nextFestival(maxDays: Int = 90): Pair<LocalDate, String>? {
  for (offset in 0..maxDays) {
    val day = plusDays(offset.toLong())
    day.festivalMark()?.let {
      return day to it
    }
  }
  return null
}
