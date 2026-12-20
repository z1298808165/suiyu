package com.suiyu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.suiyu.design.*
import com.suiyu.domain.*
import com.suiyu.domain.State
import com.suiyu.domain.festivalMark
import com.suiyu.domain.nextFestival
import java.time.*
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.*
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
private fun ReminderInfo(e: Event) {
  val context = LocalContext.current
  var blocked by remember { mutableStateOf(false) }
  var current by remember { mutableStateOf(Instant.now()) }
  androidx.lifecycle.compose.LifecycleResumeEffect(e.id) {
    val manager = context.getSystemService(android.app.NotificationManager::class.java)
    blocked =
        !manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(CHANNEL)?.importance == 0
    current = Instant.now()
    onPauseOrDispose {}
  }
  val planned = remember(e, current) { e.planReminders(current).firstOrNull() }
  LaunchedEffect(planned) {
    if (planned != null) {
      delay(Duration.between(Instant.now(), planned.at).toMillis().coerceAtLeast(1) + 50)
      current = Instant.now()
    }
  }
  when {
    blocked -> Hint("系统通知已关闭，请在编辑页的提醒与时区中开启。")
    planned == null -> Hint("没有待发送的提醒，请检查提醒日期和时间。")
    else ->
        Hint(
            "下次提醒 " +
                planned.at
                    .atZone(e.zoneId)
                    .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z", Locale.CHINA)),
        )
  }
}

@Composable
private fun SwipeDeleteCard(
    event: Event,
    compact: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
  val id = event.id
  val view = LocalView.current
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current
  // raw 为手指实际滑出的距离；卡片跟随手指 1:1 左移，滑满阈值即视为进度条走满。
  val threshold = with(density) { 92.dp.toPx() }
  val raw = remember { Animatable(0f) }
  val deleteRequest by rememberUpdatedState(onDelete)
  val danger = MiuixTheme.colorScheme.error
  Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
    // 圆圈进度条：随左滑幅度填充，滑满后弹出确认删除弹窗。
    Box(
        Modifier.align(Alignment.CenterEnd)
            .padding(end = 12.dp)
            .size(42.dp)
            .graphicsLayer {
              val p = (raw.value / threshold).coerceIn(0f, 1f)
              alpha = (p * 3f).coerceIn(0f, 1f)
              scaleX = .82f + .18f * p
              scaleY = .82f + .18f * p
              translationX = (1f - p) * 12.dp.toPx()
            }
            .testTag("swipeDelete.$id"),
        contentAlignment = Alignment.Center,
    ) {
      Canvas(Modifier.matchParentSize()) {
        val p = (raw.value / threshold).coerceIn(0f, 1f)
        val stroke = 4.dp.toPx()
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(stroke / 2f, stroke / 2f)
        drawArc(
            color = danger.copy(alpha = .18f),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        if (p > 0f) {
          drawArc(
              color = danger,
              startAngle = -90f,
              sweepAngle = 360f * p,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = stroke, cap = StrokeCap.Round),
          )
        }
      }
      Symbol(
          MiuixIcons.Symbol.Delete,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
          tint = danger.copy(alpha = .8f),
      )
    }
    Card(
        modifier =
            Modifier.fillMaxWidth()
                .offset { IntOffset((-raw.value).roundToInt(), 0) }
                .testTag("event.$id")
                .pointerInput(id) {
                  var fired = false
                  detectHorizontalDragGestures(
                      onDragStart = { fired = false },
                      onHorizontalDrag = { change, drag ->
                        change.consume()
                        if (fired) return@detectHorizontalDragGestures
                        val next = (raw.value - drag).coerceIn(0f, threshold)
                        scope.launch { raw.snapTo(next) }
                        if (next >= threshold) {
                          fired = true
                          view.performHapticFeedback(
                              android.view.HapticFeedbackConstants.CONFIRM,
                          )
                          deleteRequest()
                          scope.launch {
                            raw.animateTo(0f, spring(dampingRatio = .8f, stiffness = 520f))
                          }
                        }
                      },
                      onDragEnd = {
                        if (!fired)
                            scope.launch {
                              raw.animateTo(0f, spring(dampingRatio = .8f, stiffness = 420f))
                            }
                      },
                      onDragCancel = {
                        scope.launch {
                          raw.animateTo(0f, spring(dampingRatio = .8f, stiffness = 420f))
                        }
                      },
                  )
                },
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(),
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
        onClick =
            feedback {
              if (raw.value > 1f) scope.launch { raw.animateTo(0f) } else onOpen()
            },
    ) {
      Box(
          Modifier.fillMaxWidth().heightIn(min = if (compact) 68.dp else 112.dp),
          contentAlignment = Alignment.Center,
      ) {
        EventBackground(event, Modifier.matchParentSize())
        Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
      }
    }
  }
}

