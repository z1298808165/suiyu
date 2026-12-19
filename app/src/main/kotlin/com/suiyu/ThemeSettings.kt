package com.suiyu

import android.app.Activity
import androidx.compose.foundation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import com.suiyu.design.*
import com.suiyu.domain.*
import com.suiyu.domain.Event
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.preference.*
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.*

private val accents =
    linkedMapOf(
        "岁予" to 0xFFF27F83.toInt(),
        "湖青" to 0xff157c79.toInt(),
        "海蓝" to 0xff3777d5.toInt(),
        "丁香" to 0xff895dc6.toInt(),
        "玫瑰" to 0xffb84c75.toInt(),
        "日落" to 0xffdc7436.toInt(),
        "松绿" to 0xff3a854d.toInt(),
        "跟随系统" to 0,
    )
private val styles =
    mapOf(
        "System" to "跟随系统",
        "TonalSpot" to "均衡",
        "Neutral" to "柔和",
        "Vibrant" to "鲜艳",
        "Expressive" to "表现力",
        "Rainbow" to "彩虹",
        "FruitSalad" to "果色",
        "Monochrome" to "单色",
        "Fidelity" to "忠实",
        "Content" to "内容",
        "Cmf" to "CMF",
    )
private val margins = PaddingValues(vertical = 12.dp)

@Composable
private fun Leading(icon: VariableSymbol) {
  Symbol(icon, null, Modifier.padding(end = 12.dp).size(AppIconSize), tint = palette.ink)
}

@Composable
private fun Select(
    title: String,
    id: String,
    icon: VariableSymbol,
    items: List<String>,
    index: Int,
    set: (Int) -> Unit,
) {
  GlassDropdownPreference(
      title = title,
      startAction = { Leading(icon) },
      items = items,
      selectedIndex = index.coerceIn(items.indices),
      backdrop = LocalGlassContentBackdrop.current,
      modifier = Modifier.testTag(id),
      enabled = items.size > 1,
      insideMargin = margins,
      onSelectedIndexChange = set,
  )
}

@Composable
private fun Flag(
    title: String,
    id: String,
    icon: VariableSymbol,
    checked: Boolean,
    set: (Boolean) -> Unit,
) {
  SwitchPreference(
      title = title,
      startAction = { Leading(icon) },
      checked = checked,
      onCheckedChange = set,
      modifier = Modifier.testTag(id),
      insideMargin = margins,
  )
}

