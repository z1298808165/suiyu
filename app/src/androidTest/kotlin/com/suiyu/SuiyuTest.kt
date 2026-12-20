package com.suiyu

import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.suiyu.domain.*
import com.suiyu.storage.*
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SuiyuTest {
  @get:Rule val rule = createAndroidComposeRule<MainActivity>()
  private val store
    get() = rule.activity.store

  @Before
  fun enterApp() {
    rule.waitUntil(30000) {
      rule.onAllNodesWithTag("guide.skip").fetchSemanticsNodes().isNotEmpty() ||
          rule.onAllNodesWithTag("dock").fetchSemanticsNodes().isNotEmpty() ||
          rule.onAllNodesWithTag("back").fetchSemanticsNodes().isNotEmpty()
    }
    if (rule.onAllNodesWithTag("guide.skip").fetchSemanticsNodes().isNotEmpty())
        find("guide.skip").performClick()
    // 系统会恢复上一次的任务状态，测试可能从任意深页开始：逐级返回直到出现首页底栏。
    repeat(8) {
      if (rule.onAllNodesWithTag("dock").fetchSemanticsNodes().isNotEmpty()) return@repeat
      if (rule.onAllNodesWithTag("back").fetchSemanticsNodes().isEmpty()) return@repeat
      rule.onAllNodesWithTag("back")[0].performClick()
      rule.waitForIdle()
      // 编辑页返回会弹出「放弃未保存的更改？」，直接放弃回到上一级。
      if (rule.onAllNodesWithTag("discard").fetchSemanticsNodes().isNotEmpty()) {
        rule.onAllNodesWithTag("discard")[0].performClick()
        rule.waitForIdle()
      }
    }
    find("dock").assertExists()
    find("add").assertExists()
  }

  private fun find(tag: String): SemanticsNodeInteraction {
    // 页面切换后 NavDisplay 会把离场页停放在屏幕外仍保留组合；滚动区外的节点 bounds 为 0，
    // 因此保留“零尺寸或与根有交集”的节点，等离场页移出屏幕后只剩当前页一个候选。
    var index = -1
    try {
      rule.waitUntil(30000) {
        val nodes = rule.onAllNodesWithTag(tag).fetchSemanticsNodes()
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val hits =
            nodes.withIndex().filter { (_, n) ->
              val b = n.boundsInRoot
              (b.width <= 0f && b.height <= 0f) ||
                  (b.right > root.left &&
                      b.left < root.right &&
                      b.bottom > root.top &&
                      b.top < root.bottom)
            }
        if (hits.size == 1) {
          index = hits.single().index
        }
        hits.size == 1
      }
    } catch (t: Throwable) {
      val merged = rule.onAllNodesWithTag(tag).fetchSemanticsNodes()
      val raw = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
      println(
          "DEBUG tag=" +
              tag +
              " merged=" +
              merged.map { it.boundsInRoot } +
              " raw=" +
              raw.map { it.boundsInRoot },
      )
      val tags = ArrayList<String>()
      fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
        for (key in
            listOf(
                androidx.compose.ui.semantics.SemanticsProperties.TestTag,
                androidx.compose.ui.semantics.SemanticsProperties.ContentDescription,
            )) {
          val v = n.config.getOrNull(key)
          if (v != null) tags.add(v.toString())
        }
        n.children.forEach { walk(it) }
      }
      walk(rule.onRoot(useUnmergedTree = false).fetchSemanticsNode())
      println("DEBUG TREE=" + tags.joinToString(" | "))
      throw t
    }
    return rule.onAllNodesWithTag(tag)[index]
  }

  /** 节点可能在滚动容器内，也可能在顶栏/弹窗等非滚动父级里：能滚动就先滚到可见，否则直接点击。 */
  private fun tap(tag: String): SemanticsNodeInteraction {
    val node = find(tag)
    runCatching { node.performScrollTo() }
    return node.performClick()
  }

  /** 底栏 tab：官方 GlassNavigationBar 的条目只暴露无障碍描述，不接 testTag。 */
  private fun dockItem(label: String): SemanticsNodeInteraction {
    // 官方 GlassNavigationBar 的条目是合并语义节点：点击动作与标签文本在一起。
    val matcher = (hasText(label) or hasContentDescription(label)) and hasClickAction()
    rule.waitUntil(30000) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    return rule.onAllNodes(matcher).onFirst()
  }

  /** 日历弹窗内的公历/农历分段切换：官方 GlassSegmentedTabRow 暴露文本与点击动作。 */
  private fun calendarMode(label: String) {
    val matcher = hasText(label) and hasClickAction()
    rule.waitUntil(15000) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    rule.onAllNodes(matcher).onFirst().performClick()
    rule.waitForIdle()
  }

  private fun expectCalendarSummary(lunar: Boolean) {
    val text = if (lunar) "共用一套公历日历网格，数字下方为农历，按农历读取与保存" else "共用一套公历日历网格，数字下方为农历，按公历读取与保存"
    rule.waitUntil(15000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
  }

  /** 关闭可能存在的顶部提示或输入法遮挡，再等待底栏可见。 */
  private fun expectHome() {
    rule.waitUntil(30000) {
      rule.onAllNodesWithTag("add").fetchSemanticsNodes().isNotEmpty() &&
          rule.onAllNodesWithTag("dock").fetchSemanticsNodes().isNotEmpty()
    }
    rule.waitForIdle()
  }

  /** 等待某个标签至少存在一个节点（切换底栏样式时新旧实现会短暂共存，不能用单节点断言）。 */
  private fun present(tag: String) =
      rule.waitUntil(15000) { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

  /** 等待某个节点真正进入窗口可见区域（页面切换动画期间节点可能已存在但还在屏幕外）。 */
  private fun visible(tag: String): SemanticsNodeInteraction {
    rule.waitUntil(15000) {
      val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
      rule.onAllNodesWithTag(tag).fetchSemanticsNodes().any { n ->
        val b = n.boundsInRoot
        b.width > 0f &&
            b.height > 0f &&
            b.right > root.left &&
            b.left < root.right &&
            b.bottom > root.top &&
            b.top < root.bottom
      }
    }
    return find(tag)
  }

  /** 无论当前停在多深，先回到首页（首页才有底栏）。 */
  private fun ensureHome() {
    repeat(6) {
      if (rule.onAllNodesWithTag("dock").fetchSemanticsNodes().isNotEmpty()) return
      if (rule.onAllNodesWithTag("back").fetchSemanticsNodes().isEmpty()) return
      rule.onAllNodesWithTag("back")[0].performClick()
      rule.waitForIdle()
    }
  }

  private fun openSettings() {
    ensureHome()
    find("settings").performClick()
  }

  private fun systemBack() {
    androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
    rule.waitForIdle()
  }

  @Test
  fun editorTwoLevelReturn() {
    for (system in listOf(false, true)) {
      fun goBack() {
        if (system) systemBack() else find("back").performClick()
      }
      find("add").performClick()
      tap("template0")
      find("title").assertExists()
      goBack()
      visible("template0")
      rule.onNodeWithTag("discard").assertDoesNotExist()
      goBack()
      expectHome()
      find("add").performClick()
      tap("template1")
      tap("date.日期")
      calendarMode("农历")
      expectCalendarSummary(true)
      // 点年份只弹年份拨盘，点月份只弹月份拨盘，拨盘里不再有公历/农历切换。
      tap("pick.year")
      find("pick.yearWheel").assertExists()
      rule.onAllNodesWithTag("pick.monthWheel").assertCountEquals(0)
      rule.onAllNodesWithTag("calendarMode").assertCountEquals(0)
      tap("pick.wheelBack")
      find("pick.year").assertExists()
      tap("pick.month")
      find("pick.monthWheel").assertExists()
      rule.onAllNodesWithTag("pick.yearWheel").assertCountEquals(0)
      tap("pick.wheelBack")
      find("pick.month").assertExists()
      find("date.cancel").performClick()
      // 等日期弹窗彻底退场，否则紧接着的系统返回会被弹窗窗口先消费掉。
      rule.waitUntil(5000) { rule.onAllNodesWithTag("date.cancel").fetchSemanticsNodes().isEmpty() }
      goBack()
      rule.waitForIdle()
      visible("resume").performClick()
      tap("date.日期")
      calendarMode("公历")
      expectCalendarSummary(false)
      find("date.cancel").performClick()
      // 等日期弹窗彻底退场，否则紧接着的系统返回会被弹窗窗口先消费掉。
      rule.waitUntil(5000) { rule.onAllNodesWithTag("date.cancel").fetchSemanticsNodes().isEmpty() }
      goBack()
      visible("template1")
      tap("template1")
      tap("direction0").assertIsSelected()
      goBack()
      rule.waitForIdle()
      visible("discard").performClick()
      visible("template1")
      goBack()
      expectHome()
    }
  }

  private fun waitFor(predicate: (Snapshot) -> Boolean) {
    rule.waitUntil(30000) { predicate(runBlocking { store.snapshot() }) }
  }

  @Test
  fun birthdayLifecycle() {
    check(rule.activity.packageName == "com.suiyu.qa")
    val title = "农历生日" + UUID.randomUUID().toString().take(6)
    find("add").performClick()
    tap("template1")
    find("title").performTextReplacement(title)
    tap("date.日期")
    calendarMode("农历")
    expectCalendarSummary(true)
    find("date.confirm").performClick()
    find("save").assertIsDisplayed().performClick()
    waitFor { it.events.any { e -> e.title == title && e.lunar } }
    tap("edit")
    find("title").performTextReplacement(title + "改")
    find("title")
        .assert(
            SemanticsMatcher.expectValue(
                androidx.compose.ui.semantics.SemanticsProperties.EditableText,
                androidx.compose.ui.text.AnnotatedString(title + "改"),
            ),
        )
    find("save").assertIsDisplayed().performClick()
    waitFor { it.events.singleOrNull { e -> e.title == title + "改" }?.revision == 2L }
    rule.activityRule.scenario.recreate()
    find("edit").assertExists()
    tap("detail.more")
    tap("pinWidget")
    find("widget.editStyle").assertExists()
    tap("previewSize5").assertIsSelected()
    rule
        .onNode(hasTestTag("pinWidget") and hasText("添加 4×2 到桌面"))
        .performScrollTo()
        .assertIsDisplayed()
    find("back").performClick()
    tap("detail.more")
    tap("delete")
    find("deleteConfirm").performClick()
    waitFor { it.events.any { e -> e.title == title + "改" && e.state == State.TRASH } }
    val id = runBlocking { store.snapshot() }.events.single { it.title == title + "改" }.id
    openSettings()
    tap("trash")
    tap("record.$id")
    tap("recover")
    waitFor { it.events.any { e -> e.id == id && e.state == State.ACTIVE } }
  }

  @Test
  fun deleteOnlySelectedFocusRecord() {
    check(rule.activity.packageName == "com.suiyu.qa")
    val entry = FocusLog(title = "专注删除测试", date = "2100-01-01", seconds = 125)
    val other = entry.copy(id = UUID.randomUUID().toString())
    runBlocking {
      store.log(entry)
      store.log(other)
    }
    openSettings()
    tap("focus")
    tap("focus.delete.${entry.id}")
    find("focus.delete.cancel").performClick()
    Assert.assertTrue(runBlocking { store.snapshot() }.sessions.contains(entry))
    tap("focus.delete.${entry.id}")
    find("focus.delete.confirm").performClick()
    waitFor { entry !in it.sessions && other in it.sessions }
    runBlocking { store.deleteFocus(other) }
  }

  @Test
  fun archiveToTrash() {
    check(rule.activity.packageName == "com.suiyu.qa")
    val item =
        Event(title = "归档测试", date = java.time.LocalDate.now().toString(), state = State.ARCHIVED)
    runBlocking { store.save(item) }
    openSettings()
    tap("archive")
    tap("record.${item.id}")
    tap("delete")
    find("cancelDelete").performClick()
    tap("delete")
    find("deleteConfirm").performClick()
    waitFor { snapshot ->
      snapshot.events.any { it.id == item.id && it.state == State.TRASH && it.deletedAt != null }
    }
  }

  @Test
  fun overviewSwipeDeleteProgressOpensConfirm() {
    check(rule.activity.packageName == "com.suiyu.qa")
    val item = Event(title = "左滑删除测试" + UUID.randomUUID().toString().take(4), date = "2026-12-20")
    runBlocking { store.save(item) }
    waitFor { snapshot -> snapshot.events.any { it.id == item.id } }
    val card = find("event.${item.id}")
    try {
      card.performScrollTo()
    } catch (_: Throwable) {
      // 目标事项若已在可视区域内，滚动节点不存在时会抛异常，忽略即可。
    }
    card.performTouchInput { swipeLeft() }
    rule.waitUntil(10000) {
      rule.onAllNodesWithTag("deleteConfirm").fetchSemanticsNodes().isNotEmpty()
    }
    find("cancelDelete").performClick()
    rule.waitForIdle()
    Assert.assertTrue(
        runBlocking { store.snapshot() }
            .events
            .any { it.id == item.id && it.state == State.ACTIVE },
    )
    val again = find("event.${item.id}")
    try {
      again.performScrollTo()
    } catch (_: Throwable) {
      // 同上：卡片已在屏幕内时无需滚动。
    }
    again.performTouchInput { swipeLeft() }
    rule.waitUntil(10000) {
      rule.onAllNodesWithTag("deleteConfirm").fetchSemanticsNodes().isNotEmpty()
    }
    find("deleteConfirm").performClick()
    waitFor { snapshot ->
      snapshot.events.any { it.id == item.id && it.state == State.TRASH && it.deletedAt != null }
    }
  }

  @Test
  fun illustratedCardAndWidgetPicker() {
    val name = "生日派对" + UUID.randomUUID().toString().take(4)
    find("add").performClick()
    tap("template1")
    find("title").performTextReplacement(name)
    tap("background")
    tap("illustrations")
    find("art18").performClick()
    find("save").assertIsDisplayed().performClick()
    waitFor { snapshot -> snapshot.events.any { it.title == name && it.art == 18 } }
    val id = runBlocking { store.snapshot() }.events.single { it.title == name }.id
    tap("detail.more")
    tap("share")
    find("share.preview").assertIsDisplayed()
    find("share.image").assertIsEnabled()
    systemBack()
    tap("detail.more")
    tap("pinWidget")
    tap("single")
    find("size0").performClick()
    tap("single")
    if (rule.onAllNodesWithTag("widget.search").fetchSemanticsNodes().isNotEmpty()) {
      find("widget.search").performTextReplacement(name)
    }
    find("pick.$id").performClick()
    find("widget.editStyle").assertExists()
    rule.onNodeWithText("背景图模糊").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun shareIllustrationWithThreeDigitCountdown() {
    val context = rule.activity
    val upcoming = java.time.LocalDate.now().plusDays(100)
    val event =
        Event(
            title = "小满的生日派对",
            date = upcoming.toString(),
            art = 18,
            down = true,
            layout = CardLayout.SPLIT,
            notes = "此段文字不应出现在图片中",
        )
    runBlocking { store.save(event) }
    waitFor { state -> state.events.any { it.id == event.id } }
    rule.runOnUiThread {
      context.startActivity(
          android.content.Intent(context, MainActivity::class.java).putExtra("event", event.id),
      )
    }
    rule.waitUntil(15000) {
      rule.onAllNodesWithTag("detail.more").fetchSemanticsNodes().isNotEmpty()
    }
    rule.onNodeWithTag("detail.more").performClick()
    rule.waitUntil(15000) { rule.onAllNodesWithTag("share").fetchSemanticsNodes().isNotEmpty() }
    rule.onNodeWithTag("share").performClick()
    find("share.preview").assertIsDisplayed()
    val folder = java.io.File(context.cacheDir, "shared-cards")
    val previous = folder.listFiles().orEmpty().toSet()
    find("share.image").performClick()
    rule.waitUntil(12000) {
      folder.listFiles().orEmpty().any { it !in previous && it.length() > 0 }
    }
    val file = folder.listFiles().orEmpty().single { it !in previous }
    rule.waitUntil(12000) {
      android.graphics.BitmapFactory.decodeFile(file.path)?.width?.let { it > 0 } == true
    }
  }

  @Test
  fun shareProvidesOnlyTheRenderedPng() {
    val context = rule.activity
    val bitmap =
        android.graphics.Bitmap.createBitmap(120, 64, android.graphics.Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(android.graphics.Color.MAGENTA)
    val intent = shareImageIntent(context, bitmap)
    val uri = requireNotNull(intent.clipData).getItemAt(0).uri!!
    Assert.assertEquals("${context.packageName}.cards", uri.authority)
    Assert.assertEquals("image/png", intent.type)
    Assert.assertEquals(0, intent.flags and android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    Assert.assertTrue(intent.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    Assert.assertFalse(intent.hasExtra(android.content.Intent.EXTRA_TEXT))
    val decoded =
        context.contentResolver.openInputStream(uri)!!.use {
          android.graphics.BitmapFactory.decodeStream(it)
        }!!
    Assert.assertEquals(120, decoded.width)
    Assert.assertEquals(android.graphics.Color.MAGENTA, decoded.getPixel(2, 2))
    context.contentResolver.delete(uri, null, null)
  }

  @Test
  fun builtInArtworkBlurSurvivesWidgetRendering() {
    val context = rule.activity
    val event = Event(title = "生日", date = "2026-12-18", art = 18)
    val source = requireNotNull(event.backgroundKey())
    val result = java.util.concurrent.atomic.AtomicReference<String?>()
    rule.runOnUiThread {
      context.setContent { BlurPhoto(source, 50, event, 288, 144) { result.set(it.orEmpty()) } }
    }
    rule.waitUntil(15000) { result.get() != null }
    val spec = WidgetSpec(event.id, photo = source, blurPercent = 50, rendered = result.get())
    Assert.assertNotNull(widgetPhoto(context, spec.rendered))
    val blurred = panel(context, spec, 288, 144, event)
    val original = panel(context, spec.copy(blurPercent = 0), 288, 144, event)
    Assert.assertFalse(blurred.sameAs(original))
    val changed = event.copy(art = 20)
    Assert.assertTrue(
        panel(context, spec, 288, 144, changed)
            .sameAs(panel(context, spec.copy(blurPercent = 0), 288, 144, changed)),
    )
  }

  @Test
  fun widgetBlurSnapshot() {
    val context = rule.activity
    val image =
        android.graphics.Bitmap.createBitmap(320, 160, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(image)
    canvas.drawColor(android.graphics.Color.WHITE)
    canvas.drawRect(
        0f,
        0f,
        160f,
        160f,
        android.graphics.Paint().apply { color = android.graphics.Color.BLACK },
    )
    val original = storeImage(context, image)
    val result = java.util.concurrent.atomic.AtomicReference<String?>()
    rule.runOnUiThread {
      context.setContent { BlurPhoto(original, 20) { result.set(it.orEmpty()) } }
    }
    rule.waitUntil(15000) { result.get() != null }
    val output = requireNotNull(widgetPhoto(context, result.get()))
    fun red(f: Float) =
        android.graphics.Color.red(output.getPixel((output.width * f).toInt(), output.height / 2))
    Assert.assertTrue(
        "${red(.1f)} / ${red(.5f)} / ${red(.9f)}",
        red(.1f) < 50 && red(.5f) in 50..205 && red(.9f) > 205,
    )
  }

  @Test
  fun widgetProviderMetadata() {
    val context = rule.activity
    val manager = android.appwidget.AppWidgetManager.getInstance(context)
    val providers =
        manager.installedProviders.filter { it.provider.packageName == context.packageName }
    val editor = android.content.ComponentName(context, WidgetConfigureActivity::class.java)
    for (size in WidgetSize.entries) {
      val provider = providers.single { it.provider == size.component(context) }
      Assert.assertEquals(editor, provider.configure)
      Assert.assertEquals(size.columns, provider.targetCellWidth)
      Assert.assertEquals(size.rows, provider.targetCellHeight)
      Assert.assertTrue(
          provider.widgetFeatures and
              android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0,
      )
    }
  }

  @Test
  fun overviewWeekFiltersListBySelectedDate() {
    val day = java.time.LocalDate.now().plusDays(6)
    val event =
        Event(title = "周末花市", date = day.toString(), repeat = Cycle.ONCE, down = true, art = 19)
    runBlocking { store.save(event) }
    waitFor { snap -> snap.events.any { it.id == event.id } }
    find("week.6").assertIsDisplayed().performClick()
    find("week.clear").assertIsDisplayed()
    find("event.${event.id}").performScrollTo().assertIsDisplayed()
    find("week.clear").performClick()
    rule.waitUntil(8000) { rule.onAllNodesWithTag("week.clear").fetchSemanticsNodes().isEmpty() }
    find("week.0").assertIsDisplayed()
    find("event.${event.id}").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun calendarUsesUtcForAllDayAndLocalTimeForTimedEvents() {
    val now = java.time.Instant.parse("2026-12-15T09:00:00Z")
    val event = Event(title = "聚会", date = "2020-12-20", zone = "Asia/Shanghai", notes = "私人备注")
    val full = requireNotNull(calendarInsert(event, now))
    Assert.assertEquals(android.content.Intent.ACTION_INSERT, full.action)
    Assert.assertEquals(android.provider.CalendarContract.Events.CONTENT_URI, full.data)
    Assert.assertTrue(
        full.getBooleanExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, false),
    )
    Assert.assertFalse(full.hasExtra(android.provider.CalendarContract.Events.DESCRIPTION))
    fun start(i: android.content.Intent) =
        java.time.Instant.ofEpochMilli(
            i.getLongExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0),
        )
    Assert.assertEquals("2026-12-20T00:00:00Z", start(full).toString())
    val timed = requireNotNull(calendarInsert(event.copy(time = "09:00"), now))
    Assert.assertEquals("2026-12-20T01:00:00Z", start(timed).toString())
    Assert.assertNull(calendarInsert(event.copy(until = "2021-12-20"), now))
  }

  @Test
  fun resizedWidgetUsesHostOutlineAndLiveTimer() {
    val context = rule.activity
    val target = java.time.ZonedDateTime.now().plusSeconds(48).withNano(0)
    val event =
        Event(
            title = "出发",
            date = target.toLocalDate().toString(),
            time = target.toLocalTime().toString(),
            down = true,
        )
    val options =
        android.os.Bundle().apply {
          putParcelableArrayList(
              android.appwidget.AppWidgetManager.OPTION_APPWIDGET_SIZES,
              arrayListOf(android.util.SizeF(315f, 133f), android.util.SizeF(385f, 118f)),
          )
        }
    Assert.assertEquals(315 to 133, widgetDimensions(options, WidgetSize.SQUARE))
    val items = widgetItems(listOf(event), java.time.Instant.now())
    rule.runOnIdle {
      val host = android.widget.FrameLayout(context)
      val spec = WidgetSpec(event.id, title = true, radius = 18)
      val view = widgetViews(context, items, 315, 133, spec).apply(context, host)
      val paper = view.findViewById<android.widget.ImageView>(R.id.widgetPaper)
      Assert.assertTrue(paper.clipToOutline)
      for ((w, h) in listOf(850 to 280, 320 to 700, 490 to 490)) {
        paper.layout(0, 0, w, h)
        val outline = android.graphics.Outline()
        paper.outlineProvider.getOutline(paper, outline)
        val bounds = android.graphics.Rect()
        Assert.assertTrue(outline.getRect(bounds))
        Assert.assertEquals(android.graphics.Rect(0, 0, w, h), bounds)
        Assert.assertEquals(18f * context.resources.displayMetrics.density, outline.radius, 1f)
      }
      val timer = view.findViewById<android.widget.Chronometer>(R.id.widgetTimer)
      Assert.assertTrue(timer.isCountDown)
      Assert.assertEquals(android.view.View.VISIBLE, timer.visibility)
      Assert.assertTrue(timer.base - android.os.SystemClock.elapsedRealtime() in 1000..50000)
      val group =
          widgetItems(
              listOf(event, event.copy(id = UUID.randomUUID().toString())),
              java.time.Instant.now(),
          )
      widgetViews(context, group, 315, 144, WidgetSpec()).reapply(context, view)
      Assert.assertEquals(
          2,
          view.findViewById<android.widget.LinearLayout>(R.id.widgetRows).childCount,
      )
      Assert.assertEquals(android.view.View.GONE, timer.visibility)
    }
  }

  @Test
  fun reminderDialogAndHeaderSave() {
    val title = "提醒验证" + UUID.randomUUID().toString().take(6)
    find("add").performClick()
    tap("template1")
    find("title").performTextReplacement(title)
    tap("reminders")
    tap("notify")
    if (
        rule.activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
    ) {
      androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
          .uiAutomation
          .performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
    }
    tap("reminderDays")
    find("before3").performClick()
    find("reminder.customToggle").performClick()
    find("reminder.custom").assertExists()
    find("reminder.confirm").performClick()
    find("save").assertIsDisplayed().performClick()
    waitFor { s -> s.events.any { it.title == title && it.reminders == setOf(0, 3, 12) } }
    tap("detail.more")
    find("calendar.insert").assertExists()
  }

  @Test
  fun scheduledNotificationReachesSystem() {
    val context = rule.activity
    check(context.packageName == "com.suiyu.qa")
    val manager = context.getSystemService(android.app.NotificationManager::class.java)
    Assume.assumeTrue(manager.areNotificationsEnabled())
    val target = java.time.ZonedDateTime.now().plusSeconds(12).withNano(0)
    val item =
        Event(
            title = "提醒送达验证",
            date = target.toLocalDate().toString(),
            repeat = Cycle.ONCE,
            reminders = setOf(0),
            remindTime = target.toLocalTime().toString(),
            exact = true,
        )
    runBlocking {
      store.save(item)
      synchronize(context)
    }
    val expected = "${item.id}.${target.toLocalDate()}"
    try {
      rule.waitUntil(90000) { manager.activeNotifications.any { it.tag == expected } }
      val sent = manager.activeNotifications.single { it.tag == expected }
      val exactAllowed =
          context.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()
      val delayMs = sent.postTime - target.toInstant().toEpochMilli()
      android.util.Log.i("ReminderDelivery", "exactAllowed=$exactAllowed delayMs=$delayMs")
      Assert.assertTrue(delayMs >= 0)
      Assert.assertEquals(CHANNEL, sent.notification.channelId)
      Assert.assertNotNull(sent.notification.contentIntent)
    } finally {
      manager.cancel(expected, item.id.hashCode())
    }
  }

  @Test
  fun widgetNumberSurvivesParcel() {
    val context = rule.activity
    val item = Event(title = "2026 旅行", date = "2026-05-01")
    val content = listOf(item to Summary("还有 100 天", "尚未开始", item.start))
    rule.runOnIdle {
      for (preset in WidgetSize.entries) {
        val views =
            widgetViews(
                context,
                content,
                preset.columns * 72,
                preset.rows * 72,
                WidgetSpec(item.id, title = true),
            )
        val parcel = android.os.Parcel.obtain()
        try {
          views.writeToParcel(parcel, 0)
          parcel.setDataPosition(0)
          val restored = android.widget.RemoteViews.CREATOR.createFromParcel(parcel)
          val view = restored.apply(context, android.widget.FrameLayout(context))
          val counter =
              listOf(R.id.widgetCount, R.id.widgetRight, R.id.widgetLeft, R.id.widgetPoster)
                  .map { view.findViewById<android.widget.TextView>(it) }
                  .single { it.visibility == android.view.View.VISIBLE }
          val text = counter.text as android.text.Spanned
          val span =
              text
                  .getSpans(0, text.length, android.text.style.RelativeSizeSpan::class.java)
                  .single()
          Assert.assertTrue(span.sizeChange > 1f)
          Assert.assertEquals(
              "100",
              text.subSequence(text.getSpanStart(span), text.getSpanEnd(span)).toString(),
          )
        } finally {
          parcel.recycle()
        }
      }
    }
  }

  @Test
  fun widgetRendering() {
    val today = java.time.LocalDate.now()
    val e = Event(title = "测试纪念日", date = today.minusDays(10).toString())
    val items = listOf(e to e.summary(today))
    val context = rule.activity
    val parent = android.widget.FrameLayout(context)
    rule.runOnIdle {
      val spec = WidgetSpec(e.id, title = true)
      val view = widgetViews(context, items, 144, 144, spec).apply(context, parent)
      for (layout in CardLayout.entries) {
        val styled = e.copy(layout = layout, solidColor = 0xff214452.toInt())
        val content = listOf(styled to items.single().second)
        widgetViews(context, content, 320, 144, spec).reapply(context, view)
        val countId =
            when (layout) {
              CardLayout.SPLIT -> R.id.widgetRight
              CardLayout.REVERSE -> R.id.widgetLeft
              CardLayout.POSTER -> R.id.widgetPoster
              else -> R.id.widgetCount
            }
        val background =
            view.findViewById<android.widget.ImageView>(R.id.widgetPaper).drawable
                as android.graphics.drawable.BitmapDrawable
        val bitmap = background.bitmap
        Assert.assertEquals(styled.solidColor, bitmap.getPixel(bitmap.width / 2, bitmap.height / 2))
        Assert.assertEquals(
            e.title,
            view.findViewById<android.widget.TextView>(R.id.widgetTitle).text,
        )
        Assert.assertEquals(
            e.date,
            view.findViewById<android.widget.TextView>(R.id.widgetInfo).text,
        )
        Assert.assertEquals(
            android.view.View.VISIBLE,
            view.findViewById<android.view.View>(countId).visibility,
        )
        Assert.assertEquals(
            content.single().second.main,
            view.findViewById<android.widget.TextView>(countId).text.toString(),
        )
        widgetViews(context, content, 144, 144, spec.copy(reversed = true, title = false))
            .reapply(context, view)
        val narrowId = if (layout == CardLayout.POSTER) R.id.widgetPoster else R.id.widgetCount
        Assert.assertEquals(
            content.single().second.other,
            view.findViewById<android.widget.TextView>(narrowId).text.toString(),
        )
        for (hidden in listOf(R.id.widgetLeft, R.id.widgetRight, R.id.widgetTitle)) {
          Assert.assertEquals(
              android.view.View.GONE,
              view.findViewById<android.view.View>(hidden).visibility,
          )
        }
      }
    }
  }

  @Test
  fun calculatorRequiresVisibleDate() {
    openSettings()
    tap("calculator")
    tap("date.起点")
    find("pick.nextMonth").performClick()
    rule.waitForIdle()
    find("date.confirm").assertIsNotEnabled()
    val dates = rule.onAllNodesWithTag("pick.day.10")
    val visibleDate = dates.fetchSemanticsNodes().indices.single { dates[it].isDisplayed() }
    dates[visibleDate].performClick()
    find("date.confirm").assertIsEnabled().performClick()
    tap("calc.mode1")
    find("offset").performTextReplacement("-7")
    rule.waitForIdle()
    val base = java.time.YearMonth.now().plusMonths(1).atDay(10)
    find("calc.result").assertTextEquals(base.minusDays(7).toString())
    tap("include")
    find("calc.result").assertTextEquals(base.minusDays(6).toString())
    rule.onNodeWithTag("date.终点").assertDoesNotExist()
    tap("calc.mode0")
    find("date.终点").assertExists()
    tap("calc.mode1")
    find("offset").assertTextContains("-7")
  }

  @Test
  fun manualWidgetBindingKeepsCurrentDraft() {
    val context = rule.activity.applicationContext
    check(context.packageName == "com.suiyu.qa")
    val id = -9001 // 测试专用，不会匹配桌面的有效实例。
    val draft = WidgetSpec(event = UUID.randomUUID().toString(), radius = 19, opacity = 75)
    val saved = WidgetSpec(event = UUID.randomUUID().toString(), radius = 8)
    try {
      Assert.assertNull(context.configuredWidget(id))
      Assert.assertEquals(draft, draft.forTarget(context.configuredWidget(id)))
      context.saveWidget(id, saved)
      Assert.assertEquals(saved, draft.forTarget(context.configuredWidget(id)))
    } finally {
      context.widgets.edit().remove("spec.$id").apply()
    }
  }

  @Test
  fun settingsPaths() {
    openSettings()
    tap("widgets")
    for (index in 0..6) tap("previewSize$index").assertIsSelected()
    find("back").performClick()
    tap("backup")
    visible("automatic")
    rule.onNodeWithTag("period").assertDoesNotExist()
    rule.onNodeWithTag("charging").assertDoesNotExist()
    tap("automatic")
    rule.onAllNodesWithText("开启").onLast().performClick()
    tap("period")
    rule.onAllNodesWithText("3 天").onLast().performClick()
    tap("keep")
    rule.onAllNodesWithText("10 份").onLast().performClick()
    find("schedule").assertIsNotEnabled()
    tap("automatic")
    rule.onAllNodesWithText("关闭").onLast().performClick()
    rule.waitForIdle()
    rule.onNodeWithTag("period").assertDoesNotExist()
  }

  @Test
  fun barsAndSwipe() {
    val original = runBlocking { store.snapshot().prefs }
    try {
      for (style in listOf(Dock.CLASSIC, Dock.ORIGINAL, Dock.GLASS)) {
        openSettings()
        tap("appearance")
        tap("dockStyle")
        rule.onAllNodesWithText(style.label).onLast().performClick()
        waitFor { it.prefs.dock == style }
        find("back").performClick()
        find("back").performClick()
        expectHome()
        find("dock").assertIsDisplayed()
        // 首页回到概览：主卡与右下角新建按钮都在组合里。
        rule.onNode(hasTestTag("hero") or hasTestTag("hero.empty")).assertIsDisplayed()
        find("add").assertExists()
        val search =
            rule
                .onNodeWithTag("search", useUnmergedTree = true)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot
        Assert.assertEquals("$style 搜索按钮应为圆形", search.width, search.height, 1f)
        val middle = rule.onRoot().fetchSemanticsNode().boundsInRoot.center.y
        Assert.assertEquals(style == Dock.CLASSIC, search.center.y < middle)
        rule.onNodeWithTag("search", useUnmergedTree = true).performTouchInput { click() }
        find("query").performTextInput("无匹配内容")
        visible("query.clear").performClick()
        find("back").performClick()
        expectHome()
      }
      // 在顶栏横滑切换 tab（避开可能被事项卡片消费的列表区）；网格内部的横滑由月份分页器消费。
      rule.onRoot().performTouchInput {
        swipe(
            androidx.compose.ui.geometry.Offset(centerX + width * .30f, height * .07f),
            androidx.compose.ui.geometry.Offset(centerX - width * .30f, height * .07f),
            300,
        )
      }
      find("previous").assertIsDisplayed()
      // 新建入口只在概览页显示：日历页应没有 add，也没有搜索按钮。
      rule.onAllNodesWithTag("add").assertCountEquals(0)
      rule.onAllNodesWithTag("search").assertCountEquals(0)
      // 日历网格左滑切换到下一个月。
      val nextMonth = java.time.YearMonth.now().plusMonths(1)
      rule.onNodeWithTag("calendar.pager").performTouchInput {
        swipe(
            androidx.compose.ui.geometry.Offset(centerX + width * .4f, centerY),
            androidx.compose.ui.geometry.Offset(centerX - width * .4f, centerY),
            300,
        )
      }
      rule.waitUntil(10000) {
        rule.onAllNodesWithText("${nextMonth.year} 年").fetchSemanticsNodes().isNotEmpty() &&
            rule.onAllNodesWithText("${nextMonth.monthValue} 月").fetchSemanticsNodes().isNotEmpty()
      }
      rule.onRoot().performTouchInput {
        swipe(
            androidx.compose.ui.geometry.Offset(centerX - width * .30f, height * .07f),
            androidx.compose.ui.geometry.Offset(centerX + width * .30f, height * .07f),
            300,
        )
      }
      openSettings()
      find("appearance").assertIsDisplayed()
      rule.onRoot().performTouchInput { swipeRight() }
      find("add").assertIsDisplayed()
      find("search").assertIsDisplayed()
    } finally {
      runBlocking { store.settings(original) }
    }
  }

  @Test
  fun themeKeepsScroll() {
    openSettings()
    tap("appearance")
    val original = runBlocking { store.snapshot().prefs }
    try {
      val slider = find("scale.value").performScrollTo()
      val before = slider.fetchSemanticsNode().boundsInRoot.center.y
      val next = if (original.appearance == "DARK") "LIGHT" else "DARK"
      runBlocking { store.settings(original.copy(appearance = next)) }
      rule.waitUntil(10000) {
        find("theme.mode")
            .fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.StateDescription] ==
            if (next == "DARK") "深色" else "浅色"
      }
      rule.waitForIdle()
      Assert.assertEquals(before, slider.fetchSemanticsNode().boundsInRoot.center.y, 2f)
    } finally {
      runBlocking { store.settings(original) }
    }
  }

  @Test
  fun themeModeSegments() {
    openSettings()
    tap("appearance")
    val original = runBlocking { store.snapshot().prefs }
    try {
      for ((label, mode) in listOf("深色" to "DARK", "浅色" to "LIGHT", "跟随系统" to "AUTO")) {
        rule.onNode(hasText(label) and hasAnyAncestor(hasTestTag("theme.mode"))).performClick()
        waitFor { it.prefs.appearance == mode }
        find("theme.mode").assert(hasStateDescription(label))
        find("theme.preview").assertIsDisplayed()
      }
    } finally {
      runBlocking { store.settings(original) }
    }
  }

  @Test
  fun colorBlockPreview() {
    openSettings()
    tap("appearance")
    val preview = find("theme.preview")
    preview.assertIsDisplayed().assert(hasContentDescription("配色预览", substring = true))
    val frame = preview.fetchSemanticsNode().boundsInRoot
    val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
    Assert.assertEquals(root.center.x, frame.center.x, 1f)
    Assert.assertTrue("应仅展示一张竖向首页卡片", frame.width < frame.height)
    rule
        .onAllNodes(
            hasAnyAncestor(hasTestTag("theme.preview")) and
                (hasClickAction() or hasSetTextAction()),
            useUnmergedTree = true,
        )
        .assertCountEquals(0)
    rule.onAllNodesWithText("我们相识", useUnmergedTree = true).assertCountEquals(0)
    fun heroColor(): Int {
      val bounds = preview.fetchSemanticsNode().boundsInWindow
      val automation =
          androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
      val bitmap = requireNotNull(automation.takeScreenshot())
      return try {
        bitmap.getPixel(bounds.center.x.toInt(), (bounds.top + bounds.height * .3f).toInt())
      } finally {
        bitmap.recycle()
      }
    }
    val original = runBlocking { store.snapshot().prefs }
    try {
      // 默认主题为岁予品牌色（动态取色关闭）；强调色选项只在开启动态取色后出现。
      if (!original.dynamic) {
        tap("dynamic")
        waitFor { it.prefs.dynamic }
        rule.waitForIdle()
      }
      tap("accent")
      rule.onNodeWithText("玫瑰").performClick()
      waitFor { it.prefs.accent == 0xffb84c75.toInt() }
      rule.waitForIdle()
      val rose = heroColor()
      tap("accent")
      rule.onNodeWithText("松绿").performClick()
      waitFor { it.prefs.accent == 0xff3a854d.toInt() }
      rule.waitForIdle()
      rule.waitUntil(10000) { heroColor() != rose }
      Assert.assertNotEquals(rose, heroColor())
    } finally {
      runBlocking { store.settings(original) }
    }
  }

  @Test
  fun scaleAndNavigation() {
    openSettings()
    tap("appearance")
    find("theme.preview").assertExists()
    for ((fraction, value) in listOf(.002f to 80, .334f to 90, .667f to 100, .998f to 110)) {
      find("scale.slider").performScrollTo().performTouchInput {
        swipe(
            androidx.compose.ui.geometry.Offset(width * .48f, centerY),
            androidx.compose.ui.geometry.Offset(width * fraction, centerY),
            500,
        )
      }
      rule.waitForIdle()
      find("scale.value").assertTextEquals("$value%")
      waitFor { it.prefs.scale == value }
      rule.waitForIdle()
    }
    tap("scale.value")
    find("scale.input").performTextReplacement("111")
    find("scale.save").assertIsNotEnabled()
    find("scale.input").performTextReplacement("95")
    find("scale.save").performClick()
    waitFor { it.prefs.scale == 95 }
    rule.activityRule.scenario.recreate()
    find("scale.value").performScrollTo().assertTextEquals("95%")
    tap("scale.value")
    find("scale.reset").performClick()
    find("scale.save").performClick()
    waitFor { it.prefs.scale == 100 }
    find("back").performClick()
    val about = find("about")
    // 关于页与引导页的流彩背景是持续动画，暂停测试时钟推进，按帧驱动页面切换。
    rule.mainClock.autoAdvance = false
    try {
      about.performClick()
      rule.mainClock.advanceTimeBy(800)
      find("replay").performClick()
      rule.mainClock.advanceTimeBy(800)
      find("guide.skip").performClick()
      rule.mainClock.advanceTimeBy(800)
      find("license").assertExists()
    } finally {
      rule.mainClock.autoAdvance = true
    }
  }

  @Test
  fun backupDraftSurvivesReentry() {
    val context = rule.activity.applicationContext
    check(context.packageName == "com.suiyu.qa")
    try {
      openSettings()
      tap("backup")
      visible("automatic")
      tap("locations")
      tap("useRemote")
      find("server").assertExists()
      find("username").performTextReplacement("demo@example.com")
      find("credential").performTextReplacement("app-pass-123456")
      rule.waitUntil(10000) { readDraft(context)?.credential == "app-pass-123456" }
      // 退出备份页再进入：草稿里的地址、用户名、应用密码都应恢复。
      find("back").performClick()
      visible("backup")
      tap("backup")
      visible("automatic")
      tap("locations")
      find("username").assertTextContains("demo@example.com")
      val draft = readDraft(context)
      Assert.assertNotNull(draft)
      Assert.assertTrue(draft!!.webdavEnabled)
      Assert.assertEquals("demo@example.com", draft.user)
      Assert.assertEquals("app-pass-123456", draft.credential)
      Assert.assertTrue(draft.server.contains("dav.jianguoyun.com"))
    } finally {
      writeDraft(context, BackupConfig())
    }
  }

  @Test
  fun overviewCalendarYearMonthWheel() {
    dockItem("日历").performClick()
    visible("calendar.ym")
    tap("calendar.ym")
    find("wheel.year").assertExists()
    find("wheel.month").assertExists()
    find("month.cancel").performClick()
    rule.waitForIdle()
    find("calendar.ym").assertExists()
    dockItem("概览").performClick()
    expectHome()
  }

  @Test
  fun databaseRestore() {
    val context = rule.activity.applicationContext
    check(context.packageName == "com.suiyu.qa")
    val repository = context.store
    runBlocking(kotlinx.coroutines.Dispatchers.IO) {
      val original = repository.snapshot()
      val password = UUID.randomUUID().toString()
      val archive = pack(original, repository.media, password)
      val event = Event(title = "QA 还原", date = "2026-02-17", lunar = true)
      repository.save(event)
      val changed = repository.snapshot()
      val plan = inspect(archive, password)
      Assert.assertTrue(runCatching { repository.replace(original, plan.snapshot) }.isFailure)
      applyImport(context, changed, plan, password)
      Assert.assertEquals(original, repository.snapshot())
    }
  }
}