internal data class OverviewItem(
    val event: Event,
    val summary: Summary,
    val day: LocalDate?,
    val section: String,
)

internal fun overviewItems(active: List<Event>, manual: Boolean, now: Instant): List<OverviewItem> {
  val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
  return active
      .map { event ->
        val local = event.today(now)
        val summary = event.summary(local)
        val calendarDate =
            if (local == today && event.kind != Kind.PROGRESS) summary.next
            else event.calendarOccurrence(today)
        OverviewItem(event, summary, calendarDate, event.section(calendarDate, today))
      }
      .sortedWith(
          compareByDescending<OverviewItem> { it.event.pinned }
              .thenBy { if (manual) it.event.rank else it.day?.toEpochDay() ?: Long.MAX_VALUE }
              .thenBy { it.event.id },
      )
}

@Composable
fun Today(
    data: Snapshot,
    now: Instant,
    sort: () -> Unit,
    reorderItems: (List<Event>) -> Unit,
    search: Boolean,
    open: (Event) -> Unit,
    remove: (Event) -> Unit,
) {
  val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
  val context = LocalContext.current
  var query by rememberSaveable { mutableStateOf("") }
  var selectedTags by rememberSaveable { mutableStateOf(listOf<String>()) }
  var matchAll by rememberSaveable { mutableStateOf(false) }
  var filterDay by rememberSaveable { mutableStateOf<String?>(null) }
  val filterDate =
      remember(filterDay) { filterDay?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }
  var deleting by remember { mutableStateOf<Event?>(null) }
  fun clearSearch() {
    query = ""
    selectedTags = emptyList()
    matchAll = false
  }
  val active = remember(data.events) { data.events.filter { it.state == State.ACTIVE } }
  val manual = data.prefs.manual
  val lunar by
      produceState("", today) { value = withContext(Dispatchers.Default) { today.chinese().label } }
  val holiday by
      produceState<UpcomingHoliday?>(null, today) {
        value =
            withContext(Dispatchers.Default) {
              Holidays.upcoming(context.applicationContext, today)
            }
      }
  LaunchedEffect(search) { if (!search) clearSearch() else filterDay = null }
  val computed by
      produceState<List<OverviewItem>?>(null, data.events, manual, now) {
        value = withContext(Dispatchers.Default) { overviewItems(active, manual, now) }
      }
  val all = computed ?: return
  if (!search) {
    val week by
        produceState<WeekOverview?>(null, today, active) {
          value = withContext(Dispatchers.Default) { weekOverview(today, active) }
        }
    val festival by
        produceState<Pair<LocalDate, String>?>(null, today) {
          value = withContext(Dispatchers.Default) { today.nextFestival(60) }
        }
    OverviewHero(
        today,
        lunar,
        holiday,
        festival,
        week?.takeIf { it.start == today },
        all.isEmpty(),
        filterDate,
    ) { picked ->
      filterDay = if (filterDate == picked) null else picked.toString()
    }
    if (all.isEmpty())
        QuietState(MiuixIcons.Symbol.Favorites, "记下第一个日子", "轻触右下角的加号，记下生日、纪念日或期待的旅程。")
  }
  if (search || all.isNotEmpty()) {
    if (search) {
      SearchField(query, "query") { query = it }
      val filters = remember(active) { active.flatMap { it.tags }.distinct().sorted() }
      LaunchedEffect(filters) { selectedTags = selectedTags.filter { it in filters } }
      if (filters.isNotEmpty()) {
        ChoiceGrid(filters.size, 92) { i, cell ->
          val label = filters[i]
          val chosen = label in selectedTags
          Choice(label, "filter$i", chosen, palette, cell) {
            selectedTags = if (chosen) selectedTags - label else selectedTags + label
          }
        }
        if (selectedTags.size > 1)
            Options(listOf("任一标签", "同时满足"), if (matchAll) 1 else 0, "match") { matchAll = it == 1 }
      }
    }
    val list =
        remember(all, search, query, selectedTags, matchAll, filterDay) {
          when {
            search -> all.filter { (e, _) -> e.matches(query, selectedTags, matchAll) }
            filterDate != null -> all.filter { it.event.occursOn(filterDate) }
            else -> all
          }
        }
    val activeFilter = if (!search) filterDate else null
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Heading(
          when {
            search -> "匹配 ${list.size} 项"
            activeFilter != null ->
                "${activeFilter.monthValue} 月 ${activeFilter.dayOfMonth} 日 · ${list.size} 项"
            else -> "我的日子 · ${list.size}"
          },
      )
      if (activeFilter != null) {
        Action("显示全部", "week.clear") { filterDay = null }
      } else if (!search && list.size > 1) {
        IconAction(
            MiuixIcons.Symbol.Sort1,
            if (manual) "切换至日期排序" else "切换至手动排序",
            "sort",
            onClick = sort,
        )
      }
    }
    if (list.isEmpty())
        QuietState(
            MiuixIcons.Symbol.Search,
            if (activeFilter != null) "这一天暂无安排" else "没有匹配的日子",
            when {
              activeFilter != null -> "可切换其他日期，或轻触「显示全部」查看所有事项。"
              all.isEmpty() -> "返回概览，先添加一个日子。"
              else -> "试试其他标题、标签或备注。"
            },
        )
    val grouped = !search && !manual && activeFilter == null && list.size > 1
    val sections = if (grouped) list.groupBy { it.section } else mapOf("" to list)
    val order = if (grouped) listOf("置顶", "今天", "未来 30 天", "长期记录") else listOf("")
    for (name in order) {
      val entries = sections[name] ?: continue
      if (name.isNotEmpty()) Hint("$name · ${entries.size}")
      entries.forEachIndexed { index, (e, result) ->
        key(e.id) {
          SwipeDeleteCard(e, data.prefs.compact, { open(e) }, { deleting = e }) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              LiveFace(e, result, data.prefs.mono, data.prefs.compact)
              result.progress?.let { percent ->
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
              }
            }
            if (manual && !search && index > 0 && entries[index - 1].event.pinned == e.pinned)
                Action("上移", "up$index", modifier = Modifier.widthIn(min = 80.dp)) {
                  val orderList =
                      list
                          .map { it.event }
                          .toMutableList()
                          .apply { add(index - 1, removeAt(index)) }
                  reorderItems(orderList)
                }
          }
        }
      }
    }
    if (!search && activeFilter == null)
        list.singleOrNull()?.event?.takeIf { it.reminders.isNotEmpty() }?.let { ReminderInfo(it) }
    if (manual && !search && activeFilter == null && list.size > 1) Caption("上移可调整同组顺序，置顶事项优先显示。")
  }
  // 弹窗保持组合，由 show 驱动退出动画；deleting 清空后沿用最近一次目标，避免标题闪烁。
  var shownDelete by remember { mutableStateOf<Event?>(null) }
  if (deleting != null) shownDelete = deleting
  val pendingDelete = deleting ?: shownDelete
  GlassDialog(
      show = deleting != null,
      title = "删除「${pendingDelete?.title?.ifBlank { pendingDelete.kind.label }.orEmpty()}」？",
      summary = "移入回收站，可在 30 天内恢复。",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { deleting = null },
  ) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      GlassDialogButton(
          onClick = { deleting = null },
          modifier = Modifier.weight(1f).testTag("cancelDelete"),
      ) {
        Text("取消", style = MiuixTheme.textStyles.button)
      }
      GlassDialogButton(
          onClick = {
            val event = deleting
            deleting = null
            if (event != null) remove(event)
          },
          role = GlassDialogButtonRole.Destructive,
          modifier = Modifier.weight(1f).testTag("deleteConfirm"),
      ) {
        Text("删除", style = MiuixTheme.textStyles.button)
      }
    }
  }
}

