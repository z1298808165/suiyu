package com.suiyu

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.suiyu.design.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

val LocalPalette = staticCompositionLocalOf<Palette> { error("需要岁予主题") }
val palette: Palette
  @Composable get() = LocalPalette.current
val panelShape = RoundedCornerShape(24.dp)

@Composable fun AdaptivePageShape(): RoundedCornerShape = RoundedCornerShape(AdaptiveCorner())

/** 统一使用 MIUIX 原生 Card 与默认配色（surfaceContainer），不自定义玻璃材质或叠加遮罩。 */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  MiuixCard(PanelCorner(), modifier, content)
}

/** 全项目统一图标尺寸：常规操作 24dp，仅页面主视觉图标按父子层级放大。 */
val AppIconSize = 24.dp
val HeroIconSize = 48.dp

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, style = sectionTextStyle().semi(), color = palette.text)

@Composable
fun SubHeading(
    text: String,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = palette.text,
) = Text(text, modifier = modifier, style = cardTextStyle().semi(), color = color)

@Composable
fun Body(
    text: String,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = palette.text,
) = Text(text, modifier = modifier, style = bodyTextStyle(), color = color)

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, style = metaTextStyle(), color = palette.hint)

@Composable
fun Caption(
    text: String,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = palette.hint,
) = Text(text, modifier = modifier, style = captionTextStyle(), color = color)

@Composable
fun QuietState(icon: VariableSymbol, title: String, detail: String) {
  Panel {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Symbol(icon, null, Modifier.size(32.dp), tint = palette.accent)
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SubHeading(title)
        Hint(detail)
      }
    }
  }
}

@Composable
fun Reveal(visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
  AnimatedVisibility(
      visible,
      enter = expandVertically(tween(220)) + fadeIn(tween(160)),
      exit = shrinkVertically(tween(180)) + fadeOut(tween(120)),
  ) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
  }
}

@Composable
fun MenuPanel(content: @Composable ColumnScope.() -> Unit) {
  Card(modifier = Modifier.fillMaxWidth(), cornerRadius = PanelCorner(), content = content)
}

@Composable
fun Action(
    title: String,
    id: String,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
  Button(
      onClick = feedback(onClick),
      enabled = enabled,
      modifier = modifier.testTag(id),
      minHeight = 48.dp,
      colors = if (primary) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(),
  ) {
    Text(title, style = MiuixTheme.textStyles.button)
  }
}

/** 紧凑的次级按钮，用于“测试连接”等表单内联操作。 */
@Composable
fun MiniAction(
    title: String,
    id: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    onClick: () -> Unit,
) {
  TextButton(
      text = title,
      onClick = feedback(onClick),
      enabled = enabled,
      modifier = modifier.testTag(id).heightIn(min = 40.dp),
      minHeight = 40.dp,
      minWidth = 0.dp,
      cornerRadius = 14.dp,
      colors =
          if (primary) ButtonDefaults.textButtonColorsPrimary()
          else ButtonDefaults.textButtonColors(),
      insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
  )
}

@Composable
fun IconAction(
    icon: VariableSymbol,
    title: String,
    id: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
  IconButton(
      onClick = feedback(onClick),
      enabled = enabled,
      modifier = Modifier.testTag(id),
      minHeight = 48.dp,
      minWidth = 48.dp,
  ) {
    Symbol(
        icon,
        contentDescription = title,
        modifier = Modifier.size(AppIconSize),
        tint = if (enabled) palette.text else palette.hint.copy(alpha = .4f),
    )
  }
}

private fun rowIcon(id: String): VariableSymbol? =
    when (id) {
      "appearance" -> MiuixIcons.Symbol.Theme
      "widgets",
      "pinWidget" -> MiuixIcons.Symbol.Widget
      "calculator" -> MiuixIcons.Symbol.Calculator
      "focus" -> MiuixIcons.Symbol.Timer
      "archive",
      "archiveEvent" -> MiuixIcons.Symbol.Folder
      "trash",
      "delete" -> MiuixIcons.Symbol.Delete
      "backup",
      "restore" -> MiuixIcons.Symbol.BackupData
      "about",
      "license" -> MiuixIcons.Symbol.Info
      "replay" -> MiuixIcons.Symbol.Refresh
      "pin" -> MiuixIcons.Symbol.Pin
      "unpin" -> MiuixIcons.Symbol.Unpin
      "share" -> MiuixIcons.Symbol.Share
      "private" -> MiuixIcons.Symbol.Privacy
      "template0" -> MiuixIcons.Symbol.Favorites
      "template1",
      "calendar.insert" -> MiuixIcons.Symbol.Date
      "template2",
      "reminders" -> MiuixIcons.Symbol.Alarm
      "template3" -> MiuixIcons.Symbol.TimeLapse
      "create" -> MiuixIcons.Symbol.Add
      else -> null
    }

