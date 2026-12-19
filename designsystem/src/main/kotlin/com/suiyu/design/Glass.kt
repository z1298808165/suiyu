package com.suiyu.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.utils.getRoundedCorner

/**
 * 页面与栏的采样源：仅通过官方组件的 backdrop 参数使用（GlassDialog、GlassDropdownPreference、
 * GlassTopAppBar、GlassNavigationBar）。传 null 时官方组件使用自己的实体回退色。
 */
val LocalGlassContentBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** 设备屏幕圆角；平板或圆角未知时回退到分级预设，避免出现直角页面。 */
@Composable
fun AdaptiveCorner(): Dp {
  val device = getRoundedCorner()
  if (device > 0.dp) return device
  val compact = LocalConfiguration.current.smallestScreenWidthDp < 600
  return if (compact) 28.dp else 36.dp
}

/** 卡片、面板的圆角：手机 24dp，宽屏 28dp，跟随 MIUIX 大容器圆角层级。 */
@Composable
fun PanelCorner(): Dp = if (LocalConfiguration.current.smallestScreenWidthDp < 600) 24.dp else 28.dp

/** 官方 Miuix [Card] 的默认材质（surfaceContainer + onSurfaceContainer），不做任何自定义。 */
@Composable
fun MiuixCard(
    radius: Dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
  Card(
      modifier = modifier.fillMaxWidth(),
      cornerRadius = radius,
      insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      colors = CardDefaults.defaultColors(),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
  }
}

/** 方形图标容器：官方 Card 默认材质，内容居中。 */
@Composable
fun IconTile(size: Dp, radius: Dp, content: @Composable () -> Unit) {
  Card(
      modifier = Modifier.size(size),
      cornerRadius = radius,
      insideMargin = PaddingValues(0.dp),
      colors = CardDefaults.defaultColors(),
  ) {
    Column(
        Modifier.size(size),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      content()
    }
  }
}
