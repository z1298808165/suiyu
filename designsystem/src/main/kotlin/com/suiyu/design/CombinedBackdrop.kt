package com.suiyu.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import top.yukonga.miuix.kmp.blur.Backdrop

/**
 * 按顺序绘制多个采样源的组合 Backdrop：底层页面背景 + 页面内容 + 底栏。 弹窗与浮层采样它，保证半透明玻璃面板背后是模糊后的整页画面，而非清晰的栏内容透出。 实现取自 MIUIX
 * 官方示例的 CombinedBackdrop 模式（Apache-2.0）。
 */
@Stable
class CombinedBackdrop(
    val first: Backdrop,
    val second: Backdrop,
) : Backdrop {

  override val isCoordinatesDependent: Boolean =
      first.isCoordinatesDependent || second.isCoordinatesDependent

  override val offsetResidualX: Float
    get() = first.offsetResidualX

  override val offsetResidualY: Float
    get() = first.offsetResidualY

  override fun DrawScope.drawBackdrop(
      density: Density,
      coordinates: LayoutCoordinates?,
      layerBlock: (GraphicsLayerScope.() -> Unit)?,
      downscaleFactor: Float,
  ) {
    with(first) { drawBackdrop(density, coordinates, layerBlock, downscaleFactor) }
    with(second) { drawBackdrop(density, coordinates, layerBlock, downscaleFactor) }
  }
}

@Composable
fun rememberCombinedBackdrop(first: Backdrop, second: Backdrop): Backdrop =
    remember(first, second) { CombinedBackdrop(first, second) }