@Composable
fun Details(
    e: Event,
    prefs: Preferences,
    journal: Journal,
    tab: Int,
    back: () -> Unit,
    edit: (Event) -> Unit,
    leave: () -> Unit,
    manageWidget: () -> Unit,
) {
  val context = LocalContext.current
  var sheet by rememberSaveable { mutableStateOf(false) }
  var timeRef by remember(e) { mutableStateOf(Instant.now()) }
  androidx.lifecycle.compose.LifecycleResumeEffect(e.id) {
    timeRef = Instant.now()
    onPauseOrDispose {}
  }
  val today = e.today(timeRef)
  val boundary =
      remember(e, today, timeRef) {
        val target = e.atDate(today).toInstant()
        if (timeRef < target) target else today.plusDays(1).atStartOfDay(e.zoneId).toInstant()
      }
  LaunchedEffect(boundary) {
    delay(Duration.between(Instant.now(), boundary).toMillis().coerceAtLeast(1) + 50)
    timeRef = Instant.now()
  }
  val s = remember(e, today) { e.summary(today) }
  val from =
      if (e.time != null && timeRef >= e.atDate(today).toInstant()) today.plusDays(1) else today
  val nextDate = remember(e, from) { e.next(from) }
  var sharing by remember { mutableStateOf(false) }
  var reverse by rememberSaveable { mutableStateOf(false) }
  var deleting by rememberSaveable { mutableStateOf(false) }
  val reversible = (e to s).canReverse()
  val flipped = reverse && reversible
  SecondaryPage(
      "详情",
      prefs,
      tab,
      back = back,
      actions = {
        if (e.state == State.ACTIVE) {
          IconAction(MiuixIcons.Symbol.Edit, "编辑", "edit") { edit(e) }
          HeaderAction(MiuixIcons.Symbol.More, "更多操作", "detail.more") { sheet = true }
        }
      },
  ) {
    Hero(
        e,
        s.main,
        s.other,
        prefs.mono,
        summary = s,
        reversed = flipped,
        click = if (reversible) ({ reverse = !reverse }) else null,
    )
    Panel {
      Heading(
          e.kind.label +
              " · " +
              if (e.unknownYear) {
                if (e.lunar) e.start.chinese().label else e.date.drop(5)
              } else e.date,
      )
      if (!e.unknownYear) Hint("农历${e.start.chinese().label}  ·  ${e.zoneId.id}")
      if (e.kind == Kind.BIRTHDAY && !e.unknownYear && today >= e.start)
          Body("已满 ${Period.between(e.start, today).years} 周岁")
      if (e.kind == Kind.PROGRESS) Hint("结束日 ${e.end}，包含当天")
      e.time?.let { Hint("目标时间 · $it") }
      if (e.notes.isNotBlank()) Body(e.notes)
      if (e.tags.isNotEmpty()) Hint(e.tags.joinToString("  ") { "#$it" })
      e.milestoneDate?.let { Hint("第 ${e.milestone} 天 · $it") }
      if (e.lunarYearEnd) Hint("每年除夕，随农历年末调整")
      if (e.kind == Kind.ANNIVERSARY && e.repeat == Cycle.YEAR && nextDate != null) {
        val next = nextDate
        val years =
            if (e.lunar) next.chinese().year - e.start.chinese().year else next.year - e.start.year
        if (years > 0) Hint("$next · 满 $years 周年")
      }
      if (e.reminders.isNotEmpty() && e.state == State.ACTIVE) ReminderInfo(e)
    }
    if (e.state != State.ACTIVE) {
      Action("恢复事项", "recover", true, Modifier.fillMaxWidth()) {
        journal.change(leave) { save(e.copy(state = State.ACTIVE, deletedAt = null)) }
      }
      if (e.state == State.ARCHIVED)
          Action("移入回收站", "delete", modifier = Modifier.fillMaxWidth()) { deleting = true }
    } else {
      val shareCount =
          remember(sharing, e, flipped) {
            val captured = Instant.now()
            e.clock(captured, flipped).label(captured)
          }
      CardShareDialog(sharing, e, shareCount, if (flipped) s.main else s.other, prefs.mono) {
        sharing = false
      }
      if (e.repeat != Cycle.ONCE)
          Panel {
            Heading("接下来的日子")
            val upcoming by
                produceState<List<String>?>(null, e, from) {
                  value =
                      withContext(Dispatchers.Default) {
                        e.upcoming(from).map { "$it　农历${it.chinese().label}" }
                      }
                }
            val dates = upcoming
            when {
              dates == null -> Hint("正在计算日期…")
              dates.isEmpty() -> Hint("没有后续日期")
              else -> dates.forEach { Hint(it) }
            }
            nextDate?.let { next ->
              Line("跳过下一次", next.toString(), "skip") {
                journal.change { save(e.copy(skip = e.skip + next.toString())) }
              }
            }
            if (e.skip.isNotEmpty())
                Line("恢复已跳过的日期", "${e.skip.size} 项", "unskip") {
                  journal.change { save(e.copy(skip = emptySet())) }
                }
          }
      var archiving by rememberSaveable { mutableStateOf(false) }
      GlassBottomSheet(
          show = sheet,
          onDismissRequest = { sheet = false },
          backdrop = LocalGlassContentBackdrop.current,
          title = "事项操作",
      ) {
        Column(
            Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          MenuPanel {
            Line(
                if (e.pinned) "取消置顶" else "置顶显示",
                if (e.pinned) "恢复普通排序" else "排在最前",
                if (e.pinned) "unpin" else "pin",
                fullRow = true,
            ) {
              sheet = false
              journal.change { save(e.copy(pinned = !e.pinned)) }
            }
            Line("分享", "图片卡片或文字", "share", fullRow = true) {
              sheet = false
              sharing = true
            }
            Line("放到桌面", "预览与选择尺寸", "pinWidget", fullRow = true) {
              sheet = false
              manageWidget()
            }
            Line(
                "添加到系统日历",
                if (e.repeat == Cycle.ONCE) "在日历中确认" else "仅下一次",
                "calendar.insert",
                fullRow = true,
            ) {
              sheet = false
              context.addToCalendar(e)
            }
          }
          MenuPanel {
            Line("归档", "停止提醒", "archiveEvent", fullRow = true) {
              sheet = false
              archiving = true
            }
            Line("删除", "移入回收站", "delete", fullRow = true) {
              sheet = false
              deleting = true
            }
          }
          Action("关闭", "detail.close", true, Modifier.fillMaxWidth()) { sheet = false }
        }
      }
      GlassDialog(
          show = archiving,
          title = "归档「${e.title.ifBlank { e.kind.label }}」？",
          summary = "归档后不再提醒，也不会出现在概览里；可在设置的归档中随时恢复。",
          backdrop = LocalGlassContentBackdrop.current,
          onDismissRequest = { archiving = false },
      ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          GlassDialogButton(
              onClick = { archiving = false },
              modifier = Modifier.weight(1f).testTag("cancelArchive"),
          ) {
            Text("取消", style = MiuixTheme.textStyles.button)
          }
          GlassDialogButton(
              onClick = {
                archiving = false
                journal.change(leave) { save(e.copy(state = State.ARCHIVED)) }
              },
              role = GlassDialogButtonRole.Primary,
              modifier = Modifier.weight(1f).testTag("archiveConfirm"),
          ) {
            Text("归档", style = MiuixTheme.textStyles.button)
          }
        }
      }
    }
    GlassDialog(
        show = deleting,
        title = "删除「${e.title.ifBlank { e.kind.label }}」？",
        summary = "移入回收站，可在 30 天内恢复。",
        backdrop = LocalGlassContentBackdrop.current,
        onDismissRequest = { deleting = false },
    ) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassDialogButton(
            onClick = { deleting = false },
            modifier = Modifier.weight(1f).testTag("cancelDelete"),
        ) {
          Text("取消", style = MiuixTheme.textStyles.button)
        }
        GlassDialogButton(
            onClick = {
              deleting = false
              journal.change(leave) {
                save(e.copy(state = State.TRASH, deletedAt = System.currentTimeMillis()))
              }
            },
            role = GlassDialogButtonRole.Destructive,
            modifier = Modifier.weight(1f).testTag("deleteConfirm"),
        ) {
          Text("删除", style = MiuixTheme.textStyles.button)
        }
      }
    }
  }
}

