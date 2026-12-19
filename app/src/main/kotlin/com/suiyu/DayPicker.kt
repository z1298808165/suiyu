package com.suiyu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.suiyu.design.*
import com.suiyu.domain.chinese
import com.suiyu.domain.festivalMark
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val PICK_MIN_YEAR = 1901
private const val PICK_MAX_YEAR = 2100
private val solarPages by lazy {
  (PICK_MIN_YEAR..PICK_MAX_YEAR).flatMap { y -> (1..12).map { y to it } }
}

/** 公历与农历共用的日期选择入口：两者都使用同一套日历网格与玻璃弹窗。 传入 [lunarChange] 时，公历/农历切换收进日历组件内部。 */
@Composable
fun PickDay(
    title: String,
    date: LocalDate,
    lunar: Boolean,
    lunarChange: ((Boolean) -> Unit)? = null,
    update: (LocalDate) -> Unit,
) {
  var show by remember { mutableStateOf(false) }
  val summary =
      remember(date, lunar) {
        if (lunar) date.chinese().let { "${it.year}年${it.label}" } else date.toString()
      }
  Line(title, summary, "date.$title") { show = true }
  DayPickerDialog(
      show = show,
      title = title,
      lunar = lunar,
      initial = date,
      lunarChange = lunarChange,
      onDismiss = { show = false },
      onPick = {
        show = false
        update(it)
      },
  )
}

private data class DayMark(val text: String, val accent: Boolean = false)

