package com.suiyu

import com.suiyu.domain.Event
import com.suiyu.domain.Kind
import com.suiyu.domain.summary
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class WidgetPolicyTest {
  @Test
  fun backupErrorsExplainActionableCauses() {
    assertEquals(
        true,
        describeBackupError(
                com.suiyu.storage.DavException(401, "PROPFIND", "https://dav.jianguoyun.com/dav/"),
            )
            .contains("应用密码"),
    )
    assertEquals(
        true,
        describeBackupError(com.suiyu.storage.DavException(404, "PROPFIND", "https://x/"))
            .contains("创建远程目录"),
    )
    assertEquals(
        true,
        describeBackupError(com.suiyu.storage.DavException(507, "PUT", "https://x/"))
            .contains("空间不足"),
    )
    assertEquals(true, describeBackupError(java.net.UnknownHostException("x")).contains("服务器"))
  }

  @Test
  fun blurStrengthIsGradualPercent() {
    assertEquals(0f, blurRadius(0), .001f)
    assertEquals(1f, blurRadius(25), .001f)
    assertEquals(4f, blurRadius(50), .001f)
    assertEquals(16f, blurRadius(100), .001f)
    assertEquals(0, WidgetSpec().strength)
    assertEquals(50, WidgetSpec(blurPercent = 50).strength)
    assertEquals(100, WidgetSpec(blurPercent = 150).strength)
    assertEquals(0, WidgetSpec(blurPercent = -10).strength)
    assertEquals(0, WidgetSpec(blurPercent = 0).strength)
    assertTrue((1..100).all { blurRadius(it) > blurRadius(it - 1) })
  }

  @Test
  fun missingCallbackIgnoresExistingAndConfiguredWidgets() {
    val candidates = pendingWidgets(intArrayOf(3, 4), intArrayOf(4, 5, 6, 7, 7, 0, -1)) { it == 6 }
    assertEquals(listOf(5, 7), candidates)
    assertTrue(pendingWidgets(intArrayOf(1), intArrayOf(1)) { false }.isEmpty())
  }

  @Test
  fun manualAdditionKeepsDraftOnlyForAnUnconfiguredTarget() {
    val draft = WidgetSpec(event = "first", title = true, opacity = 67, radius = 18)
    val saved = WidgetSpec(event = "second", title = false, reversed = true)
    assertEquals(draft, draft.forTarget(null))
    assertEquals(saved, draft.forTarget(saved))
  }

  @Test
  fun detailFallbackKeepsTheRequestedEventWithoutChangingSettingsDefaults() {
    assertEquals(WidgetSpec(), widgetDraft(null))
    assertEquals(
        WidgetSpec(event = "selected", title = true),
        widgetDraft("selected").forTarget(null),
    )
    val privateWidget = WidgetSpec(event = "existing", title = false)
    assertEquals(privateWidget, widgetDraft("selected").forTarget(privateWidget))
  }

  @Test
  fun sevenIndependentProvidersCoverAllSizes() {
    val sizes = WidgetSize.entries
    assertEquals(listOf("1×1", "1×2", "2×1", "2×2", "4×1", "4×2", "4×3"), sizes.map { it.label })
    assertEquals(sizes.size, sizes.map { it.provider }.distinct().size)
    assertEquals(DayWidget::class.java, WidgetSize.SQUARE.provider)
  }

  @Test
  fun onlyCountDigitsAreEmphasized() {
    val text = "2026 旅行  还有 100 天\n2 ·  已过 35 天\n进度  75%\n10 年  就是今天"
    val ranges = countRanges(text, listOf("还有 100 天", "已过 35 天", "75%", "就是今天"))
    assertEquals(listOf("100", "35", "75"), ranges.map { text.substring(it) })
    assertEquals(listOf(1..3), countRanges("余100天", listOf("余100天")))
  }

  @Test
  fun themesRoundTripAndNeverReuseAnotherBackground() {
    val event = Event(title = "生日", date = "2026-12-18")
    assertEquals(21, artNames.distinct().size)
    for (index in artNames.indices) {
      val item = event.copy(art = index)
      item.validate()
      val json = kotlinx.serialization.json.Json
      assertEquals(item, json.decodeFromString<Event>(json.encodeToString(item)))
      assertEquals("art:$index", item.backgroundKey())
    }
    assertTrue(runCatching { event.copy(art = artNames.size).validate() }.isFailure)
    assertNull(event.copy(solidColor = -1).backgroundKey())
    assertEquals("sunset", (null as Event?).backgroundKey())
    assertEquals("a".repeat(64), event.copy(photo = "a".repeat(64)).backgroundKey())
  }

  @Test
  fun appCountUsesTheSameEmphasisAsWidgets() {
    val value = emphasizedCount("还有 100 天", countScale(true), true)
    val span = value.spanStyles.single()
    assertEquals("100", value.text.substring(span.start, span.end))
    assertEquals(1.55f, span.item.fontSize.value, .001f)
    assertEquals(1.65f, countScale(false), .001f)
    assertEquals(1.36f, countScale(false, tiny = true), .001f)
    assertTrue(emphasizedCount("就是今天", countScale(false), false).spanStyles.isEmpty())
  }

  @Test
  fun onlyEventsWithTwoCountsCanFlip() {
    val today = LocalDate.of(2026, 12, 18)
    val event = Event(title = "相识", date = "2024-12-19")
    fun reversible(item: Event) = (item to item.summary(today)).canReverse()
    assertTrue(reversible(event))
    assertFalse(reversible(event.copy(date = "2027-01-02")))
    assertFalse(reversible(event.copy(kind = Kind.BIRTHDAY, unknownYear = true)))
    assertFalse(reversible(event.copy(kind = Kind.PROGRESS, end = "2027-12-18")))
  }
}
