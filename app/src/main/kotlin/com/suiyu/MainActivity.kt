package com.suiyu

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.suiyu.design.*
import com.suiyu.domain.*
import com.suiyu.domain.State
import java.time.*
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.nav.core.*
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransitions

class MainActivity : SuiyuActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    // 必须早于 super.onCreate 接管启动窗口，闪屏才会播放 AVD 入场动画。
    val splash = installSplashScreen()
    // 首帧通常来得比 1 秒动画早，补一个最短停留让日历、爱心和环绕曲线播完；
    // 只在冷启动生效，旋转/切主题重建时不重播，避免每次重建都要等闪屏。
    if (savedInstanceState == null) {
      val startedAt = android.os.SystemClock.uptimeMillis()
      splash.setKeepOnScreenCondition {
        android.os.SystemClock.uptimeMillis() - startedAt < SPLASH_MIN_VISIBLE_MS
      }
    }
    super.onCreate(savedInstanceState)
  }

  private companion object {
    /** 略长于 1000ms 入场动画，给最后的星光与静置留一点余量。 */
    const val SPLASH_MIN_VISIBLE_MS = 1040L
  }
}

class WidgetConfigureActivity : SuiyuActivity() {
  override fun prepareLaunch(): Boolean {
    val uri = intent.data
    val extra = intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
    val uriId =
        if (uri?.scheme == "suiyu" && uri.host == packageName && uri.path == "/widget/edit") {
          uri.getQueryParameter("miuiWidgetId")?.toIntOrNull()
        } else null
    val id = if (extra > 0) extra else uriId ?: 0
    val result =
        android.content.Intent().putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    setResult(RESULT_CANCELED, result)
    if ((uriId == null || uriId == id) && widgetSize(this, id) != null) {
      configuration =
          WidgetConfiguration(id) {
            setResult(RESULT_OK, result)
            finish()
          }
    }
    return configuration != null
  }
}

internal class WidgetConfiguration(val id: Int, val saved: () -> Unit)

abstract class SuiyuActivity : ComponentActivity() {
  internal var configuration: WidgetConfiguration? = null

  protected open fun prepareLaunch(): Boolean = true

  private val journal: Journal by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (!prepareLaunch()) {
      finish()
      return
    }
    enableEdgeToEdge()
    setContent {
      LaunchedEffect(Unit) {
        journal.messages.collect {
          Toast.makeText(this@SuiyuActivity, it, Toast.LENGTH_LONG).show()
        }
      }
      val data by journal.data.collectAsStateWithLifecycle()
      val snapshot = data ?: return@setContent
      val prefs = snapshot.prefs
      val density = androidx.compose.ui.platform.LocalDensity.current
      val scaled =
          androidx.compose.ui.unit.Density(
              density.density * prefs.scale.coerceIn(80, 110) / 100f,
              density.fontScale,
          )
      val reveal = remember { ThemeRevealState() }
      CompositionLocalProvider(LocalThemeReveal provides reveal) {
        ThemeSwitchTransition(reveal) {
          SuiyuTheme(
              Appearance.valueOf(prefs.appearance),
              prefs.dynamic,
              prefs.accent,
              prefs.style,
              prefs.spec2025,
          ) { p ->
            SideEffect {
              WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !p.dark
                isAppearanceLightNavigationBars = !p.dark
              }
            }
            CompositionLocalProvider(
                LocalPalette provides p,
                androidx.compose.ui.platform.LocalDensity provides scaled,
            ) {
              Box(
                  Modifier.fillMaxSize().background(p.page).semantics {
                    testTagsAsResourceId = true
                  },
              ) {
                val onboarding = remember { getSharedPreferences("welcome", MODE_PRIVATE) }
                var first by rememberSaveable {
                  mutableStateOf(
                      configuration == null &&
                          !onboarding.getBoolean("seen", false) &&
                          !intent.hasExtra("event"),
                  )
                }
                if (first)
                    Welcome {
                      onboarding.edit().putBoolean("seen", true).apply()
                      first = false
                    }
                else
                    ClockHost {
                      Router(
                          snapshot,
                          journal,
                          intent.getStringExtra("event"),
                          intent.action == FOCUS_OPEN,
                          configuration,
                      )
                    }
              }
            }
          }
        }
      }
    }
  }
}