@Composable
private fun DayPickerDialog(
    show: Boolean,
    title: String,
    lunar: Boolean,
    initial: LocalDate,
    lunarChange: ((Boolean) -> Unit)?,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  // 公历与农历共用同一套公历日历表：切换历法只改变日期的读取/保存方式，不换表。
  var ready by remember { mutableStateOf<List<Pair<Int, Int>>?>(null) }
  LaunchedEffect(show) {
    if (show && ready == null) ready = withContext(Dispatchers.Default) { solarPages }
  }
  val months = ready
  if (months == null) {
    if (show) Hint("正在准备日历…")
    return
  }
  val initialPair = initial.year to initial.monthValue
  val initialIndex = remember(months, initialPair) { months.indexOf(initialPair).coerceAtLeast(0) }
  val pager = rememberPagerState(initialPage = initialIndex, pageCount = { months.size })
  var selected by remember(initial) { mutableStateOf(initial) }
  LaunchedEffect(show) {
    if (show) {
      selected = initial
      if (pager.currentPage != initialIndex) pager.scrollToPage(initialIndex)
    }
  }
  val currentPage = months.getOrElse(pager.currentPage) { months.last() }
  val year = currentPage.first
  val month = currentPage.second
  fun pageOf(y: Int, m: Int): Int {
    val exact = months.indexOf(y to m)
    if (exact >= 0) return exact
    val first = months.indexOfFirst { it.first == y }
    return if (first >= 0) first else pager.currentPage
  }
  fun shiftYear(delta: Int) {
    val target = (year + delta).coerceIn(PICK_MIN_YEAR, PICK_MAX_YEAR)
    if (target == year) return
    val index = pageOf(target, month)
    scope.launch { pager.animateScrollToPage(index) }
  }
  fun shiftMonth(delta: Int) {
    val target = (pager.currentPage + delta).coerceIn(0, months.lastIndex)
    if (target == pager.currentPage) return
    scope.launch { pager.animateScrollToPage(target) }
  }
  // 点年份或月份分别打开单个拨盘：只选年或只选月，简单直接。
  var wheelMode by remember { mutableIntStateOf(0) }
  var wheelYear by remember { mutableIntStateOf(year) }
  var wheelMonth by remember { mutableIntStateOf(month) }
  fun openYearWheel() {
    wheelYear = year
    wheelMode = 1
  }
  fun openMonthWheel() {
    wheelMonth = month
    wheelMode = 2
  }
  fun closeWheel() {
    wheelMode = 0
  }
  fun jumpTo(y: Int, m: Int) {
    val index = months.indexOf(y to m)
    if (index >= 0) scope.launch { pager.animateScrollToPage(index) }
    wheelMode = 0
  }
  val pickedLunar = remember(selected) { selected.chinese() }
  val canConfirm =
      currentPage == (selected.year to selected.monthValue) &&
          !pager.isScrollInProgress &&
          selected.year in PICK_MIN_YEAR..PICK_MAX_YEAR
  val today = remember { LocalDate.now() }
  val backdrop = LocalGlassContentBackdrop.current ?: rememberLayerBackdrop()

  GlassDialog(
      show = show,
      title = title,
      summary = if (lunar) "共用一套公历日历网格，数字下方为农历，按农历读取与保存" else "共用一套公历日历网格，数字下方为农历，按公历读取与保存",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { if (wheelMode != 0) wheelMode = 0 else onDismiss() },
  ) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (lunarChange != null && wheelMode == 0) {
        GlassSegmentedTabRow(
            listOf("公历", "农历"),
            if (lunar) 1 else 0,
            { idx -> if ((idx == 1) != lunar) lunarChange(idx == 1) },
            backdrop,
            Modifier.fillMaxWidth().testTag("calendarMode"),
        )
      }
      if (wheelMode != 0) {
        if (wheelMode == 1) {
          Caption("选择年份")
          TickWheel(
              wheelYear,
              { wheelYear = it },
              PICK_MIN_YEAR..PICK_MAX_YEAR,
              tag = "pick.yearWheel",
              label = { "$it 年" },
              itemHeight = 48.dp,
              visibleItemCount = 5,
          )
        } else {
          Caption("选择月份")
          TickWheel(
              wheelMonth,
              { wheelMonth = it },
              1..12,
              tag = "pick.monthWheel",
              wrapAround = true,
              label = { "$it 月" },
              itemHeight = 48.dp,
              visibleItemCount = 5,
          )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          GlassDialogButton(
              onClick = { closeWheel() },
              modifier = Modifier.weight(1f).testTag("pick.wheelBack"),
          ) {
            Text("返回", style = MiuixTheme.textStyles.button)
          }
          GlassDialogButton(
              onClick = {
                jumpTo(
                    if (wheelMode == 1) wheelYear else year,
                    if (wheelMode == 2) wheelMonth else month,
                )
              },
              role = GlassDialogButtonRole.Primary,
              modifier = Modifier.weight(1f).testTag("pick.wheelGo"),
          ) {
            Text("跳转", style = MiuixTheme.textStyles.button)
          }
        }
      } else {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          PickNav(
              "上一年",
              "pick.prevYear",
              MiuixIcons.Symbol.ChevronBackward,
              enabled = year > PICK_MIN_YEAR,
          ) {
            shiftYear(-1)
          }
          Text(
              "$year 年",
              style = MiuixTheme.textStyles.title4,
              color = palette.text,
              modifier =
                  Modifier.clip(RoundedCornerShape(10.dp))
                      .clickable(onClick = feedback { openYearWheel() })
                      .testTag("pick.year")
                      .padding(horizontal = 14.dp, vertical = 8.dp),
          )
          PickNav(
              "下一年",
              "pick.nextYear",
              MiuixIcons.Symbol.ChevronForward,
              enabled = year < PICK_MAX_YEAR,
          ) {
            shiftYear(1)
          }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          PickNav(
              "上个月",
              "pick.prevMonth",
              MiuixIcons.Symbol.ChevronBackward,
              enabled = pager.currentPage > 0,
          ) {
            shiftMonth(-1)
          }
          Text(
              "$month 月",
              style = MiuixTheme.textStyles.title4,
              color = palette.accent,
              modifier =
                  Modifier.clip(RoundedCornerShape(10.dp))
                      .clickable(onClick = feedback { openMonthWheel() })
                      .testTag("pick.month")
                      .padding(horizontal = 14.dp, vertical = 8.dp),
          )
          PickNav(
              "下个月",
              "pick.nextMonth",
              MiuixIcons.Symbol.ChevronForward,
              enabled = pager.currentPage < months.lastIndex,
          ) {
            shiftMonth(1)
          }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          "一二三四五六日"
              .forEach { label ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                  Caption(label.toString())
                }
              }
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().height(296.dp).testTag("pick.pager"),
            pageSpacing = 12.dp,
        ) { page ->
          val (y, m) = months[page]
          val ym = remember(y, m) { YearMonth.of(y, m) }
          val offset = ym.atDay(1).dayOfWeek.value - 1
          val dayCount = ym.lengthOfMonth()
          val selectedDay =
              if (selected.year == y && selected.monthValue == m) selected.dayOfMonth else 0
          val todayDay = if (today.year == y && today.monthValue == m) today.dayOfMonth else 0
          val marks by
              produceState<Map<Int, DayMark>?>(null, y, m) {
                value =
                    withContext(Dispatchers.Default) {
                      (1..dayCount).associateWith { day ->
                        val solar = LocalDate.of(y, m, day)
                        val holiday = Holidays.cellLabel(context.applicationContext, solar)
                        when {
                          holiday != null -> DayMark(holiday, accent = holiday != "班")
                          else -> {
                            val festival = solar.festivalMark()
                            if (festival != null) DayMark(festival, accent = true)
                            else {
                              val value = solar.chinese()
                              DayMark(if (value.day == 1) value.monthName else value.dayName)
                            }
                          }
                        }
                      }
                    }
              }
          val note = marks
          CalendarGrid(
              offset,
              dayCount,
              selectedDay,
              todayDay,
              label = { day -> note?.get(day)?.text },
              accent = { day -> note?.get(day)?.accent == true },
          ) { day ->
            selected = LocalDate.of(y, m, day)
          }
        }
        val holiday = if (lunar) Holidays.entry(context.applicationContext, selected) else null
        Hint(
            when {
              currentPage != (selected.year to selected.monthValue) -> "请在当前月份选择日期"
              selected.year !in PICK_MIN_YEAR..PICK_MAX_YEAR -> "请选择公历 1901 至 2100 年内的日期"
              lunar ->
                  "农历 ${pickedLunar.label} · 对应公历 $selected" +
                      (holiday?.let { " · ${it.name}" }.orEmpty())
              else -> "已选 $selected · 农历 ${pickedLunar.label}"
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          GlassDialogButton(
              onClick = onDismiss,
              modifier = Modifier.weight(1f).testTag("date.cancel"),
          ) {
            Text("取消", style = MiuixTheme.textStyles.button)
          }
          GlassDialogButton(
              onClick = { if (canConfirm) onPick(selected) },
              enabled = canConfirm,
              role = GlassDialogButtonRole.Primary,
              modifier = Modifier.weight(1f).testTag("date.confirm"),
          ) {
            Text("确定", style = MiuixTheme.textStyles.button)
          }
        }
      }
    }
  }
}

