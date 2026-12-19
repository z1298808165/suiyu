package com.suiyu.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

val modernStyles = setOf("TonalSpot", "Neutral", "Vibrant", "Expressive")

/** 岁予品牌色：暖珊瑚粉与奶油白。应用图标、闪屏和默认主题共用这组色值。 */
internal val BrandCoral = Color(0xFFF27F83)
internal val BrandCream = Color(0xFFFFF9F5)

/** 珊瑚粉底上的深暖墨色（对比度约 6.3:1），用于 FAB、主按钮等内容。 */
internal val BrandInk = Color(0xFF3D1114)

/** 浅色页面上的珊瑚强调文字/图标；奶油白底上保持 4.5:1 以上。 */
internal val BrandAccentLight = Color(0xFFB3454E)
internal val BrandAccentDark = Color(0xFFFFB4B6)

/** 品牌浅色页面：奶油白里带一点珊瑚暖意，让纯白卡片保持可辨的明度差。 */
internal val BrandPageLight = lerp(BrandCream, BrandCoral, 0.05f)

/** 品牌主题中把基础容器色提亮到与页面至少有一档可辨的明度差。 动态取色模式不走这里：直接沿用取色方案的 surface / surfaceContainer 层级，保留动态色相。 */
internal fun distinctCardColor(page: Color, base: Color, dark: Boolean): Color {
  val gap = if (dark) 0.045f else 0.075f
  if (base.luminance() - page.luminance() >= gap) return base
  val direction = if (dark) Color.White else Color.White
  var t = 0.04f
  var card = base
  while (t <= 1f && card.luminance() - page.luminance() < gap) {
    card = lerp(base, direction, t)
    t += 0.04f
  }
  return card
}

enum class Appearance(val title: String) {
  AUTO("跟随系统"),
  LIGHT("浅色"),
  DARK("深色"),
}

data class Palette(
    val page: Color,
    val card: Color,
    val text: Color,
    val hint: Color,
    val accent: Color,
    val tint: Color,
    val ink: Color,
    val dark: Boolean,
    val outline: Color,
    val primary: Color,
    val secondary: Color,
    /** 默认品牌主题（非动态取色）；流彩背景据此切换为暖珊瑚/奶油白配色。 */
    val brand: Boolean = false,
)

/** 默认主题：以暖珊瑚粉为种子派生暖中性色，再固定品牌主色与奶油白页面。 */
@Composable
private fun brandColors(dark: Boolean): Colors {
  val controller =
      remember(dark) {
        ThemeController(
            if (dark) ColorSchemeMode.MonetDark else ColorSchemeMode.MonetLight,
            keyColor = BrandCoral,
            paletteStyle = ThemePaletteStyle.TonalSpot,
            colorSpec = ThemeColorSpec.Spec2021,
        )
      }
  val base = controller.currentColors()
  val page = if (dark) lerp(base.surface, BrandCoral, 0.03f) else BrandPageLight
  val card = distinctCardColor(page, base.surfaceContainer, dark)
  return base.copy(
      primary = BrandCoral,
      onPrimary = BrandInk,
      primaryContainer = if (dark) Color(0xFF5C282C) else Color(0xFFFFE1DE),
      onPrimaryContainer = if (dark) Color(0xFFFFDAD8) else Color(0xFF4A1216),
      secondary = BrandCream,
      onSecondary = BrandInk,
      background = page,
      onBackground = base.onSurface,
      surface = page,
      onSurface = base.onSurface,
      surfaceContainer = card,
      onSurfaceContainer = base.onSurface,
  )
}