@Serializable
private sealed interface Route : NavKey {
  @Serializable data object Home : Route

  @Serializable data object New : Route

  @Serializable data class Edit(val original: Event, val creating: Boolean) : Route

  @Serializable data class Detail(val id: String) : Route

  @Serializable data object Settings : Route

  @Serializable data object Appearance : Route

  @Serializable data object Archive : Route

  @Serializable data object Trash : Route

  @Serializable data class Widgets(val eventId: String? = null) : Route

  @Serializable data object Backup : Route

  @Serializable data object Calculator : Route

  @Serializable data object Focus : Route

  @Serializable data object About : Route

  @Serializable data object Guide : Route

  @Serializable data object Licenses : Route
}

@Composable
private fun Router(
    data: Snapshot,
    journal: Journal,
    initial: String?,
    openFocus: Boolean,
    configuration: WidgetConfiguration?,
) {
  val context = LocalContext.current
  var tab by rememberSaveable { mutableIntStateOf(0) }
  var day by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
  var searching by rememberSaveable { mutableStateOf(false) }
  val back = rememberNavBackStack<Route>(if (configuration == null) Route.Home else Route.Widgets())
  var initialHandled by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    if (initialHandled) return@LaunchedEffect
    initialHandled = true
    if (configuration != null) return@LaunchedEffect
    if (openFocus) back.add(Route.Focus) else if (initial != null) back.add(Route.Detail(initial))
  }
  val route: Route = back.lastOrNull() as? Route ?: Route.Home
  val prefs = data.prefs
  var now by remember { mutableStateOf(Instant.now()) }
  LaunchedEffect(now, data.events) {
    val midnight =
        (data.events.map { it.zoneId } + ZoneId.systemDefault()).distinct().minOf {
          now.atZone(it).toLocalDate().plusDays(1).atStartOfDay(it).toInstant()
        }
    delay(Duration.between(Instant.now(), midnight).toMillis().coerceAtLeast(1))
    now = Instant.now()
  }
  androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
    now = Instant.now()
    onPauseOrDispose {}
  }
  fun go(target: Route) {
    if (back.lastOrNull() != target) back.add(target)
  }
  fun pop(): Boolean {
    if (back.size > 1) {
      back.removeAt(back.lastIndex)
      return true
    }
    return false
  }
  fun open(event: Event) = go(Route.Detail(event.id))
  fun handleBack() {
    // 连续返回时组件重组可能晚于栈变化，始终读取此刻的栈顶。
    when (back.lastOrNull()) {
      is Route.Home ->
          when {
            searching -> searching = false
            tab != 0 -> tab = 0
            else -> (context as? Activity)?.finish()
          }
      else -> pop()
    }
  }
  val swipeDismiss = if (prefs.swipeBack) NavSwipeDirection.LeftToRight else NavSwipeDirection.None
  val palettePage = palette.page
  // NavDisplay 只在自身能回退（栈大于 1）时消费返回；首页内部的搜索/日历 tab 由这里接管系统返回。
  androidx.activity.compose.BackHandler(
      enabled = back.size == 1 && route is Route.Home && (searching || tab != 0),
  ) {
    handleBack()
  }
  NavDisplay(
      backStack = back,
      modifier = Modifier.fillMaxSize().background(palettePage),
      onBack = { handleBack() },
      transition = NavTransitions.MiuixDefault,
      effects =
          NavDisplayEffects(
              cornerClipRadius = rememberNavSystemCornerRadius(),
              cornerClipMode = NavCornerClipMode.All,
              backdropColor = palettePage,
          ),
  ) {
    entry<Route.Guide>(swipeDismiss = NavSwipeDirection.None) { Welcome { pop() } }
    entry<Route.Home> {
      val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
      val view = androidx.compose.ui.platform.LocalView.current
      fun switchTab(next: Int) {
        if (next != tab) {
          view.performHapticFeedback(android.view.HapticFeedbackConstants.SEGMENT_TICK)
          tab = next
        }
      }
      DayPage(
          title = if (searching) "搜索" else if (tab == 0) "概览" else "日历",
          palette = palette,
          back = if (searching) ({ searching = false }) else null,
          glass = prefs.glass,
          actions = {
            if (tab == 1)
                HeaderAction(MiuixIcons.Symbol.Add, "在所选日期新建", "calendar.add") { go(Route.New) }
            if (!searching)
                HeaderAction(MiuixIcons.Symbol.Settings, "设置", "settings") { go(Route.Settings) }
          },
          index = tab,
          navigate = ::switchTab,
          add = if (tab == 0) ({ go(Route.New) }) else null,
          showSearch = tab == 0,
          onSearch = {
            pages.removeState("search")
            searching = true
          },
          progressive = prefs.progressive,
          dock = prefs.dock.name,
          modifier =
              Modifier.fillMaxSize().tabGestures(tab, prefs.swipeTabs && !searching, ::switchTab),
      ) {
        pages.SaveableStateProvider(if (searching) "search" else "tab$tab") {
          if (tab == 0)
              Today(
                  data,
                  now,
                  { journal.change { settings(prefs.copy(manual = !prefs.manual)) } },
                  { order -> journal.change { reorder(order) } },
                  searching,
                  { event -> open(event) },
                  { e ->
                    journal.change {
                      save(e.copy(state = State.TRASH, deletedAt = System.currentTimeMillis()))
                    }
                  },
              )
          else
              CalendarPage(
                  data,
                  LocalDate.parse(day),
                  { day = it.toString() },
                  { event -> open(event) },
                  now,
              )
        }
      }
    }
    entry<Route.New>(swipeDismiss = swipeDismiss) {
      SecondaryPage("选择类型", prefs, tab, back = { if (back.lastOrNull() == Route.New) pop() }) {
        Templates(if (tab == 0) LocalDate.now() else LocalDate.parse(day)) { event ->
          if (back.lastOrNull() == Route.New) go(Route.Edit(event, creating = true))
        }
      }
    }
    entry<Route.Edit>(swipeDismiss = NavSwipeDirection.None) { edit ->
      val saving by journal.saving.collectAsStateWithLifecycle()
      Editor(
          edit.original,
          edit.creating,
          prefs,
          tab,
          saving,
          leave = { if (back.lastOrNull() == edit) pop() },
      ) { saved ->
        journal.change(
            done = {
              if (back.lastOrNull() == edit) {
                pop()
                if (back.lastOrNull() == Route.New) pop()
                if (back.lastOrNull() !is Route.Widgets) go(Route.Detail(saved.id))
              }
            },
        ) {
          save(saved)
        }
      }
    }
    entry<Route.Detail>(swipeDismiss = swipeDismiss) { detail ->
      val current = data.events.find { it.id == detail.id }
      if (current == null)
          SecondaryPage("详情", prefs, tab, back = { handleBack() }) { Hint("事项已移除") }
      else
          Details(
              current,
              prefs,
              journal,
              tab,
              back = { handleBack() },
              edit = { if (back.lastOrNull() == detail) go(Route.Edit(it, creating = false)) },
              leave = { if (back.lastOrNull() == detail) pop() },
              manageWidget = { if (back.lastOrNull() == detail) go(Route.Widgets(detail.id)) },
          )
    }
    entry<Route.Settings>(swipeDismiss = swipeDismiss) {
      SecondaryPage("设置与工具", prefs, tab, back = { handleBack() }) {
        Settings(data, journal) { target -> go(target) }
      }
    }
    entry<Route.Appearance>(swipeDismiss = swipeDismiss) {
      SecondaryPage("主题与外观", prefs, tab, back = { handleBack() }) {
        AppearancePanel(prefs, journal, data.events, now)
      }
    }
    entry<Route.Archive>(swipeDismiss = swipeDismiss) {
      SecondaryPage("归档", prefs, tab, back = { handleBack() }) {
        EventList(data, State.ARCHIVED) { event -> open(event) }
      }
    }
    entry<Route.Trash>(swipeDismiss = swipeDismiss) {
      SecondaryPage("回收站", prefs, tab, back = { handleBack() }) {
        Hint("删除后保留 30 天。打开事项可恢复。")
        EventList(data, State.TRASH) { event -> open(event) }
      }
    }
    entry<Route.Widgets>(swipeDismiss = swipeDismiss) { widgets ->
      WidgetSettings(
          data,
          widgets.eventId,
          configuration,
          tab,
          back = { if (configuration == null) handleBack() else (context as? Activity)?.finish() },
      ) {
        go(Route.Edit(it, creating = false))
      }
    }
    entry<Route.Backup>(swipeDismiss = swipeDismiss) {
      SecondaryPage("备份与还原", prefs, tab, back = { handleBack() }) { BackupPage(data, journal) }
    }
    entry<Route.Calculator>(swipeDismiss = swipeDismiss) {
      SecondaryPage("日期计算", prefs, tab, back = { handleBack() }) { Calculator() }
    }
    entry<Route.Focus>(swipeDismiss = swipeDismiss) {
      SecondaryPage("专注", prefs, tab, back = { handleBack() }) { FocusPage(data, journal) }
    }
    entry<Route.About>(swipeDismiss = swipeDismiss) {
      SecondaryPage("关于岁予", prefs, tab, animateFlow = true, back = { handleBack() }) {
        About { target -> go(if (target == "guide") Route.Guide else Route.Licenses) }
      }
    }
    entry<Route.Licenses>(swipeDismiss = swipeDismiss) {
      SecondaryPage("开源许可", prefs, tab, back = { handleBack() }) { Notices() }
    }
  }
  // NavDisplay 的预测性返回没有公开开关：关闭时在它之后注册普通返回处理器（后组合者优先），
  // 退化为经典返回，不进入跟手下拉动画。
  androidx.activity.compose.BackHandler(
      enabled = !prefs.predictive && route !is Route.Edit && back.size > 1,
  ) {
    handleBack()
  }
}

