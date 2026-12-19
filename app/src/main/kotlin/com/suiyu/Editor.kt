package com.suiyu

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.suiyu.design.Choice
import com.suiyu.design.LocalGlassContentBackdrop
import com.suiyu.design.TickWheel
import com.suiyu.domain.*
import java.time.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.nav.gesture.PredictiveBackHandler
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun Templates(day: LocalDate, create: (Event) -> Unit) {
  Hint("$day  ·  选择类型后可以调整日期")
  val descriptions = listOf("相识、结婚、入职", "公历或农历每年庆祝", "考试、旅行、目标", "查看区间完成比例")
  MenuPanel {
    Kind.entries.forEach { kind ->
      Line(kind.label, descriptions[kind.ordinal], "template${kind.ordinal}", fullRow = true) {
        create(
            Event(
                title = "",
                kind = kind,
                date = day.toString(),
                end = if (kind == Kind.PROGRESS) day.plusDays(30).toString() else null,
                repeat =
                    if (kind in listOf(Kind.ANNIVERSARY, Kind.BIRTHDAY)) Cycle.YEAR else Cycle.ONCE,
                down = kind != Kind.ANNIVERSARY,
                art = kind.ordinal * 3,
            ),
        )
      }
    }
  }
}

@Composable
private fun TimeLine(title: String, value: String, set: (String) -> Unit) {
  val time =
      remember(value) { runCatching { LocalTime.parse(value) }.getOrElse { LocalTime.of(9, 0) } }
  var show by remember { mutableStateOf(false) }
  Line(title, value, "time.$title") { show = true }
  TimePickerDialog(show = show, title = title, initial = time, onDismiss = { show = false }) {
      picked ->
    show = false
    set(picked.toString())
  }
}

@Composable
private fun TimePickerDialog(
    show: Boolean,
    title: String,
    initial: LocalTime,
    onDismiss: () -> Unit,
    onPick: (LocalTime) -> Unit,
) {
  var hour by remember(initial) { mutableIntStateOf(initial.hour) }
  var minute by remember(initial) { mutableIntStateOf(initial.minute) }
  LaunchedEffect(show) {
    if (show) {
      hour = initial.hour
      minute = initial.minute
    }
  }
  GlassDialog(
      show = show,
      title = title,
      summary = "上下滑动拨盘选择，松手自动对齐到整点刻度",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = onDismiss,
  ) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
          Caption(if (hour < 12) "上午 · 时" else "下午 · 时")
          TickWheel(
              hour,
              { hour = it },
              0..23,
              tag = "time.hour",
              wrapAround = true,
              label = { it.toString().padStart(2, '0') },
              itemHeight = 40.dp,
              visibleItemCount = 5,
          )
        }
        Text(":", style = MiuixTheme.textStyles.title1, color = palette.hint)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
          Caption("分")
          TickWheel(
              minute,
              { minute = it },
              0..59,
              tag = "time.minute",
              wrapAround = true,
              label = { it.toString().padStart(2, '0') },
              itemHeight = 40.dp,
              visibleItemCount = 5,
          )
        }
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassDialogButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).testTag("time.cancel"),
        ) {
          Text("取消", style = MiuixTheme.textStyles.button)
        }
        GlassDialogButton(
            onClick = { onPick(LocalTime.of(hour, minute)) },
            role = GlassDialogButtonRole.Primary,
            modifier = Modifier.weight(1f).testTag("time.confirm"),
        ) {
          Text("确定", style = MiuixTheme.textStyles.button)
        }
      }
    }
  }
}

@Composable
private fun Fold(title: String, summary: String, id: String, body: @Composable () -> Unit) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  Panel {
    Line(title, if (expanded) "收起" else summary, id) { expanded = !expanded }
    Reveal(expanded) { body() }
  }
}

private val eventSaver =
    Saver<Event, String>(
        save = { Json.encodeToString(it) },
        restore = { Json.decodeFromString<Event>(it) },
    )

