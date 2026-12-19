package com.suiyu

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.suiyu.design.LocalGlassContentBackdrop
import com.suiyu.domain.Event
import com.suiyu.domain.Snapshot
import com.suiyu.domain.State
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import top.yukonga.miuix.kmp.basic.ColorPalette
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference

private val sizes = WidgetSize.entries.map { it.label }

/** 在独立宿主按桌面密度测量 RemoteViews 并生成圆角快照，不把 AndroidView 插入滚动中的 Compose 树。 */
private fun renderWidgetShot(
    context: android.content.Context,
    views: RemoteViews,
    spec: WidgetSpec,
    width: Int,
    height: Int,
): ImageBitmap {
  val metrics = context.resources.displayMetrics
  val scale = metrics.density
  val view = views.apply(context, FrameLayout(context))
  val w = (width * scale).roundToInt()
  val h = (height * scale).roundToInt()
  view.measure(
      MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
      MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY),
  )
  view.layout(0, 0, w, h)
  // 软件绘制不会自动应用 clipToOutline，这里按圆角路径裁剪，保持与桌面宿主一致。
  val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
  val radius = spec.radius.coerceIn(0, 40) * scale
  val canvas = android.graphics.Canvas(image)
  canvas.clipPath(
      android.graphics.Path().apply {
        addRoundRect(
            0f,
            0f,
            w.toFloat(),
            h.toFloat(),
            radius,
            radius,
            android.graphics.Path.Direction.CW,
        )
      },
  )
  view.draw(canvas)
  return image.asImageBitmap()
}

@Composable
private fun Adjust(title: String, amount: Int, max: Int, unit: String, change: (Int) -> Unit) {
  var draft by remember(amount) { mutableFloatStateOf(amount.toFloat()) }
  SliderPreference(
      title = title,
      value = draft,
      valueRange = 0f..max.toFloat(),
      valueText = "${draft.roundToInt()}$unit",
      insideMargin = PaddingValues(vertical = 6.dp),
      onValueChange = { draft = it },
      onValueChangeFinished = { change(draft.roundToInt()) },
  )
}

@Composable
internal fun TintPicker(title: String, color: Int, set: (Int) -> Unit) {
  var expanded by remember { mutableStateOf(false) }
  Line(title, "#%06X".format(color and 0xffffff), title) { expanded = !expanded }
  Reveal(expanded) {
    ColorPalette(
        color = Color(color),
        rows = 6,
        hueColumns = 10,
        modifier = Modifier.fillMaxWidth().testTag("colorPalette"),
        onColorChanged = { set(it.copy(alpha = 1f).toArgb()) },
    )
  }
}

// 在应用窗口中录制官方纹理模糊。桌面只能接收静态图，后续跨日刷新无需运行 Compose。
@Composable
internal fun BlurPhoto(
    photo: String,
    blur: Int,
    artwork: Event? = null,
    width: Int = 0,
    height: Int = 0,
    radius: Int = 0,
    done: (String?) -> Unit,
) {
  val context = LocalContext.current
  val latest by rememberUpdatedState(done)
  val bitmap by
      produceState<Bitmap?>(null, photo, width, height) {
        value =
            withContext(Dispatchers.IO) {
              if (photo.startsWith("art:") || photo == "sunset") {
                panel(context, WidgetSpec(radius = 0), width, height, artwork, raw = true)
              } else widgetPhoto(context, photo)
            }
        if (value == null) latest(null)
      }
  val source = bitmap ?: return
  val layer = rememberGraphicsLayer()
  val backdrop = rememberLayerBackdrop()
  val drawn = remember(photo, blur) { CompletableDeferred<Unit>() }
  val ratio =
      if (width > 0 && height > 0) width.toFloat() / height
      else source.width.toFloat() / source.height
  val capture =
      if (width > 0 && height > 0)
          Modifier.size(width.dp, height.dp).clip(RoundedCornerShape(radius.coerceIn(0, 40).dp))
      else Modifier.fillMaxWidth().aspectRatio(ratio)
  // 采集层只录制官方 textureBlur 的结果，不在可见界面重复绘制，避免调整模糊度时出现直角矩形闪烁。
  Box(capture) {
    Image(
        source.asImageBitmap(),
        null,
        Modifier.matchParentSize().layerBackdrop(backdrop),
        contentScale = ContentScale.Crop,
    )
    Box(
        Modifier.matchParentSize()
            .drawWithContent {
              layer.record { this@drawWithContent.drawContent() }
              drawn.complete(Unit)
            }
            .textureBlur(
                backdrop = backdrop,
                shape = RectangleShape,
                blurRadius = blurRadius(blur),
            ),
    )
  }
  LaunchedEffect(drawn) {
    if (withTimeoutOrNull(5000) { drawn.await() } == null) {
      latest(null)
      return@LaunchedEffect
    }
    withFrameNanos {}
    try {
      val image = layer.toImageBitmap().asAndroidBitmap()
      latest(
          withContext(Dispatchers.IO) {
            storeImage(context, image.copy(Bitmap.Config.ARGB_8888, false))
          },
      )
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      latest(null)
    }
  }
}