@Composable
fun SuiyuTheme(
    mode: Appearance,
    dynamic: Boolean,
    accent: Int,
    style: String,
    spec2025: Boolean,
    content: @Composable (Palette) -> Unit,
) {
  val dark =
      when (mode) {
        Appearance.AUTO -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
      }
  val systemAccent = androidx.compose.ui.res.colorResource(android.R.color.system_accent1_500)
  val selected = ThemePaletteStyle.entries.find { it.name == style }
  val seed =
      when {
        accent != 0 -> Color(accent)
        selected != null -> systemAccent
        else -> null
      }
  val controller =
      remember(mode, dynamic, seed, selected, spec2025) {
        if (!dynamic) null
        else
            ThemeController(
                when (mode) {
                  Appearance.AUTO -> ColorSchemeMode.MonetSystem
                  Appearance.LIGHT -> ColorSchemeMode.MonetLight
                  Appearance.DARK -> ColorSchemeMode.MonetDark
                },
                keyColor = seed,
                paletteStyle = selected ?: ThemePaletteStyle.TonalSpot,
                colorSpec =
                    if (spec2025 && style in modernStyles) ThemeColorSpec.Spec2025
                    else ThemeColorSpec.Spec2021,
            )
      }
  // 只过渡颜色，不重复组合路由、表单和滚动容器。
  val brand = controller == null
  val target = if (brand) brandColors(dark) else controller.currentColors()
  // 动态取色：页面用 surface、卡片用 surfaceContainer，随动态色相一起变化，只靠层级差做区分；
  // 品牌主题：页面为奶油白暖调，卡片提亮为纯白，高一层容器在两者之间过渡。
  val pageColor = target.surface
  val cardColor = target.surfaceContainer
  val highColor =
      if (brand)
          (if (dark) lerp(cardColor, Color.White, .07f) else lerp(cardColor, pageColor, .52f))
      else target.surfaceContainerHigh
  val highestColor =
      if (brand)
          (if (dark) lerp(cardColor, Color.White, .14f) else lerp(cardColor, pageColor, .80f))
      else target.surfaceContainerHighest
  @Composable fun tone(color: Color) = animateColorAsState(color, tween(260), label = "theme").value
  val animated =
      target.copy(
          primary = tone(target.primary),
          onPrimary = tone(target.onPrimary),
          primaryContainer = tone(target.primaryContainer),
          onPrimaryContainer = tone(target.onPrimaryContainer),
          background = tone(pageColor),
          onBackground = tone(target.onBackground),
          surface = tone(pageColor),
          onSurface = tone(target.onSurface),
          surfaceContainer = tone(cardColor),
          onSurfaceContainer = tone(target.onSurfaceContainer),
          surfaceContainerHigh = tone(highColor),
          onSurfaceContainerHigh = tone(target.onSurfaceContainerHigh),
          surfaceContainerHighest = tone(highestColor),
          onSurfaceSecondary = tone(target.onSurfaceSecondary),
          secondaryVariant = tone(target.secondaryVariant),
          onSecondaryVariant = tone(target.onSecondaryVariant),
          outline = tone(target.outline),
      )
  MiuixTheme(colors = animated) {
    val colors = MiuixTheme.colorScheme
    val button = buttonColors(colors.primary, dark)
    val secondary = colors.onSurfaceSecondary
    val hint =
        if (
            minOf(contrast(secondary, colors.surface), contrast(secondary, colors.background)) >=
                4.5f
        ) {
          secondary
        } else colors.onSurface
    val page = pageColor
    val card = colors.surfaceContainer
    val accentInk = if (brand) (if (dark) BrandAccentDark else BrandAccentLight) else colors.primary
    content(
        Palette(
            page,
            card,
            colors.onSurface,
            hint,
            accentInk,
            button.fill,
            button.ink,
            dark,
            colors.outline,
            colors.primary,
            colors.secondary,
            brand,
        ),
    )
  }
}

// MIUIX Typography 语义层级：页面主标题 24 / 分区标题 20 / 卡片标题 18 / 正文 16 / 辅助 14 / 注释 13 / 极小 11。
@Composable fun pageTextStyle() = MiuixTheme.textStyles.title2

@Composable fun sectionTextStyle() = MiuixTheme.textStyles.title3

@Composable fun cardTextStyle() = MiuixTheme.textStyles.title4

@Composable fun bodyTextStyle() = MiuixTheme.textStyles.body1

@Composable fun metaTextStyle() = MiuixTheme.textStyles.body2

@Composable fun captionTextStyle() = MiuixTheme.textStyles.footnote1

@Composable fun microTextStyle() = MiuixTheme.textStyles.footnote2

fun TextStyle.semi() = copy(fontWeight = FontWeight.SemiBold)

@Composable
fun Choice(
    label: String,
    id: String,
    active: Boolean,
    palette: Palette,
    modifier: Modifier = Modifier,
    select: () -> Unit,
) {
  val fill =
      animateColorAsState(
              if (active) palette.primary else MiuixTheme.colorScheme.surfaceContainerHigh,
              tween(150),
          )
          .value
  val ink =
      animateColorAsState(
              if (active) MiuixTheme.colorScheme.onPrimary
              else MiuixTheme.colorScheme.onSurfaceContainerHigh,
              tween(150),
          )
          .value
  top.yukonga.miuix.kmp.basic.Button(
      onClick = feedback(select),
      modifier = modifier.testTag(id).semantics { selected = active },
      minWidth = 0.dp,
      minHeight = 48.dp,
      colors =
          top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors(color = fill, contentColor = ink),
      insideMargin =
          androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp),
  ) {
    top.yukonga.miuix.kmp.basic.Text(
        label,
        style =
            metaTextStyle().let { if (active) it.copy(fontWeight = FontWeight.SemiBold) else it },
        color = ink,
    )
  }
}