@Composable
fun AppearancePanel(p: Preferences, journal: Journal, events: List<Event>, now: java.time.Instant) {
  val today = now.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
  fun save(pref: Preferences) = journal.change { settings(pref) }
  val active = remember(events) { events.filter { it.state == com.suiyu.domain.State.ACTIVE } }
  val week by
      produceState<WeekOverview?>(null, active, today) {
        value = withContext(Dispatchers.Default) { weekOverview(today, active) }
      }
  val previews by
      produceState<List<Event>>(emptyList(), active, now, p.manual) {
        value =
            withContext(Dispatchers.Default) {
              overviewItems(active, p.manual, now).take(2).map { it.event }
            }
      }
  ThemePreview(p, active.size, week, previews)
  Hint("主题模式")
  val modes = Appearance.entries
  val current = Appearance.valueOf(p.appearance)
  val reveal = LocalThemeReveal.current
  val window = (LocalContext.current as? Activity)?.window
  val systemDark = isSystemInDarkTheme()
  val fallbackPage = palette.page
  fun Appearance.isDark() =
      when (this) {
        Appearance.AUTO -> systemDark
        Appearance.LIGHT -> false
        Appearance.DARK -> true
      }
  fun applyAppearance(next: Appearance) {
    val apply = { save(p.copy(appearance = next.name)) }
    // 只在“实际明暗”变化时播揭示过渡；跟随系统(浅) → 浅色 这类外观没变的不播，避免突兀。
    if (reveal != null && window != null && next.isDark() != current.isDark()) {
      reveal.capture(window, fallbackPage) {
        reveal.requestId++
        apply()
      }
    } else apply()
  }
  val colors = MiuixTheme.colorScheme
  TabRowWithContour(
      tabs = modes.map { it.title },
      selectedTabIndex = current.ordinal,
      onTabSelected = { index ->
        val next = modes[index]
        if (next != current) applyAppearance(next)
      },
      modifier =
          Modifier.fillMaxWidth().testTag("theme.mode").semantics {
            stateDescription = current.title
          },
      colors =
          TabRowDefaults.tabRowColors(
              backgroundColor = colors.surfaceContainer,
              contentColor = colors.onSurfaceContainer,
              selectedBackgroundColor =
                  if (palette.dark) colors.surfaceContainerHighest else colors.surface,
              selectedContentColor = palette.ink,
          ),
      minWidth = 76.dp,
      maxWidth = 400.dp,
      height = 48.dp,
      cornerRadius = 14.dp,
      itemSpacing = 4.dp,
  )
  Panel {
    Flag("动态取色", "dynamic", MiuixIcons.Symbol.Refresh, p.dynamic) { save(p.copy(dynamic = it)) }
    Reveal(p.dynamic) {
      Select(
          "强调色",
          "accent",
          MiuixIcons.Symbol.Stylus,
          accents.keys.toList(),
          accents.values.indexOf(p.accent),
      ) {
        val color = accents.values.elementAt(it)
        save(
            p.copy(
                accent = color,
                style = if (color != 0 && p.style == "System") "TonalSpot" else p.style,
            ),
        )
      }
      val allowed =
          listOf("System").filter { p.accent == 0 } + ThemePaletteStyle.entries.map { it.name }
      Select(
          "色彩风格",
          "style",
          MiuixIcons.Symbol.Tags,
          allowed.map { styles[it] ?: it },
          allowed.indexOf(p.style),
      ) {
        save(p.copy(style = allowed[it]))
      }
      val specs =
          when (p.style) {
            "System" -> listOf("跟随系统")
            "Cmf" -> listOf("2026 · 自动")
            in modernStyles -> listOf("2021", "2025")
            else -> listOf("2021")
          }
      Select(
          "色彩标准",
          "spec",
          MiuixIcons.Symbol.Cycle,
          specs,
          if (p.spec2025 && specs.size > 1) 1 else 0,
      ) {
        save(p.copy(spec2025 = it == 1))
      }
    }
  }
  Hint("布局与显示")
  Panel {
    PageScale(p.scale) { save(p.copy(scale = it)) }
    Flag("模糊效果", "glass", MiuixIcons.Symbol.PaperTexture, p.glass) { save(p.copy(glass = it)) }
    Reveal(p.glass) {
      Select(
          "顶栏样式",
          "topStyle",
          MiuixIcons.Symbol.TopNavigation,
          listOf("模糊", "渐进模糊"),
          if (p.progressive) 1 else 0,
      ) {
        save(p.copy(progressive = it == 1))
      }
    }
    Select(
        "底栏样式",
        "dockStyle",
        MiuixIcons.Symbol.PadDevice,
        Dock.entries.map { it.label },
        p.dock.ordinal,
    ) {
      save(p.copy(dock = Dock.entries[it]))
    }
    Flag("紧凑列表", "compact", MiuixIcons.Symbol.CollapseList, p.compact) {
      save(p.copy(compact = it))
    }
    Flag("等宽数字", "mono", MiuixIcons.Symbol.DigitalStatistics, p.mono) { save(p.copy(mono = it)) }
  }
  Hint("手势")
  Panel {
    Flag("预测性返回手势", "predictive", MiuixIcons.Symbol.ChevronBackward, p.predictive) {
      save(p.copy(predictive = it))
    }
    Flag("横移返回手势", "swipeBack", MiuixIcons.Symbol.SwapSmallWindows, p.swipeBack) {
      save(p.copy(swipeBack = it))
    }
    Flag("页面切换手势", "swipeTabs", MiuixIcons.Symbol.MultiScreen, p.swipeTabs) {
      save(p.copy(swipeTabs = it))
    }
  }
  Reveal(p.swipeTabs || p.swipeBack) {
    if (p.swipeTabs) Caption("在概览与日历之间左右滑动切换，日历网格内滑动可翻月。")
    if (p.swipeBack) Caption("多数二级页面可右滑返回。编辑中请使用系统返回或左上角箭头。")
  }
}

private val anchors = listOf(.8f, .9f, 1f, 1.1f)