@Composable
internal fun SecondaryPage(
    title: String,
    prefs: Preferences,
    tab: Int,
    animateFlow: Boolean = false,
    back: () -> Unit,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
  DayPage(
      title,
      palette,
      back,
      tab,
      {},
      actions = { actions() },
      glass = prefs.glass,
      progressive = prefs.progressive,
      dock = prefs.dock.name,
      animateFlow = animateFlow,
      modifier = Modifier.fillMaxSize(),
      content = content,
  )
}

@Composable
private fun EventList(data: Snapshot, state: State, open: (Event) -> Unit) {
  val list =
      remember(data.events, state) {
        val records = data.events.filter { it.state == state }
        if (state == State.TRASH) records.sortedByDescending { it.deletedAt }
        else records.sortedBy { it.title }
      }
  if (list.isEmpty()) {
    if (state == State.ARCHIVED)
        QuietState(MiuixIcons.Symbol.Folder, "还没有归档的日子", "在详情里归档，记录会留在这里，提醒也会暂停。")
    else QuietState(MiuixIcons.Symbol.Delete, "回收站是空的", "删除的日子可以在这里找回。")
  } else
      MenuPanel {
        list.forEach { e ->
          val summary =
              remember(e) {
                val deleted = e.deletedAt?.takeIf { state == State.TRASH }
                if (deleted != null)
                    "删除于 ${Instant.ofEpochMilli(deleted).atZone(ZoneId.systemDefault()).toLocalDate()}"
                else e.cardDate()
              }
          Line(e.title, summary, "record.${e.id}", fullRow = true) { open(e) }
        }
      }
}

@Composable
private fun Settings(data: Snapshot, journal: Journal, route: (Route) -> Unit) {
  val p = data.prefs
  Panel {
    Line("主题与外观", Appearance.valueOf(p.appearance).title, "appearance") { route(Route.Appearance) }
    Line("桌面小部件", "添加与管理", "widgets") { route(Route.Widgets()) }
    Toggle("通知隐藏标题", p.privateMode, "private") {
      journal.change { settings(p.copy(privateMode = it)) }
    }
  }
  Panel {
    Line("日期计算", "相隔天数与推算", "calculator") { route(Route.Calculator) }
    Line("专注计时", "历史与统计", "focus") { route(Route.Focus) }
  }
  Panel {
    Line("归档", data.events.count { it.state == State.ARCHIVED }.toString(), "archive") {
      route(Route.Archive)
    }
    Line("回收站", data.events.count { it.state == State.TRASH }.toString(), "trash") {
      route(Route.Trash)
    }
    Line("备份与还原", "本地 · WebDAV", "backup") { route(Route.Backup) }
  }
  MenuPanel {
    Line("关于岁予", BuildConfig.VERSION_NAME, "about", fullRow = true) { route(Route.About) }
  }
}