private const val CAL_MIN_YEAR = 1901
private const val CAL_MAX_YEAR = 2100
private const val CAL_MONTHS = (CAL_MAX_YEAR - CAL_MIN_YEAR + 1) * 12

private fun monthPage(date: LocalDate): Int = (date.year - CAL_MIN_YEAR) * 12 + date.monthValue - 1

private fun pageMonth(page: Int): YearMonth = YearMonth.of(CAL_MIN_YEAR + page / 12, page % 12 + 1)

private data class MonthCell(
    val lunar: String,
    val events: List<Event>,
    val holiday: String?,
    val festival: String?,
)

@Composable
private fun MonthGrid(
    month: YearMonth,
    selected: LocalDate?,
    today: LocalDate,
    events: List<Event>,
    onChoose: (LocalDate) -> Unit,
) {
  val context = LocalContext.current
  val grid by
      produceState<Map<Int, MonthCell>>(emptyMap(), month, events) {
        value =
            withContext(Dispatchers.Default) {
              (1..month.lengthOfMonth()).associateWith { d ->
                val day = month.atDay(d)
                val lunar = day.chinese()
                MonthCell(
                    if (lunar.day == 1) lunar.monthName else lunar.dayName,
                    events.filter { it.occursOn(day) },
                    Holidays.cellLabel(context.applicationContext, day),
                    day.festivalMark(),
                )
              }
            }
      }
  val offset = month.atDay(1).dayOfWeek.value - 1
  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    repeat(6) { week ->
      Row(
          Modifier.fillMaxWidth().height(58.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        repeat(7) { col ->
          val d = week * 7 + col + 1 - offset
          if (d !in 1..month.lengthOfMonth()) {
            Spacer(Modifier.weight(1f).fillMaxHeight())
          } else {
            val day = month.atDay(d)
            val cell = grid[d]
            val picked = day == selected
            val isToday = day == today
            val cellShape = RoundedCornerShape(14.dp)
            val holiday = cell?.holiday
            val festival = cell?.festival
            val subLabel = holiday ?: festival ?: cell?.lunar.orEmpty()
            val highlight = if (holiday != null) holiday != "班" else festival != null
            Column(
                Modifier.weight(1f)
                    .fillMaxHeight()
                    .clip(cellShape)
                    .background(if (picked) palette.tint else Color.Transparent, cellShape)
                    .then(
                        if (isToday && !picked)
                            Modifier.border(1.dp, palette.accent.copy(alpha = .55f), cellShape)
                        else Modifier,
                    )
                    .clickable(onClick = feedback { onChoose(day) })
                    .semantics { this.selected = picked }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
              Text(
                  d.toString(),
                  style = metaTextStyle().let { if (picked || isToday) it.semi() else it },
                  color = if (picked) palette.ink else palette.text,
              )
              Text(
                  subLabel,
                  style = microTextStyle(),
                  maxLines = 1,
                  color =
                      when {
                        picked && highlight -> palette.ink
                        highlight -> palette.accent
                        else -> palette.hint
                      },
              )
              Spacer(Modifier.height(2.dp))
              Box(
                  Modifier.size(4.dp)
                      .clip(CircleShape)
                      .background(
                          if (cell?.events?.isNotEmpty() == true) palette.accent
                          else Color.Transparent,
                      ),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun CalendarPage(
    data: Snapshot,
    date: LocalDate,
    choose: (LocalDate) -> Unit,
    open: (Event) -> Unit,
    now: Instant,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val today = now.atZone(ZoneId.systemDefault()).toLocalDate()
  val active = remember(data.events) { data.events.filter { it.state == State.ACTIVE } }
  val pager = rememberPagerState(initialPage = monthPage(date), pageCount = { CAL_MONTHS })
  val latestDate by rememberUpdatedState(date)
  val latestChoose by rememberUpdatedState(choose)
  LaunchedEffect(date) {
    val target = monthPage(date)
    if (pager.currentPage != target) pager.scrollToPage(target)
  }
  LaunchedEffect(pager) {
    snapshotFlow { pager.settledPage }
        .collect { page ->
          val month = pageMonth(page)
          if (YearMonth.from(latestDate) != month) {
            latestChoose(month.atDay(minOf(latestDate.dayOfMonth, month.lengthOfMonth())))
          }
        }
  }
  val shownMonth = pageMonth(pager.currentPage)
  var monthPicker by remember { mutableStateOf(false) }
  val lunarDate = remember(date) { date.chinese().label }
  val holidayToday by
      produceState<String?>(null, date) {
        value = null
        value =
            withContext(Dispatchers.Default) {
              Holidays.entry(context.applicationContext, date)?.name
            }
      }
  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      IconAction(
          MiuixIcons.Symbol.ChevronBackward,
          "上个月",
          "previous",
          enabled = pager.currentPage > 0,
      ) {
        scope.launch { if (pager.currentPage > 0) pager.animateScrollToPage(pager.currentPage - 1) }
      }
      Row(
          Modifier.clip(RoundedCornerShape(12.dp))
              .clickable(onClickLabel = "选择年份和月份", onClick = feedback { monthPicker = true })
              .testTag("calendar.ym")
              .padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text("${shownMonth.year} 年", style = sectionTextStyle().semi(), color = palette.text)
        Text(
            "${shownMonth.monthValue} 月",
            style = sectionTextStyle().semi(),
            color = palette.accent,
        )
        Symbol(
            MiuixIcons.Symbol.ChevronForward,
            "选择年份和月份",
            Modifier.size(18.dp),
            tint = palette.hint,
        )
      }
      IconAction(
          MiuixIcons.Symbol.ChevronForward,
          "下个月",
          "next",
          enabled = pager.currentPage < CAL_MONTHS - 1,
      ) {
        scope.launch {
          if (pager.currentPage < CAL_MONTHS - 1) pager.animateScrollToPage(pager.currentPage + 1)
        }
      }
    }
    MonthYearDialog(
        show = monthPicker,
        initial = shownMonth,
        onDismiss = { monthPicker = false },
    ) { target ->
      monthPicker = false
      choose(target.atDay(minOf(date.dayOfMonth, target.lengthOfMonth())))
    }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Hint("$lunarDate${holidayToday?.let { " · $it" }.orEmpty()}", Modifier.weight(1f))
      Action("今天", "today", enabled = date != today) { choose(today) }
    }
  }
  Panel {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        "一二三四五六日"
            .forEach { title ->
              Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Caption(title.toString())
              }
            }
      }
      HorizontalPager(
          state = pager,
          modifier = Modifier.fillMaxWidth().height(368.dp).testTag("calendar.pager"),
          pageSpacing = 12.dp,
      ) { page ->
        val month = pageMonth(page)
        MonthGrid(month, date.takeIf { YearMonth.from(it) == month }, today, active) { choose(it) }
      }
    }
  }
  val dateMark = remember(date) { date.festivalMark() }
  Heading(
      "${date.monthValue} 月 ${date.dayOfMonth} 日 · ${date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.CHINA)}" +
          (dateMark?.let { " · $it" } ?: ""),
  )
  val results by
      produceState<List<Event>?>(null, active, date) {
        value = null
        value = withContext(Dispatchers.Default) { active.filter { it.occursOn(date) } }
      }
  val items = results ?: return
  if (items.isEmpty()) QuietState(MiuixIcons.Symbol.Date, "这一天还空着", "轻触右上角加号，直接为这一天新建事项。")
  else
      MenuPanel {
        items.forEach { e ->
          Line(e.title, e.kind.label, "calendar.${e.id}", fullRow = true) { open(e) }
        }
      }
}