internal class WidgetPin(
    val waiting: Boolean,
    private val request: (WidgetSpec, WidgetSize, RemoteViews?) -> Unit,
) {
  operator fun invoke(
      spec: WidgetSpec,
      size: WidgetSize = WidgetSize.SQUARE,
      preview: RemoteViews? = null,
  ) = request(spec, size, preview)
}

@Composable
internal fun rememberWidgetPin(onInstancesChanged: () -> Unit): WidgetPin {
  val context = LocalContext.current
  var pending by rememberSaveable { mutableStateOf<String?>(null) }
  var help by rememberSaveable { mutableStateOf(false) }
  val instancesChanged by rememberUpdatedState(onInstancesChanged)
  val preferences = remember(context) { context.widgets }
  DisposableEffect(preferences, pending) {
    fun checkConfirmation() {
      if (pending != null && preferences.getString("confirmed", null) == pending) {
        pending = null
        help = false
        instancesChanged()
        Toast.makeText(context, "已添加到桌面", Toast.LENGTH_SHORT).show()
      }
    }
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
      if (key == "confirmed") checkConfirmation()
    }
    preferences.registerOnSharedPreferenceChangeListener(listener)
    checkConfirmation()
    onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
  }
  var previousIds by rememberSaveable { mutableStateOf(intArrayOf()) }
  var unlinked by rememberSaveable { mutableIntStateOf(0) }
  LaunchedEffect(pending) {
    val token = pending ?: return@LaunchedEffect
    delay(5000)
    val before = previousIds
    val current =
        withContext(Dispatchers.IO) {
          pendingWidgets(before, widgetIds(context), context::isWidgetConfigured).size
        }
    if (pending == token) {
      unlinked = current
      help = true
      if (current > 0) instancesChanged()
    }
  }
  fun dismissHelp() {
    help = false
    pending = null
  }
  val message =
      when {
        unlinked > 0 -> "发现 $unlinked 个新增的待关联组件"
        pending == null -> "请从桌面添加"
        else -> "还没有收到桌面确认"
      }
  GlassDialog(
      show = help,
      title = message,
      summary =
          if (unlinked > 0) "无需重复添加。请在设置的桌面小部件中选择待关联组件，确认事项后点右上角保存。"
          else "如果桌面上已经有组件，无需重复添加。$MANUAL_PIN",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = ::dismissHelp,
  ) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      GlassDialogButton(
          onClick = {
            dismissHelp()
            instancesChanged()
          },
          role = GlassDialogButtonRole.Primary,
          modifier = Modifier.fillMaxWidth().testTag("pin.help.close"),
      ) {
        Text(if (unlinked > 0) "查看待关联组件" else "知道了")
      }
    }
  }
  return WidgetPin(pending != null) { spec, size, preview ->
    if (pending == null && !help) {
      previousIds = widgetIds(context)
      unlinked = 0
      pending = requestWidget(context, spec, size, preview)
      if (pending == null) help = true
      else Toast.makeText(context, "已向桌面发送请求，请在系统弹窗中确认", Toast.LENGTH_SHORT).show()
    }
  }
}