@Composable
private fun PickNav(
    title: String,
    id: String,
    icon: top.yukonga.miuix.kmp.symbol.VariableSymbol,
    enabled: Boolean = true,
    click: () -> Unit,
) {
  IconButton(
      onClick = feedback(click),
      modifier = Modifier.testTag(id),
      enabled = enabled,
      minWidth = 48.dp,
      minHeight = 48.dp,
  ) {
    Symbol(
        icon,
        contentDescription = title,
        modifier = Modifier.size(AppIconSize),
        tint = if (enabled) palette.accent else palette.hint.copy(alpha = .4f),
    )
  }
}

@Composable
private fun CalendarGrid(
    offset: Int,
    dayCount: Int,
    selectedDay: Int,
    todayDay: Int,
    label: (Int) -> String?,
    accent: (Int) -> Boolean = { false },
    onPick: (Int) -> Unit,
) {
  val shape = RoundedCornerShape(12.dp)
  Column(Modifier.fillMaxWidth().height(296.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    repeat(6) { row ->
      Row(
          Modifier.fillMaxWidth().height(46.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        repeat(7) { col ->
          val day = row * 7 + col + 1 - offset
          if (day !in 1..dayCount) {
            Spacer(Modifier.weight(1f).fillMaxHeight())
          } else {
            val picked = day == selectedDay
            val isToday = day == todayDay
            Column(
                Modifier.weight(1f)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(if (picked) palette.tint else Color.Transparent, shape)
                    .then(
                        if (isToday && !picked)
                            Modifier.border(1.dp, palette.accent.copy(alpha = .55f), shape)
                        else Modifier,
                    )
                    .clickable(onClick = feedback { onPick(day) })
                    .semantics { selected = picked }
                    .testTag("pick.day.$day"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
              Text(
                  day.toString(),
                  style = bodyTextStyle().let { if (picked || isToday) it.semi() else it },
                  color = if (picked) palette.ink else palette.text,
              )
              val extra = label(day)
              if (extra != null) {
                Text(
                    extra,
                    style = microTextStyle(),
                    color =
                        when {
                          accent(day) -> palette.accent
                          picked -> palette.ink.copy(alpha = .8f)
                          else -> palette.hint
                        },
                    maxLines = 1,
                )
              }
            }
          }
        }
      }
    }
  }
}