@Composable
internal fun Editor(
    original: Event,
    creating: Boolean,
    prefs: Preferences,
    tab: Int,
    saving: Boolean,
    leave: () -> Unit,
    save: (Event) -> Unit,
) {
  var e by rememberSaveable(stateSaver = eventSaver) { mutableStateOf(original) }
  fun update(value: Event) {
    e = value
  }
  var discard by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var error by remember { mutableStateOf("") }
  val title = rememberTextFieldState(e.title)
  val notes = rememberTextFieldState(e.notes)
  var tags by rememberSaveable { mutableStateOf(e.tags.joinToString("，")) }
  var step by rememberSaveable { mutableStateOf(e.interval.toString()) }
  var mark by rememberSaveable { mutableStateOf(e.milestone?.toString().orEmpty()) }
  var previousOffsets by rememberSaveable { mutableStateOf(e.reminders.toIntArray()) }
  val latest by rememberUpdatedState(e)
  var importing by remember { mutableStateOf(false) }
  var photoError by remember { mutableStateOf(false) }
  val photo =
      rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null)
            scope.launch {
              importing = true
              photoError = false
              try {
                val key = withContext(Dispatchers.IO) { importPhoto(context, uri) }
                update(latest.copy(photo = key, solidColor = null))
              } catch (cancel: CancellationException) {
                throw cancel
              } catch (_: Exception) {
                photoError = true
              } finally {
                importing = false
              }
            }
      }
  fun changed() =
      e != original ||
          title.text.toString() != original.title ||
          notes.text.toString() != original.notes ||
          tags != original.tags.joinToString("，") ||
          step != original.interval.toString() ||
          mark != original.milestone?.toString().orEmpty()
  fun requestReturn() {
    if (saving) return
    if (importing || changed()) discard = true else leave()
  }
  // 在导航开始位移之前取得返回事件。后组合的日期和确认弹窗仍优先消费返回。
  PredictiveBackHandler(
      enabled = saving || importing || changed() || !prefs.predictive,
      onProgress = { events -> events.collect {} },
      onCommit = { if (discard) discard = false else requestReturn() },
      onCancel = {},
  )
  fun commit() {
    if (saving || importing) return
    try {
      val clean =
          e.copy(
              title = title.text.toString().trim(),
              notes = notes.text.toString(),
              tags = tags.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
              interval = if (e.repeat == Cycle.ONCE) 1 else step.toInt(),
              milestone = if (mark.isBlank() || e.unknownYear) null else mark.toInt(),
              exact = e.exact && e.reminders.isNotEmpty(),
              remindMilestone =
                  e.remindMilestone &&
                      mark.isNotBlank() &&
                      !e.unknownYear &&
                      e.reminders.isNotEmpty(),
          )
      clean.validate()
      save(clean)
    } catch (_: NumberFormatException) {
      error = "请检查间隔、里程碑和提醒天数，使用整数"
    } catch (ex: IllegalArgumentException) {
      error = ex.message ?: "请检查输入"
    }
  }
  LaunchedEffect(error) {
    if (error.isNotBlank())
        android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_LONG).show()
  }
  SecondaryPage(
      if (creating) "新建事项" else "编辑事项",
      prefs,
      tab,
      back = ::requestReturn,
      actions = {
        val label =
            when {
              importing -> "正在读取照片"
              saving -> "保存中"
              else -> "保存事项"
            }
        SaveAction(label, "save", !saving && !importing) {
          error = ""
          commit()
        }
      },
  ) {
    Panel {
      TextField(
          state = title,
          label = "${e.kind.label}名称",
          modifier = Modifier.fillMaxWidth().testTag("title"),
          lineLimits = TextFieldLineLimits.SingleLine,
          inputTransformation = InputTransformation.maxLengthReject(80),
      )
      PickDay(
          if (e.kind == Kind.PROGRESS) "开始日期" else "日期",
          e.start,
          e.lunar,
          lunarChange = { lunar ->
            if (lunar != e.lunar)
                update(
                    e.copy(
                        lunar = lunar,
                        zone = if (lunar) "Asia/Shanghai" else null,
                        lunarYearEnd = false,
                        onlyLeap = false,
                        skip = emptySet(),
                        shortRule =
                            if (lunar && e.shortRule == ShortRule.AFTER) ShortRule.LAST
                            else e.shortRule,
                    ),
                )
          },
      ) {
        update(e.copy(date = it.toString(), skip = emptySet()))
      }
      Hint(
          remember(e.lunar, e.date) {
            if (e.lunar) "对应公历 ${e.date}" else "农历 ${e.start.chinese().label}"
          },
      )
      if (e.kind == Kind.PROGRESS)
          PickDay("结束日期", LocalDate.parse(e.end), e.lunar) { update(e.copy(end = it.toString())) }
      if (e.kind == Kind.BIRTHDAY)
          Toggle("隐藏出生年份与年龄", e.unknownYear, "unknown") {
            update(
                e.copy(
                    unknownYear = it,
                    down = true,
                    repeat = Cycle.YEAR,
                    weekdays = emptySet(),
                    skip = emptySet(),
                ),
            )
          }
      if (e.kind != Kind.PROGRESS && !e.unknownYear)
          Options(listOf("正数", "倒数"), if (e.down) 1 else 0, "direction") {
            update(e.copy(down = it == 1))
          }
    }
    if (e.kind != Kind.PROGRESS)
        Fold("计数与重复", e.repeat.label, "repeat") {
          if (!e.unknownYear) {
            Toggle("从第 1 天算起", e.inclusive, "inclusive") { update(e.copy(inclusive = it)) }
            var milestoneOn by rememberSaveable { mutableStateOf(e.milestone != null) }
            Toggle("设置里程碑", milestoneOn, "milestoneToggle") { on ->
              milestoneOn = on
              if (!on) mark = ""
            }
            Reveal(milestoneOn) {
              Field("第几天（1–99999）", mark, "milestone") { mark = it.filter(Char::isDigit).take(5) }
            }
            CardMenu("重复方式", "cycle", Cycle.entries.map { it.label }, e.repeat.ordinal) {
              val cycle = Cycle.entries[it]
              if (cycle != e.repeat)
                  update(
                      e.copy(
                          repeat = cycle,
                          until = null,
                          skip = emptySet(),
                          weekdays = emptySet(),
                          lunarYearEnd = false,
                          onlyLeap = false,
                          shortRule = ShortRule.LAST,
                      ),
                  )
            }
          }
          if (e.repeat != Cycle.ONCE) {
            var intervalOn by rememberSaveable { mutableStateOf(false) }
            Line("重复间隔", "$step 天", "interval") { intervalOn = true }
            NumberWheelDialog(
                show = intervalOn,
                title = "重复间隔",
                initial = step.toIntOrNull() ?: 1,
                range = 1..999,
                suffix = "天",
                tag = "wheel.interval",
                onDismiss = { intervalOn = false },
            ) { picked ->
              intervalOn = false
              step = picked.toString()
              update(e.copy(interval = picked))
            }
            if (e.repeat == Cycle.WEEK) {
              Hint("每轮按周一开始，多选重复日")
              val daysOfWeek = e.weekdays.ifEmpty { setOf(e.start.dayOfWeek.value) }
              ChoiceGrid(7, 56) { index, cell ->
                val day = index + 1
                Choice("周${"一二三四五六日"[index]}", "weekday$day", day in daysOfWeek, palette, cell) {
                  val selection = if (day in daysOfWeek) daysOfWeek - day else daysOfWeek + day
                  if (selection.isNotEmpty())
                      update(e.copy(weekdays = selection, skip = emptySet()))
                }
              }
            }
            if (e.repeat == Cycle.YEAR && e.lunar) {
              Toggle("每年除夕（农历年末）", e.lunarYearEnd, "yearEnd") {
                update(e.copy(lunarYearEnd = it, onlyLeap = false, skip = emptySet()))
              }
            }
            if (!e.lunarYearEnd && (e.repeat == Cycle.YEAR || e.repeat == Cycle.MONTH)) {
              val rules =
                  if (e.lunar && e.repeat == Cycle.YEAR) ShortRule.entries.take(2)
                  else ShortRule.entries
              CardMenu(
                  "当月没有对应日期时",
                  "shortDay",
                  rules.map { it.label },
                  rules.indexOf(e.shortRule).coerceAtLeast(0),
              ) {
                update(e.copy(shortRule = rules[it]))
              }
              if (e.lunar && e.repeat == Cycle.YEAR && e.start.chinese().month < 0)
                  Toggle("仅在同名闰月庆祝", e.onlyLeap, "onlyLeap") { update(e.copy(onlyLeap = it)) }
            }
            Toggle("指定截止日", e.until != null, "until") {
              update(e.copy(until = if (it) e.start.plusYears(1).toString() else null))
            }
            e.until?.let {
              PickDay("截止日", LocalDate.parse(it), false) { day ->
                update(e.copy(until = day.toString()))
              }
            }
            val schedule = e
            val upcoming by
                produceState("计算中…", schedule) {
                  value =
                      withContext(Dispatchers.Default) {
                        schedule.upcoming(schedule.today()).joinToString().ifEmpty { "范围内无日期" }
                      }
                }
            Hint("下三次 · $upcoming")
          }
          Toggle("精确到时分", e.time != null, "timed") {
            update(e.copy(time = if (it) "09:00" else null))
          }
          e.time?.let { TimeLine("目标时间", it) { t -> update(e.copy(time = t)) } }
        }
    Fold(
        "提醒与时区",
        if (e.reminders.isEmpty()) "关闭" else "${e.reminders.size} 次 · ${e.remindTime}",
        "reminders",
    ) {
      if (e.zone != null && e.zone != "Asia/Shanghai") Hint("当前时区 · ${e.zone}")
      Toggle("按北京时间计算", e.zone == "Asia/Shanghai", "zone") {
        update(e.copy(zone = if (it) "Asia/Shanghai" else null))
      }
      ReminderPermissions(
          e.reminders.isNotEmpty(),
          e.exact,
          toggle = { enabled ->
            if (!enabled) previousOffsets = e.reminders.toIntArray()
            update(
                e.copy(
                    reminders =
                        if (enabled) previousOffsets.toSet().ifEmpty { setOf(0) } else emptySet(),
                ),
            )
          },
          precise = { update(e.copy(exact = it)) },
      )
      if (e.reminders.isNotEmpty()) {
        if (e.kind == Kind.PROGRESS) Hint("以结束日为基准提醒")
        ReminderDates(e.reminders) { update(e.copy(reminders = it)) }
        TimeLine("提醒时间", e.remindTime) { update(e.copy(remindTime = it)) }
        if (!e.unknownYear && mark.toIntOrNull() in 1..99999) {
          Toggle("里程碑也按相同时间提醒", e.remindMilestone, "markNotify") {
            update(e.copy(remindMilestone = it))
          }
        }
      }
    }
    Fold("标签与备注", "可选", "notesGroup") {
      Field("标签，用逗号分隔", tags, "tags") { tags = it }
      TextField(
          state = notes,
          label = "备注",
          modifier = Modifier.fillMaxWidth().testTag("notes"),
          lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
          inputTransformation = InputTransformation.maxLengthReject(4000),
      )
      Toggle("置顶显示", e.pinned, "pinned") { update(e.copy(pinned = it)) }
    }
    Fold("卡片与桌面", e.layout.label, "background") {
      val snapshot = remember(e) { runCatching { e.summary(e.today()) }.getOrNull() }
      Hero(
          e.copy(title = title.text.toString()),
          snapshot?.main ?: "日期待确认",
          snapshot?.other ?: e.kind.label,
          prefs.mono,
      )
      CardMenu("文字排版", "layout", CardLayout.entries.map { it.label }, e.layout.ordinal) {
        update(e.copy(layout = CardLayout.entries[it]))
      }
      val background =
          when {
            e.photo != null -> 2
            e.solidColor != null -> 1
            else -> 0
          }
      Reveal(importing || photoError) { Hint(if (importing) "正在读取照片…" else "照片读取失败，请重新选择。") }
      if (!importing)
          CardMenu("背景类型", "paper", listOf("内置插画", "纯色", "相册照片"), background) {
            photoError = false
            when (it) {
              2 -> photo.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
              1 -> update(e.copy(photo = null, solidColor = e.solidColor ?: 0xffffe5d6.toInt()))
              else -> update(e.copy(photo = null, solidColor = null))
            }
          }
      if (!importing)
          e.solidColor?.let { color ->
            TintPicker("卡片颜色", color) { update(e.copy(solidColor = it)) }
          }
      if (!importing && background == 0) ArtworkPicker(e) { update(e.copy(art = it)) }
      if (!importing && background == 2)
          Line("更换照片", "打开相册", "pickPhoto") {
            photoError = false
            photo.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
          }
      Caption("排版和背景同步到概览、分享图片与关联小部件。")
    }
    Reveal(error.isNotBlank()) { Hint(error) }
    GlassDialog(
        show = discard,
        title = "放弃未保存的更改？",
        onDismissRequest = { discard = false },
        backdrop = LocalGlassContentBackdrop.current,
    ) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassDialogButton(
            onClick = { discard = false },
            modifier = Modifier.weight(1f).testTag("resume"),
        ) {
          Text("继续编辑", style = MiuixTheme.textStyles.button)
        }
        GlassDialogButton(
            onClick = {
              discard = false
              leave()
            },
            role = GlassDialogButtonRole.Destructive,
            modifier = Modifier.weight(1f).testTag("discard"),
        ) {
          Text("放弃", style = MiuixTheme.textStyles.button)
        }
      }
    }
  }
}

