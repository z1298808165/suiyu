package com.suiyu.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class FestivalsTest {
  private fun mark(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).festivalMark()

  @Test
  fun solarTermsCoverTheWholeYear() {
    assertEquals("冬至", mark(2026, 12, 22))
    assertEquals("春分", mark(2026, 3, 20))
    assertEquals("清明", mark(2026, 4, 5))
    assertEquals("夏至", mark(2026, 6, 21))
    assertEquals("立秋", mark(2026, 8, 7))
    // 二十四节气每年日期会有一两天浮动，应使用农历库计算而非硬编码日期。
    assertNotNull(
        mark(2027, 3, 21)?.takeIf { it == "春分" } ?: mark(2027, 3, 20)?.takeIf { it == "春分" },
    )
  }

  @Test
  fun commonWesternAndLunarFestivals() {
    assertEquals("情人节", mark(2026, 2, 14))
    assertEquals("圣诞节", mark(2026, 12, 25))
    assertEquals("七夕", mark(2026, 8, 19))
    assertEquals("春节", mark(2026, 2, 17))
    assertEquals("除夕", mark(2026, 2, 16))
    assertEquals("端午", mark(2026, 6, 19))
    assertEquals("中秋", mark(2026, 9, 25))
    assertEquals("元宵", mark(2026, 3, 3))
    assertEquals("重阳", mark(2026, 10, 18))
    assertNull(mark(2026, 7, 15))
  }

  @Test
  fun nextFestivalFindsNearestCelebration() {
    assertEquals(LocalDate.of(2026, 12, 22) to "冬至", LocalDate.of(2026, 12, 18).nextFestival(20))
    assertNull(LocalDate.of(2026, 12, 18).nextFestival(2))
  }
}
