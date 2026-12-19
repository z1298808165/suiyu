package com.suiyu.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
  @Test
  fun referencePairs() {
    assertEquals(21f, contrast(Color.Black, Color.White), 0.001f)
    assertEquals(1f, contrast(Color.Gray, Color.Gray), 0.001f)
    assertTrue(contrast(Color(0xFF777777), Color.White) < 4.5f)
  }

  @Test
  fun brandPaletteKeepsCoralCreamAndReadableInk() {
    assertEquals(0xFFF27F83.toInt(), BrandCoral.toArgb())
    assertEquals(0xFFFFF9F5.toInt(), BrandCream.toArgb())
    // 珊瑚粉上的主按钮/FAB 内容使用深暖墨色，避免白字对比不足。
    assertTrue(contrast(BrandInk, BrandCoral) >= 4.5f)
    // 浅色页面上的强调文字/图标与页面、卡片都保持可读。
    assertTrue(contrast(BrandAccentLight, BrandPageLight) >= 4.5f)
    assertTrue(contrast(BrandAccentLight, Color.White) >= 4.5f)
    assertTrue(contrast(BrandInk, BrandPageLight) >= 4.5f)
    // 奶油白页面与卡片之间至少保留一档可辨的明度差。
    val card = distinctCardColor(BrandPageLight, Color.White, false)
    assertTrue(card.luminance() - BrandPageLight.luminance() >= 0.074f)
    assertTrue(contrast(BrandAccentDark, Color(0xFF24181A)) >= 4.5f)
  }

  @Test
  fun dynamicCardsStayDistinctFromWarmPage() {
    for (dark in listOf(false, true)) {
      for (hue in 0 until 360 step 20) {
        val surface = Color.hsl(hue.toFloat(), .18f, if (dark) .09f else .97f)
        val container = Color.hsl(hue.toFloat(), .14f, if (dark) .12f else .95f)
        val page = lerp(surface, Color(0xFFF08E70), if (dark) .045f else .055f)
        val card = distinctCardColor(page, container, dark)
        val gap = card.luminance() - page.luminance()
        assertTrue("dark=$dark hue=$hue gap=$gap", gap >= if (dark) .044f else .074f)
        assertTrue(contrast(card, page) > contrast(container, page))
      }
    }
  }

  @Test
  fun foregroundSurvivesDynamicPalettes() {
    for (dark in listOf(false, true)) {
      for (hue in 0 until 360 step 15) {
        for (level in 0..10) {
          val seed = Color.hsl(hue.toFloat(), 0.8f, level / 10f)
          val pair = buttonColors(seed, dark)
          assertTrue(contrast(pair.ink, pair.fill) >= 4.5f)
          assertTrue(if (dark) pair.fill.red < pair.ink.red else pair.fill.red > pair.ink.red)
        }
      }
    }
  }
}