@Composable
internal fun NumberWheelDialog(
    show: Boolean,
    title: String,
    initial: Int,
    range: IntRange,
    suffix: String,
    tag: String,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
  var value by remember { mutableIntStateOf(initial.coerceIn(range)) }
  LaunchedEffect(show) { if (show) value = initial.coerceIn(range) }
  GlassDialog(
      show = show,
      title = title,
      summary = "上下滑动拨盘选择，数字自动吸附对齐",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = onDismiss,
  ) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      TickWheel(
          value,
          { value = it },
          range,
          tag = tag,
          label = { "$it $suffix" },
          itemHeight = 42.dp,
          visibleItemCount = 5,
      )
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassDialogButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).testTag("wheel.cancel"),
        ) {
          Text("取消", style = MiuixTheme.textStyles.button)
        }
        GlassDialogButton(
            onClick = { onPick(value) },
            role = GlassDialogButtonRole.Primary,
            modifier = Modifier.weight(1f).testTag("wheel.confirm"),
        ) {
          Text("确定", style = MiuixTheme.textStyles.button)
        }
      }
    }
  }
}

@Composable
fun Calculator() {
  var a by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
  var b by rememberSaveable { mutableStateOf(LocalDate.now().plusDays(100).toString()) }
  var n by rememberSaveable { mutableStateOf("100") }
  var include by rememberSaveable { mutableStateOf(false) }
  var mode by rememberSaveable { mutableIntStateOf(0) }
  val start = LocalDate.parse(a)
  val end = LocalDate.parse(b)
  Options(listOf("计算间隔", "推算日期"), mode, "calc.mode") { mode = it }
  Panel {
    PickDay("起点", start, false) { a = it.toString() }
    Reveal(mode == 0) { PickDay("终点", end, false) { b = it.toString() } }
    Reveal(mode == 1) {
      Field("推算天数", n, "offset") { n = it.take(6) }
      Caption("负数向前推算，正数向后推算。例如 -7 表示往前数 7 天。")
    }
    Toggle("包含起始日", include, "include") { include = it }
  }
  Panel {
    if (mode == 0) {
      Caption("$start 至 $end")
      Heading("相隔 ${start.distanceTo(end, include)} 天")
    } else {
      val days = n.toLongOrNull()
      if (days == null) Hint("请输入整数天数，例如 -7 或 100")
      else {
        Caption("从 $start 推算")
        Heading(start.shiftDays(days, include).toString(), Modifier.testTag("calc.result"))
      }
    }
  }
}