@Composable
private fun PageScale(percent: Int, commit: (Int) -> Unit) {
  var draft by remember(percent) { mutableFloatStateOf(percent.coerceIn(80, 110) / 100f) }
  var editing by remember { mutableStateOf(false) }
  val input = rememberTextFieldState()
  val shown = (draft * 100).roundToInt()
  BasicComponent(
      title = "界面缩放",
      startAction = { Leading(MiuixIcons.Symbol.FitToScreen) },
      insideMargin = PaddingValues(vertical = 6.dp),
      endActions = {
        Box(
            Modifier.sizeIn(minWidth = 58.dp, minHeight = 48.dp)
                .testTag("scale.value")
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    onClickLabel = "输入缩放百分比",
                    onClick =
                        feedback {
                          input.setTextAndPlaceCursorAtEnd(shown.toString())
                          editing = true
                        },
                ),
            contentAlignment = Alignment.Center,
        ) {
          Text("$shown%", color = palette.ink, style = MiuixTheme.textStyles.subtitle)
        }
      },
      bottomAction = {
        Column {
          Slider(
              value = draft,
              onValueChange = { draft = it },
              valueRange = .8f..1.1f,
              steps = 0,
              onValueChangeFinished = { commit((draft * 100).roundToInt().coerceIn(80, 110)) },
              keyPoints = anchors,
              showKeyPoints = true,
              magnetThreshold = .01f,
              hapticEffect = SliderDefaults.SliderHapticEffect.Step,
              modifier = Modifier.fillMaxWidth().testTag("scale.slider"),
          )
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            anchors.forEach {
              Text(
                  "${(it * 100).roundToInt()}%",
                  style = MiuixTheme.textStyles.footnote1,
                  color = palette.hint,
              )
            }
          }
        }
      },
  )
  GlassDialog(
      show = editing,
      title = "界面缩放",
      summary = "输入 80 至 110 之间的整数百分比",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { editing = false },
  ) {
    Column(Modifier.imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      TextField(
          state = input,
          modifier = Modifier.testTag("scale.input"),
          label = "百分比",
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          lineLimits = TextFieldLineLimits.SingleLine,
      )
      val parsed = input.text.toString().toIntOrNull()
      if (parsed == null || parsed !in 80..110) Hint("请填写 80–110 的整数")
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassDialogButton(onClick = { editing = false }, modifier = Modifier.weight(1f)) {
          Text("取消", style = MiuixTheme.textStyles.button)
        }
        GlassDialogButton(
            onClick = { input.setTextAndPlaceCursorAtEnd("100") },
            modifier = Modifier.weight(1f).testTag("scale.reset"),
        ) {
          Text("重置", style = MiuixTheme.textStyles.button)
        }
        GlassDialogButton(
            onClick = {
              if (parsed != null && parsed in 80..110) {
                commit(parsed)
                editing = false
              }
            },
            enabled = parsed != null && parsed in 80..110,
            role = GlassDialogButtonRole.Primary,
            modifier = Modifier.weight(1f).testTag("scale.save"),
        ) {
          Text("保存", style = MiuixTheme.textStyles.button)
        }
      }
    }
  }
}

