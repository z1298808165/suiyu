package com.suiyu

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.suiyu.design.*
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
private fun AppLogo(size: Dp) {
  Image(
      painter = painterResource(R.drawable.app_logo),
      contentDescription = null,
      modifier = Modifier.size(size).clip(RoundedCornerShape(26)),
  )
}

@Composable
fun Welcome(finish: () -> Unit) {
  val pages = remember {
    listOf(
        Triple(null, "记住重要的日子", "第一次见面，已经过去多少天？\n下一次纪念日，又还有多久？"),
        Triple(MiuixIcons.Symbol.Date, "让生日跟着农历走", "选择农历生日，提前看见未来三次日期。\n遇到闰月和小月，由你决定怎样庆祝。"),
        Triple(MiuixIcons.Symbol.Lock, "你的记录，留在本机", "无需登录。换机前可导出加密备份，\n也可以连接自己的 WebDAV。"),
    )
  }
  val state = rememberPagerState { pages.size }
  val scope = rememberCoroutineScope()
  val colors = MiuixTheme.colorScheme
  val p = palette
  Box(Modifier.fillMaxSize().background(p.page)) {
    FlowBackground(
        page = p.page,
        primary = androidx.compose.ui.graphics.lerp(p.primary, Color(0xFFF08E70), .62f),
        secondary = p.dawn,
        dark = p.dark,
        modifier = Modifier.matchParentSize(),
        animated = true,
        intensity = 1.15f,
        brand = p.brand,
    )
    Scaffold(containerColor = Color.Transparent) { padding ->
      Column(
          Modifier.fillMaxSize().padding(padding),
          horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        HorizontalPager(state, Modifier.weight(1f).fillMaxWidth().testTag("guide.pages")) { index ->
          val (icon, title, description) = pages[index]
          Column(
              Modifier.fillMaxSize()
                  .graphicsLayer {
                    val distance =
                        abs(state.currentPage - index + state.currentPageOffsetFraction)
                            .coerceAtMost(1f)
                    alpha = 1f - distance * .5f
                    val scale = 1f - distance * .08f
                    scaleX = scale
                    scaleY = scale
                  }
                  .verticalScroll(rememberScrollState())
                  .padding(horizontal = 32.dp, vertical = 24.dp),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            if (index == 0) {
              Text(
                  stringResource(R.string.app_name),
                  style = pageTextStyle().semi(),
                  color = p.accent,
              )
              Spacer(Modifier.height(4.dp))
              Text(
                  stringResource(R.string.app_slogan),
                  style = metaTextStyle(),
                  color = p.hint,
                  textAlign = TextAlign.Center,
              )
              Spacer(Modifier.height(28.dp))
            }
            if (icon == null) AppLogo(96.dp)
            else
                IconTile(96.dp, 28.dp) {
                  Symbol(
                      icon,
                      contentDescription = null,
                      modifier = Modifier.size(HeroIconSize),
                      tint = p.accent,
                  )
                }
            Spacer(Modifier.height(32.dp))
            Text(
                title,
                style = pageTextStyle().semi(),
                color = p.text,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Text(description, style = bodyTextStyle(), color = p.hint, textAlign = TextAlign.Center)
          }
        }
        Row(
            Modifier.semantics {
              stateDescription = "第 ${state.currentPage + 1} 页，共 ${pages.size} 页"
            },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          repeat(pages.size) { n ->
            val on = n == state.currentPage
            val width by animateDpAsState(if (on) 18.dp else 8.dp)
            Spacer(
                Modifier.size(width, 8.dp)
                    .background(
                        if (on) colors.primary else colors.outline.copy(alpha = .65f),
                        RoundedCornerShape(50),
                    ),
            )
          }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          val end = state.currentPage == pages.lastIndex
          TextButton(
              if (end) "上一步" else "跳过",
              onClick = {
                if (end) scope.launch { state.animateScrollToPage(state.currentPage - 1) }
                else finish()
              },
              modifier = Modifier.testTag("guide.skip").weight(1f),
          )
          Button(
              onClick = {
                if (end) finish()
                else
                    scope.launch {
                      state.animateScrollToPage(
                          (state.currentPage + 1).coerceAtMost(pages.lastIndex),
                      )
                    }
              },
              modifier = Modifier.testTag("guide.next").weight(1.4f),
              colors = ButtonDefaults.buttonColorsPrimary(),
          ) {
            Text(if (end) "开始使用" else "下一步")
          }
        }
      }
    }
  }
}

@Composable
fun About(route: (String) -> Unit) {
  val ctx = LocalContext.current
  val version = remember {
    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty()
  }
  Column(
      Modifier.fillMaxWidth().padding(vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    AppLogo(88.dp)
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.app_name), style = pageTextStyle().semi(), color = palette.text)
    Spacer(Modifier.height(4.dp))
    Text(
        stringResource(R.string.app_slogan),
        style = metaTextStyle(),
        color = palette.hint,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(2.dp))
    Text(
        stringResource(R.string.app_lead),
        style = metaTextStyle(),
        color = palette.hint,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(4.dp))
    Caption("版本 $version · ${BuildConfig.VERSION_CODE}")
  }
  MenuPanel {
    Line("使用引导", "重新查看", "replay", fullRow = true) { route("guide") }
    Line("开源许可", "组件与数据来源", "license", fullRow = true) { route("licenses") }
  }
  Panel {
    Heading("数据与隐私")
    Body("日子、照片与专注记录保存在设备内。通知和桌面可隐藏标题。卸载会移除本机记录，请先备份。")
    Body("启用 WebDAV 后，加密备份将发送到你选择的服务器。请另行保管口令，应用无法找回。")
  }
}

@Composable
fun Notices() {
  LicensePanel(
      "Miuix ${BuildConfig.MIUIX_VERSION}",
      "compose-miuix-ui/miuix · Apache 2.0",
      "apache",
      "miuix-license.txt",
  )
  LicensePanel("lunar-java 1.7.9", "6tail · MIT", "lunarLicense", "lunar-license.txt")
  LicensePanel(
      "中国节假日数据",
      "NateScarlet/holiday-cn · MIT · 离线数据",
      "holidayLicense",
      "holiday-license.txt",
  )
}

@Composable
private fun LicensePanel(name: String, source: String, id: String, file: String) {
  val context = LocalContext.current.applicationContext
  var expanded by rememberSaveable { mutableStateOf(false) }
  MenuPanel {
    Line(name, if (expanded) "收起" else "查看许可", id, fullRow = true) { expanded = !expanded }
    Caption(source, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
    Reveal(expanded) {
      val text by
          produceState("正在读取许可…", file) {
            value =
                withContext(Dispatchers.IO) {
                  try {
                    context.assets.open(file).bufferedReader().use { it.readText() }
                  } catch (_: java.io.IOException) {
                    "许可文件读取失败，请收起后重试。"
                  }
                }
          }
      Text(
          text,
          Modifier.padding(horizontal = 16.dp),
          style = metaTextStyle(),
          color = palette.text,
      )
      Line("收起许可", name, "$id.close", fullRow = true) { expanded = false }
    }
  }
}