@Composable
internal fun WidgetSettings(
    data: Snapshot,
    initialEvent: String?,
    configuration: WidgetConfiguration?,
    tab: Int,
    back: () -> Unit,
    edit: (Event) -> Unit,
) {
  val context = LocalContext.current
  val app = context.applicationContext
  val scope = rememberCoroutineScope()
  val events = remember(data.events) { data.events.filter { it.state == State.ACTIVE } }
  val sample = remember {
    com.suiyu.domain.Event(
        title = "相遇的日子",
        date = java.time.LocalDate.now().minusDays(100).toString(),
    )
  }
  val fixedId = configuration?.id
  var encoded by
      rememberSaveable(initialEvent, fixedId) {
        val draft = fixedId?.let { app.configuredWidget(it) } ?: widgetDraft(initialEvent)
        mutableStateOf(Json.encodeToString(draft))
      }
  val spec = remember(encoded) { Json.decodeFromString<WidgetSpec>(encoded) }
  fun change(next: WidgetSpec) {
    encoded = Json.encodeToString(next)
  }
  var size by rememberSaveable { mutableIntStateOf(WidgetSize.SQUARE.ordinal) }
  var version by remember { mutableIntStateOf(0) }
  var status by remember { mutableStateOf("") }
  var target by rememberSaveable(fixedId) { mutableIntStateOf(fixedId ?: 0) }
  var busy by remember { mutableStateOf(false) }
  LifecycleResumeEffect(Unit) {
    version++
    onPauseOrDispose {}
  }
  val instances =
      remember(version, fixedId) {
        if (fixedId == null) widgetIds(app).toList() else listOf(fixedId)
      }
  val pin = rememberWidgetPin { version++ }
  val event = events.find { it.id == spec.event }
  val backgroundKey = event.backgroundKey()
  fun refresh(id: Int?) {
    if (busy) return
    busy = true
    scope.launch {
      try {
        withContext(Dispatchers.IO) {
          if (id != null) {
            check(id in widgetIds(app))
            app.saveWidget(
                id,
                spec.copy(
                    photo = backgroundKey,
                    rendered = spec.rendered.takeIf { spec.photo == backgroundKey },
                ),
            )
          }
          synchronize(app)
        }
        if (configuration != null && id == configuration.id) {
          configuration.saved()
          return@launch
        }
        version++
        status = if (id == null) "已刷新桌面组件" else "已更新组件 #$id"
        Toast.makeText(context, status, Toast.LENGTH_SHORT).show()
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        status = "请检查组件是否仍在桌面，然后重试"
      } finally {
        busy = false
      }
    }
  }
  val preset = WidgetSize.entries[size]
  val measured =
      remember(target, version) {
        if (target == 0) null
        else
            widgetSize(app, target)?.let {
              widgetDimensions(
                  android.appwidget.AppWidgetManager.getInstance(app).getAppWidgetOptions(target),
                  it,
              )
            }
      }
  val width = measured?.first ?: preset.columns * 72
  val height = measured?.second ?: preset.rows * 72
  // 内置插画在组件渲染时按尺寸实时绘制并模糊，只有照片才需要在编辑页烘焙模糊缓存图。
  val builtInBackground =
      backgroundKey != null && (backgroundKey.startsWith("art:") || backgroundKey == "sunset")
  val needsBlur =
      backgroundKey != null &&
          !builtInBackground &&
          spec.strength > 0 &&
          (spec.rendered == null || spec.photo != backgroundKey)
  val ready = !needsBlur
  val alarm = remember { context.getSystemService(android.app.AlarmManager::class.java) }
  val exactAllowed = remember(version) { alarm.canScheduleExactAlarms() }
  // 保留最近一次完成的预览帧，直到新帧渲染完成再替换，避免每次调整圆角、不透明度或模糊时闪白。
  var shot by remember { mutableStateOf<Pair<RemoteViews, ImageBitmap>?>(null) }
  LaunchedEffect(spec, width, height, events, version) {
    val content = widgetItems(events.ifEmpty { listOf(sample) }, Instant.now())
    val views = withContext(Dispatchers.IO) { widgetViews(app, content, width, height, spec) }
    val rendered = renderWidgetShot(context, views, spec, width, height)
    shot = views to rendered
  }
  val canApply =
      ready &&
          !busy &&
          !pin.waiting &&
          (target == 0 || measured != null) &&
          (spec.event == GROUP || event != null)
  SecondaryPage(
      if (target == 0) "桌面小部件" else "编辑小部件",
      data.prefs,
      tab,
      back = back,
      actions = {
        if (target != 0)
            SaveAction(if (busy) "保存中" else "保存到桌面", "update$target", canApply) { refresh(target) }
      },
  ) {
    Panel {
      Box(
          Modifier.fillMaxWidth().heightIn(min = 156.dp).padding(vertical = 8.dp),
          contentAlignment = Alignment.Center,
      ) {
        Box(Modifier.size(width.dp, height.dp), contentAlignment = Alignment.Center) {
          if (needsBlur)
              key(backgroundKey, spec.strength, width, height, target) {
                BlurPhoto(
                    requireNotNull(backgroundKey),
                    spec.strength,
                    event,
                    width,
                    height,
                    spec.radius,
                ) { result ->
                  if (result == null) {
                    status = "背景模糊处理失败，已恢复原图"
                    change(spec.copy(blurPercent = 0, rendered = null))
                  } else change(spec.copy(photo = backgroundKey, rendered = result))
                }
              }
          shot?.let { (_, snapshot) ->
            Image(
                snapshot,
                "桌面组件预览 · ${sizes[size]}",
                Modifier.fillMaxSize().testTag("widget.preview"),
                contentScale = ContentScale.Fit,
            )
          }
          if (shot == null) Hint("正在准备预览…", Modifier.padding(16.dp))
        }
      }
      if (target == 0)
          Options(sizes, size, "previewSize") {
            if (size != it && spec.strength > 0) change(spec.copy(rendered = null))
            size = it
          }
      Caption(
          when {
            events.isEmpty() -> "示例预览 · 添加事项后才会显示真实天数"
            target == 0 -> "选择添加尺寸，实际占用格数由桌面决定。"
            measured == null -> "组件已移除，请返回桌面重新添加。"
            else -> "按当前桌面尺寸预览 · 长按桌面组件可调整大小"
          },
      )
    }
    if (status.isNotEmpty()) Hint(status)
    if (fixedId == null && instances.isNotEmpty())
        MenuPanel {
          val ids = listOf(0) + instances
          val labels =
              remember(instances, events, version) {
                ids.map { id ->
                  if (id == 0) return@map "新建组件"
                  val saved = app.configuredWidget(id)
                  val name =
                      when {
                        saved == null -> "待关联"
                        saved.event == GROUP -> "最近的日子"
                        else -> events.find { it.id == saved.event }?.title?.take(9) ?: "事项已移除"
                      }
                  "$name · ${widgetSize(app, id)?.label.orEmpty()} #$id"
                }
              }
          GlassDropdownPreference(
              title = "操作对象",
              items = labels,
              selectedIndex = ids.indexOf(target).coerceAtLeast(0),
              backdrop = LocalGlassContentBackdrop.current,
              enabled = !busy && !pin.waiting,
              modifier = Modifier.testTag("widget.target"),
              onSelectedIndexChange = { index ->
                target = ids[index]
                status = ""
                if (target != 0) {
                  val saved = app.configuredWidget(target)
                  change(spec.forTarget(saved))
                  if (saved == null) status = "已保留当前样式。选择关联事项后，点右上角保存。"
                }
              },
          )
        }
    LaunchedEffect(instances) {
      if (fixedId == null && target != 0 && target !in instances) {
        target = 0
        status = "原组件已移除，当前设置可用于新建。"
      }
    }
    Panel {
      SubHeading("显示内容")
      EventSelector(events, spec.event, enabled = !busy && !pin.waiting) { id ->
        if (id != spec.event)
            change(spec.copy(event = id, reversed = false, rendered = null, photo = null))
      }
      if (event != null) {
        Line("编辑事项卡片", event.layout.label, "widget.editStyle") { edit(event) }
        Caption("背景和排版跟随事项。左右布局在宽组件上显示。")
      } else if (spec.event == GROUP) Caption("组合显示最近的日子。选择单个事项即可使用它的背景和排版。")
      Toggle("显示事项标题", spec.title, "hide") { change(spec.copy(title = it)) }
      Toggle("点击切换正数和倒数", spec.toggle, "widget.flip") {
        change(spec.copy(toggle = it, reversed = false))
      }
      Caption("最后 24 小时由桌面实时倒计时。支持双向计数的事项可轻触切换，其他事项轻触打开应用。")
    }
    Panel {
      SubHeading("卡片外观")
      if (backgroundKey != null)
          Adjust("背景图模糊", spec.strength, 100, "%") {
            if (it != spec.strength)
                change(spec.copy(blurPercent = it, photo = backgroundKey, rendered = null))
          }
      else Caption("纯色背景无需模糊。切换到插画或照片后可调整模糊度。")
      Toggle("自定义文字颜色", spec.customInk, "widget.customInk") { change(spec.copy(customInk = it)) }
      Reveal(spec.customInk) { TintPicker("文字颜色", spec.ink) { change(spec.copy(ink = it)) } }
      Adjust("卡片圆角", spec.radius, 40, " dp") { change(spec.copy(radius = it)) }
      Adjust("背景不透明度", spec.opacity, 100, "%") { change(spec.copy(opacity = it)) }
    }
    if (target == 0) {
      val button =
          when {
            busy -> "刷新中…"
            pin.waiting -> "等待桌面确认…"
            needsBlur -> "正在处理背景…"
            else -> "添加 ${preset.label} 到桌面"
          }
      Action(
          button,
          "pinWidget",
          true,
          Modifier.fillMaxWidth(),
          enabled = canApply && shot != null,
      ) {
        pin(spec, preset, shot?.first)
      }
      Caption("没有出现添加提示时，可从桌面的安卓小部件列表添加。")
    } else if (measured == null) Hint("此组件已移除，请返回桌面重新添加。")
    if (fixedId == null && instances.isNotEmpty())
        Panel {
          val last = app.widgets.getLong("updated", 0L)
          Hint(
              if (last == 0L) "等待首次刷新"
              else
                  "上次刷新 · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(last))}",
          )
          Line("立即刷新", "全部组件", "widget.refresh") { refresh(null) }
          Caption("若跨日后仍未更新，请在系统设置中允许岁予自启动和后台运行。")
          if (!exactAllowed)
              Line("倒计时到点刷新", "允许准点闹钟", "widget.alarm") {
                try {
                  context.startActivity(
                      android.content.Intent(
                          android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                          android.net.Uri.parse("package:${context.packageName}"),
                      ),
                  )
                } catch (_: android.content.ActivityNotFoundException) {
                  status = "请在系统设置中允许闹钟和提醒。"
                } catch (_: SecurityException) {
                  status = "请在系统设置中允许闹钟和提醒。"
                }
              }
        }
  }
}