@Composable
private fun ThemePreview(p: Preferences, count: Int, week: WeekOverview?, previews: List<Event>) {
  val window = LocalWindowInfo.current.containerSize
  val aspect = (window.width.toFloat() / window.height.coerceAtLeast(1)).coerceIn(.46f, .67f)
  val colors = MiuixTheme.colorScheme
  val primary = colors.primary
  val onPrimary = colors.onPrimary
  val ink = colors.onSurface
  val surface = palette.page
  val paper = colors.surfaceContainer
  val card = palette.card
  val tint = palette.tint
  val scene = palette
  val headerAction = headerSearch(p.dock.name)
  val border = ink.copy(alpha = .12f)
  val radius = RoundedCornerShape(24.dp)
  Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Canvas(
        Modifier.widthIn(max = 154.dp)
            .heightIn(max = 280.dp)
            .aspectRatio(aspect)
            .clip(radius)
            .background(surface)
            .border(1.dp, border, radius)
            .testTag("theme.preview")
            .semantics {
              contentDescription = "概览配色预览，七日历，$count 个事项，${p.dock.label}，缩放 ${p.scale}%"
            },
    ) {
      val w = size.width
      val h = size.height
      fun block(
          x: Float,
          y: Float,
          width: Float,
          height: Float,
          color: Color,
          round: Float = .07f,
      ) {
        val r = minOf(w * round, h * height / 2)
        drawRoundRect(color, Offset(w * x, h * y), Size(w * width, h * height), CornerRadius(r))
      }
      fun dot(x: Float, y: Float, color: Color, r: Float = .029f) =
          drawCircle(color, w * r, Offset(w * x, h * y))

      drawRect(surface)
      val scale = p.scale.coerceIn(80, 110) / 100f
      block(.07f, .104f, .25f * scale, .034f, ink.copy(alpha = .82f))
      block(.06f, .17f, .88f, .32f, card, .065f)
      val outline =
          Path().apply {
            addRoundRect(RoundRect(.06f * w, .17f * h, .94f * w, .49f * h, CornerRadius(w * .065f)))
          }
      clipPath(outline) { inset(.06f * w, .17f * h, .06f * w, .65f * h) { drawLakeside(scene) } }
      block(.115f, .205f, .36f * scale, .032f, ink.copy(alpha = .82f))
      block(.115f, .255f, .42f, .014f, ink.copy(alpha = .50f))
      block(.115f, .29f, .32f, .014f, ink.copy(alpha = .38f))
      block(.06f, .35f, .88f, .14f, card, .06f)
      block(.115f, .37f, .30f, .015f, ink.copy(alpha = .55f))
      repeat(7) { i ->
        val center = .155f + .115f * i
        if (i == 0) block(center - .045f, .402f, .09f, .067f, primary)
        val mark = if (i == 0) onPrimary else ink.copy(alpha = .54f)
        dot(center, .42f, mark, .009f)
        dot(center, .445f, mark, .017f)
        val marks = week?.counts?.get(i)?.coerceAtMost(3) ?: 0
        repeat(marks) { k ->
          dot(
              center + (k - (marks - 1) / 2f) * .016f,
              .46f,
              if (i == 0) onPrimary else primary,
              .006f,
          )
        }
      }
      if (count == 0) {
        block(.06f, .51f, .88f, .145f, card, .065f)
        dot(.17f, .58f, primary, .04f)
        block(.27f, .55f, .40f * scale, .024f, ink.copy(alpha = .66f))
        block(.27f, .60f, .55f, .017f, ink.copy(alpha = .35f))
      } else {
        block(.07f, .516f, .29f, .019f, ink.copy(alpha = .74f))
        if (count > 1) dot(.86f, .527f, ink.copy(alpha = .35f), .026f)
        val height = if (p.compact) .102f else .13f
        previews.forEachIndexed { i, event ->
          val top = .556f + i * (height + .018f)
          val bottom = top + height
          val clip =
              Path().apply {
                addRoundRect(
                    RoundRect(.06f * w, top * h, .94f * w, bottom * h, CornerRadius(w * .05f)),
                )
              }
          val foreground =
              when {
                event.photo != null -> scene.ink
                event.lightText() -> Color.White
                else -> Color.Black
              }
          clipPath(clip) {
            inset(.06f * w, top * h, .06f * w, (1f - bottom) * h) {
              drawRect(if (event.photo == null) event.cardPaper() else tint)
              if (event.photo == null && event.solidColor == null) {
                motif(event.art)
                drawRect((if (event.lightText()) Color.Black else Color.White).copy(alpha = .4f))
              }
            }
          }
          val split = event.layout == CardLayout.SPLIT || event.layout == CardLayout.REVERSE
          val nameX =
              when (event.layout) {
                CardLayout.REVERSE,
                CardLayout.CORNER -> .53f
                CardLayout.CENTER,
                CardLayout.POSTER -> .32f
                else -> .11f
              }
          val valueX =
              when (event.layout) {
                CardLayout.SPLIT,
                CardLayout.CORNER -> .69f
                CardLayout.CENTER,
                CardLayout.POSTER -> .415f
                else -> .11f
              }
          val poster = event.layout == CardLayout.POSTER
          block(
              nameX,
              top + (if (poster) .044f else .014f),
              .36f,
              .015f,
              foreground.copy(alpha = .72f),
          )
          block(
              valueX,
              top + (if (poster || split) .015f else .036f),
              .17f,
              .024f,
              foreground.copy(alpha = .84f),
          )
          if (!p.compact && split)
              block(nameX, top + .043f, .22f, .012f, foreground.copy(alpha = .44f))
          block(.10f, bottom - .038f, .8f, .029f, card.copy(alpha = .54f))
          repeat(6) { k ->
            block(.135f + k * .13f, bottom - .03f, .075f, .012f, ink.copy(alpha = .64f))
          }
        }
      }

      val left = if (headerAction) 0f else .05f
      val slot = if (headerAction) .5f else .355f
      val y = if (headerAction) .94f else .91f
      val half = if (headerAction) .06f else .076f * w / h
      val bar =
          if (p.dock == Dock.GLASS && p.glass)
              androidx.compose.ui.graphics.lerp(paper, primary, .08f)
          else paper
      block(left, y - half, slot * 2, half * 2, bar, if (headerAction) 0f else .12f)
      if (!headerAction)
          block(left + .012f, y - half * .87f, slot - .024f, half * 1.74f, tint, .12f)
      repeat(2) {
        dot(left + (it + .5f) * slot, y, if (it == 0) primary else ink.copy(alpha = .48f))
      }
      dot(.88f, .055f, paper, .055f)
      dot(.88f, .055f, ink, .024f)
      val searchX = if (headerAction) .74f else .88f
      val searchY = if (headerAction) .055f else y
      dot(searchX, searchY, bar, if (headerAction) .055f else .076f)
      dot(searchX, searchY, ink, .022f)
      val addY = y - half - .12f * w / h
      dot(.88f, addY, primary, .078f)
      dot(.88f, addY, onPrimary, .022f)
    }
  }
}
