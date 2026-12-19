package com.suiyu.design

import android.view.HapticFeedbackConstants
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.blur.*
import top.yukonga.miuix.kmp.glass.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.isRenderEffectSupported
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun feedback(action: () -> Unit): () -> Unit {
  val view = LocalView.current
  return {
    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    action()
  }
}

@Composable
fun HeaderAction(symbol: VariableSymbol, label: String, id: String, action: () -> Unit) {
  GlassIconButton(onClick = feedback(action), modifier = Modifier.testTag(id), size = 48.dp) {
    Symbol(symbol, label, Modifier.size(24.dp), tint = MiuixTheme.colorScheme.onBackground)
  }
}

fun headerSearch(dock: String) = dock == "CLASSIC"

@Composable
private fun DockBar(
    index: Int,
    navigate: (Int) -> Unit,
    dock: String,
    palette: Palette,
    scene: Backdrop?,
    search: (() -> Unit)?,
) {
  val destinations = remember {
    listOf(
        GlassNavigationItem(MiuixIcons.Symbol.HomeScreen.toImageVector(), "概览"),
        GlassNavigationItem(MiuixIcons.Symbol.Date.toImageVector(), "日历"),
    )
  }
  fun tag(i: Int) = Modifier.testTag("tab$i")
  if (headerSearch(dock)) {
    NavigationBar(modifier = Modifier.fillMaxWidth().testTag("dock")) {
      destinations.forEachIndexed { i, dest ->
        NavigationBarItem(
            selected = index == i,
            onClick = { navigate(i) },
            icon = dest.icon,
            label = dest.label.orEmpty(),
            modifier = tag(i),
        )
      }
    }
    return
  }
  val material = GlassMaterials.popupViewGlass(palette.dark)
  val trailing: (@Composable () -> Unit)? =
      if (search == null) null
      else {
        {
          GlassIconButton(
              onClick = feedback(search),
              modifier = Modifier.testTag("search"),
              size = GlassNavigationBarDefaults.Height,
              material = material,
              backdrop = if (dock == "GLASS") scene else null,
              fill = palette.card,
          ) {
            Symbol(MiuixIcons.Symbol.Search, "搜索", Modifier.size(24.dp), tint = palette.text)
          }
        }
      }
  Row(
      Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    val bar = Modifier.weight(1f).testTag("dock")
    if (dock == "ORIGINAL") {
      // FloatingNavigationBar 将 modifier 用在内部胶囊，外层仍会占满宽度。
      Box(bar) {
        FloatingNavigationBar(defaultWindowInsetsPadding = false, horizontalOutSidePadding = 0.dp) {
          destinations.forEachIndexed { i, dest ->
            FloatingNavigationBarItem(
                selected = index == i,
                onClick = { navigate(i) },
                icon = dest.icon,
                label = dest.label.orEmpty(),
                modifier = tag(i),
            )
          }
        }
      }
      androidx.compose.animation.AnimatedVisibility(
          visible = trailing != null,
          enter =
              expandHorizontally() +
                  scaleIn(spring(dampingRatio = .72f, stiffness = 500f)) +
                  fadeIn(),
          exit = shrinkHorizontally() + scaleOut() + fadeOut(),
      ) {
        val previous = remember { mutableStateOf(trailing) }
        SideEffect { if (trailing != null) previous.value = trailing }
        Box(Modifier.padding(start = 12.dp)) { (trailing ?: previous.value)?.invoke() }
      }
    } else {
      GlassNavigationBar(
          items = destinations,
          selectedIndex = index,
          onSelect = navigate,
          backdrop = scene,
          material = material,
          defaultWindowInsetsPadding = false,
          modifier = bar,
          indicatorColor = palette.tint,
          selectedColor = palette.ink,
          unselectedColor = palette.text,
          trailingAction = trailing,
      )
    }
  }
}