@Composable
fun Line(
    title: String,
    value: String,
    id: String,
    fullRow: Boolean = false,
    enabled: Boolean = true,
    click: () -> Unit,
) {
  val icon = rowIcon(id)
  val shape = if (fullRow) Modifier else Modifier.clip(RoundedCornerShape(12.dp))
  ArrowPreference(
      title = title,
      enabled = enabled,
      onClick = feedback(click),
      modifier = Modifier.testTag(id).heightIn(min = 48.dp).then(shape),
      insideMargin = if (fullRow) PaddingValues(16.dp) else PaddingValues(vertical = 12.dp),
      summary = value.takeIf { it.length > 12 },
      startAction =
          icon?.let { { Symbol(it, null, Modifier.size(AppIconSize), tint = palette.accent) } },
      endActions = { if (value.length <= 12) Hint(value) },
  )
}

@Composable
internal fun SaveAction(label: String, id: String, enabled: Boolean, save: () -> Unit) {
  if (enabled) HeaderAction(MiuixIcons.Symbol.Save, label, id, save)
  else IconAction(MiuixIcons.Symbol.Save, label, id, enabled = false) {}
}

@Composable
fun Toggle(title: String, value: Boolean, id: String, toggle: (Boolean) -> Unit) {
  val icon = rowIcon(id)
  SwitchPreference(
      checked = value,
      onCheckedChange = toggle,
      title = title,
      modifier = Modifier.testTag(id).clip(RoundedCornerShape(12.dp)),
      startAction =
          icon?.let { { Symbol(it, null, Modifier.size(AppIconSize), tint = palette.accent) } },
      insideMargin = PaddingValues(vertical = 12.dp),
  )
}

@Composable
fun Options(labels: List<String>, index: Int, id: String, change: (Int) -> Unit) {
  ChoiceGrid(labels.size, (labels.maxOfOrNull { it.length } ?: 1) * 14 + 20) { i, cell ->
    Choice(labels[i], "$id$i", index == i, palette, cell) { change(i) }
  }
}

// 每行使用同一列宽，末行留空位，避免最后一个选项被单独拉满。
@Composable
internal fun ChoiceGrid(count: Int, minWidth: Int, content: @Composable (Int, Modifier) -> Unit) {
  if (count == 0) return
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    val capacity = ((maxWidth.value + 8) / (minWidth * scale + 8)).toInt().coerceIn(1, 4)
    val rows = (count + capacity - 1) / capacity
    val columns = (count + rows - 1) / rows
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      repeat(rows) { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          repeat(columns) { column ->
            val index = row * columns + column
            val cell = Modifier.weight(1f)
            if (index < count) content(index, cell) else Spacer(cell)
          }
        }
      }
    }
  }
}

@Composable
fun SearchField(
    value: String,
    id: String,
    modifier: Modifier = Modifier,
    update: (String) -> Unit,
) {
  val focus = androidx.compose.ui.platform.LocalFocusManager.current
  InputField(
      query = value,
      onQueryChange = update,
      expanded = true,
      onExpandedChange = {},
      onSearch = { focus.clearFocus() },
      label = "搜索标题、标签或备注",
      modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(id),
      leadingIcon = {
        Symbol(
            MiuixIcons.Symbol.Search,
            "搜索标题、标签或备注",
            Modifier.padding(start = 16.dp, end = 8.dp).size(20.dp),
            tint = palette.hint,
        )
      },
      trailingIcon = {
        AnimatedVisibility(visible = value.isNotEmpty()) {
          SearchClearButton(
              onClick = { update("") },
              modifier = Modifier.padding(end = 12.dp).testTag("$id.clear"),
              contentDescription = "清除搜索内容",
          )
        }
      },
  )
}

@Composable
fun Field(
    caption: String,
    value: String,
    id: String,
    secret: Boolean = false,
    multi: Boolean = false,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    update: (String) -> Unit,
) {
  // 编辑缓冲保留光标与输入法合成区，程序加载配置时才替换内容。密码不参与 SavedState。
  val state = remember(id) { TextFieldState(value) }
  val latest by rememberUpdatedState(update)
  val model by rememberUpdatedState(value)
  LaunchedEffect(value) {
    if (state.text.toString() != value) state.setTextAndPlaceCursorAtEnd(value)
  }
  LaunchedEffect(state) {
    snapshotFlow { state.text.toString() }.collect { if (it != model) latest(it) }
  }
  if (secret) {
    Hint(caption)
    val box =
        Modifier.heightIn(min = 48.dp)
            .testTag(id)
            .background(MiuixTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    if (trailing == null) {
      BasicSecureTextField(
          state = state,
          modifier = modifier.fillMaxWidth().then(box),
          textStyle = MiuixTheme.textStyles.main.copy(color = palette.text),
          cursorBrush = SolidColor(palette.accent),
      )
    } else
        Row(
            Modifier.fillMaxWidth().then(modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          BasicSecureTextField(
              state = state,
              modifier = Modifier.weight(1f).then(box),
              textStyle = MiuixTheme.textStyles.main.copy(color = palette.text),
              cursorBrush = SolidColor(palette.accent),
          )
          trailing()
        }
  } else
      TextField(
          state = state,
          label = caption,
          modifier = modifier.fillMaxWidth().testTag(id),
          lineLimits =
              if (multi) TextFieldLineLimits.MultiLine(maxHeightInLines = 6)
              else TextFieldLineLimits.SingleLine,
      )
}