@Composable
fun DayPage(
    title: String,
    palette: Palette,
    back: (() -> Unit)?,
    index: Int,
    navigate: (Int) -> Unit,
    add: (() -> Unit)? = null,
    glass: Boolean = true,
    showSearch: Boolean = false,
    onSearch: () -> Unit = {},
    progressive: Boolean = true,
    dock: String = "GLASS",
    animateFlow: Boolean = false,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
  val supported = glass && isRuntimeShaderSupported() && isRenderEffectSupported()
  // 只切换采样，不切换内容树。滚动层在栏下，浮层额外采样顶栏与底栏。
  val home = back == null
  val base =
      if (supported && animateFlow) rememberLayerBackdrop(backgroundColor = palette.page) else null
  val body =
      if (supported)
          rememberLayerBackdrop(
              backgroundColor = if (animateFlow) Color.Transparent else palette.page,
          )
      else null
  val header = if (supported) rememberLayerBackdrop() else null
  val bottom = if (supported && home) rememberLayerBackdrop() else null
  val scene = if (body != null && base != null) rememberCombinedBackdrop(base, body) else body
  val overlay =
      if (scene != null && header != null) {
        rememberCombinedBackdrop(
            scene,
            if (bottom != null) rememberCombinedBackdrop(header, bottom) else header,
        )
      } else null
  val firstScroll = rememberScrollState()
  val firstBehavior = MiuixScrollBehavior()
  val secondScroll = if (home) rememberScrollState() else firstScroll
  val secondBehavior = if (home) MiuixScrollBehavior() else firstBehavior
  // 搜索独立滚动，避免输入框继承概览的折叠高度和列表偏移。
  val searching = !home && showSearch
  val scroll =
      when {
        searching -> rememberScrollState()
        index == 0 -> firstScroll
        else -> secondScroll
      }
  val behavior =
      when {
        searching -> MiuixScrollBehavior()
        index == 0 -> firstBehavior
        else -> secondBehavior
      }
  val progress = remember { Animatable(1f) }
  var previous by remember { mutableIntStateOf(index) }
  LaunchedEffect(index) {
    if (previous != index) {
      previous = index
      progress.snapTo(0f)
      progress.animateTo(1f, tween(200))
    }
  }
  Box(Modifier.fillMaxSize().background(palette.page)) {
    val background =
        Modifier.matchParentSize()
            .then(if (base != null) Modifier.layerBackdrop(base) else Modifier)
    if (animateFlow)
        FlowBackground(
            page = palette.page,
            primary = palette.primary,
            secondary = palette.secondary,
            dark = palette.dark,
            modifier = background,
            animated = true,
            intensity = 1f,
            brand = palette.brand,
        )
    CompositionLocalProvider(LocalGlassContentBackdrop provides overlay) {
      Scaffold(
          modifier = modifier,
          containerColor = Color.Transparent,
          topBar = {
            GlassTopAppBar(
                title = title,
                backdrop = scene,
                isContentScrolled = scroll.canScrollBackward,
                progressiveBlur = progressive && supported,
                buttonSize = 48.dp,
                bandBrush = GlassTopAppBarDefaults.bandBrush(palette.page),
                scrollBehavior = behavior,
                modifier =
                    Modifier.testTag("page.header")
                        .then(if (header != null) Modifier.layerBackdrop(header) else Modifier),
                navigationIcon = {
                  if (back != null)
                      HeaderAction(MiuixIcons.Symbol.ChevronBackward, "返回", "back", back)
                },
                actions = {
                  if (home && showSearch && headerSearch(dock))
                      HeaderAction(MiuixIcons.Symbol.Search, "搜索", "search", onSearch)
                  actions()
                },
            )
          },
          bottomBar = {
            Box(if (bottom != null) Modifier.layerBackdrop(bottom) else Modifier) {
              if (home)
                  DockBar(index, navigate, dock, palette, scene, onSearch.takeIf { showSearch })
            }
          },
          floatingActionButton = {
            androidx.compose.animation.AnimatedVisibility(
                visible = home && add != null,
                enter = fadeIn() + scaleIn(spring(dampingRatio = .7f, stiffness = 520f)),
                exit = scaleOut(tween(150)) + fadeOut(tween(150)),
            ) {
              GlassFloatingActionButton(
                  onClick = feedback { add?.invoke() },
                  backdrop = null,
                  fill = palette.primary,
                  modifier = Modifier.testTag("add"),
              ) {
                Symbol(
                    MiuixIcons.Symbol.Add,
                    "新建事项",
                    Modifier.size(28.dp),
                    tint = MiuixTheme.colorScheme.onPrimary,
                )
              }
            }
          },
      ) { insets ->
        Column(
            Modifier.fillMaxSize()
                .then(if (body != null) Modifier.layerBackdrop(body) else Modifier)
                .graphicsLayer {
                  alpha = .72f + .28f * progress.value
                  translationX =
                      (1f - progress.value) * (if (index == 1) 16.dp else (-16).dp).toPx()
                }
                .nestedScroll(behavior.nestedScrollConnection)
                .imePadding()
                .verticalScroll(scroll)
                .padding(insets)
                .consumeWindowInsets(insets)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .padding(bottom = if (home && add != null) 80.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Column(
              Modifier.widthIn(max = 720.dp).fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              content = content,
          )
        }
      }
    }
  }
}
