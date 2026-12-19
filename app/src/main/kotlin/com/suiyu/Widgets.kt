package com.suiyu

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import androidx.work.*
import com.suiyu.domain.*
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val GROUP = "group"
private const val PINNED = "com.suiyu.widget.ADDED"
private const val FLIP = "com.suiyu.widget.FLIP"
private const val WATCH = "day-widget-check"
internal val Context.widgets
  get() = getSharedPreferences("widgets", Context.MODE_PRIVATE)

// 2×2 尺寸由基类 DayWidget 直接提供，其余尺寸各用独立 Provider。
class DayWidget11 : DayWidget()

class DayWidget12 : DayWidget()

class DayWidget21 : DayWidget()

class DayWidget41 : DayWidget()

class DayWidget42 : DayWidget()

class DayWidget43 : DayWidget()

internal enum class WidgetSize(
    val columns: Int,
    val rows: Int,
    val provider: Class<out DayWidget>,
) {
  SMALL(1, 1, DayWidget11::class.java),
  TALL(1, 2, DayWidget12::class.java),
  SHORT(2, 1, DayWidget21::class.java),
  SQUARE(2, 2, DayWidget::class.java),
  STRIP(4, 1, DayWidget41::class.java),
  WIDE(4, 2, DayWidget42::class.java),
  LARGE(4, 3, DayWidget43::class.java);

  val label
    get() = "$columns×$rows"

  fun component(c: Context) = ComponentName(c, provider)
}

internal fun widgetSize(c: Context, id: Int): WidgetSize? {
  if (id <= 0) return null
  val component = AppWidgetManager.getInstance(c).getAppWidgetInfo(id)?.provider ?: return null
  return WidgetSize.entries.find { it.component(c) == component }
}

internal fun widgetIds(c: Context): IntArray {
  val manager = AppWidgetManager.getInstance(c)
  return WidgetSize.entries
      .flatMap { manager.getAppWidgetIds(it.component(c)).asList() }
      .sorted()
      .toIntArray()
}

fun hasWidgets(c: Context) = widgetIds(c).isNotEmpty()

@Serializable
internal data class WidgetSpec(
    val event: String = GROUP,
    val title: Boolean = false,
    val layout: Int = 0,
    val paper: Int = 0xffffe5d6.toInt(),
    val ink: Int = 0xff632e2b.toInt(),
    val photo: String? = null,
    val image: Boolean = false,
    val rendered: String? = null,
    val radius: Int = 24,
    val opacity: Int = 100,
    val blurPercent: Int = 0,
    val toggle: Boolean = true,
    val reversed: Boolean = false,
    val sunset: Boolean = true,
    val customInk: Boolean = false,
) {
  val strength: Int
    get() = blurPercent.coerceIn(0, 100)
}

internal fun blurRadius(percent: Int): Float {
  val fraction = percent.coerceIn(0, 100) / 100f
  return 16f * fraction * fraction
}

internal fun Context.isWidgetConfigured(id: Int) = widgets.contains("spec.$id")

internal fun Context.configuredWidget(id: Int): WidgetSpec? =
    if (isWidgetConfigured(id)) widgetSpec(id) else null

// 没有系统确认时只提示新出现的未配置实例，不能根据数量猜测用户选择了哪一个。
internal fun pendingWidgets(
    before: IntArray,
    current: IntArray,
    configured: (Int) -> Boolean,
): List<Int> {
  val existing = before.toSet()
  return current.distinct().filter { it > 0 && it !in existing && !configured(it) }
}

internal fun widgetDraft(eventId: String?): WidgetSpec =
    if (eventId == null) WidgetSpec() else WidgetSpec(event = eventId, title = true)

internal fun WidgetSpec.forTarget(saved: WidgetSpec?): WidgetSpec = saved ?: this

internal fun Context.widgetSpec(id: Int): WidgetSpec {
  val encoded = widgets.getString("spec.$id", null) ?: return WidgetSpec()
  return runCatching { Json.decodeFromString<WidgetSpec>(encoded) }.getOrDefault(WidgetSpec())
}

internal fun Context.saveWidget(id: Int, spec: WidgetSpec) {
  widgets.edit().putString("spec.$id", Json.encodeToString(spec)).apply()
}

open class DayWidget : AppWidgetProvider() {
  override fun onReceive(context: Context, intent: Intent) {
    val id =
        intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
    when (intent.action) {
      PINNED -> {
        val encoded = intent.getStringExtra("spec") ?: return
        if (widgetSize(context, id) == null) {
          android.util.Log.w("DayWidget", "固定回调未提供可用实例，请手动关联")
          return
        }
        // 部分桌面回调较晚，不能覆盖用户在等待期间手动关联的事项。
        if (context.isWidgetConfigured(id)) return
        val spec =
            try {
              Json.decodeFromString<WidgetSpec>(encoded)
            } catch (_: IllegalArgumentException) {
              return
            }
        context.saveWidget(id, spec)
        context.widgets.edit().putString("confirmed", intent.identifier).apply()
        refresh(context)
      }
      FLIP -> {
        if (widgetSize(context, id) == null) return
        val spec = context.widgetSpec(id)
        if (!spec.toggle) return
        context.saveWidget(id, spec.copy(reversed = !spec.reversed))
        refresh(context)
      }
      else -> super.onReceive(context, intent)
    }
  }

  override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) =
      refresh(context)

  override fun onAppWidgetOptionsChanged(
      c: Context,
      m: AppWidgetManager,
      id: Int,
      options: Bundle,
  ) = refresh(c)

  override fun onDeleted(context: Context, appWidgetIds: IntArray) {
    val editor = context.widgets.edit()
    for (id in appWidgetIds) editor.remove("spec.$id")
    editor.apply()
  }

  override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
    val specs = oldWidgetIds.map { context.widgetSpec(it) }
    onDeleted(context, oldWidgetIds)
    newWidgetIds.zip(specs).forEach { (id, spec) -> context.saveWidget(id, spec) }
  }

  override fun onDisabled(context: Context) {
    if (!hasWidgets(context)) WorkManager.getInstance(context).cancelUniqueWork(WATCH)
    refresh(context)
  }
}

internal const val MANUAL_PIN = "长按桌面空白处 → 添加小部件 → 搜索 → 安卓小部件，找到岁予并选择尺寸。在编辑页关联事项后保存。"

internal fun requestWidget(
    c: Context,
    spec: WidgetSpec,
    size: WidgetSize,
    preview: RemoteViews?,
): String? {
  val manager = AppWidgetManager.getInstance(c)
  val provider = size.component(c)
  // 系统需填入实例 ID。显式、一次性且每次不同的回调，不把配置广播给所有未配置实例。
  val intent =
      Intent(c, DayWidget::class.java)
          .setAction(PINNED)
          .setIdentifier(UUID.randomUUID().toString())
          .putExtra("spec", Json.encodeToString(spec))
  val callback =
      PendingIntent.getBroadcast(
          c,
          0,
          intent,
          PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_MUTABLE,
      )
  val accepted =
      try {
        val supported = manager.isRequestPinAppWidgetSupported
        // 小米组件商店详情只适用于审核上架的组件。这里使用原生固定协议。
        val extras =
            Bundle().apply {
              if (preview != null) putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview)
            }
        val requested = supported && manager.requestPinAppWidget(provider, extras, callback)
        android.util.Log.i("DayWidget", "固定组件：桌面支持=$supported，请求受理=$requested")
        requested
      } catch (e: RuntimeException) {
        android.util.Log.w("DayWidget", "固定组件请求异常：${e.javaClass.simpleName}")
        false
      }
  if (!accepted) callback.cancel()
  return intent.identifier.takeIf { accepted }
}

private fun isXiaomi() =
    Build.MANUFACTURER.equals("Xiaomi", true) ||
        Build.BRAND.lowercase() in setOf("xiaomi", "redmi", "poco")

internal fun editWidgetIntent(c: Context, id: Int): PendingIntent =
    PendingIntent.getActivity(
        c,
        id,
        Intent(c, WidgetConfigureActivity::class.java)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

internal fun flipIntent(c: Context, id: Int): PendingIntent =
    PendingIntent.getBroadcast(
        c,
        id,
        Intent(c, DayWidget::class.java)
            .setAction(FLIP)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

internal fun widgetItems(active: List<Event>, now: Instant) =
    active.map { it to it.summary(it.today(now)) }.sortedBy { it.second.next ?: LocalDate.MAX }

internal fun widgetDimensions(options: Bundle, preset: WidgetSize): Pair<Int, Int> {
  val reported =
      options
          .getParcelableArrayList(
              AppWidgetManager.OPTION_APPWIDGET_SIZES,
              android.util.SizeF::class.java,
          )
          ?.filter { it.width > 0 && it.height > 0 && it.width.isFinite() && it.height.isFinite() }
  val portrait = reported?.minByOrNull { it.width }
  if (portrait != null)
      return portrait.width.toInt().coerceIn(40, 1024) to portrait.height.toInt().coerceIn(40, 1024)
  fun dimension(key: String, cells: Int) =
      (options.getInt(key).takeIf { it > 0 } ?: (cells * 72)).coerceIn(40, 1024)
  return dimension(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, preset.columns) to
      dimension(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, preset.rows)
}

private fun publishEditLink(c: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
  if (!isXiaomi()) return
  val link =
      Uri.Builder()
          .scheme("suiyu")
          .authority(c.packageName)
          .path("/widget/edit")
          .appendQueryParameter("miuiWidgetId", id.toString())
          .build()
          .toString()
  // updateAppWidgetOptions 可能再次触发尺寸广播；每个实例仅在地址变化时写入。
  if (options.getString("miuiEditUri") == link) return
  try {
    manager.updateAppWidgetOptions(id, Bundle().apply { putString("miuiEditUri", link) })
  } catch (error: RuntimeException) {
    android.util.Log.w("DayWidget", "桌面未接受编辑链接：${error.javaClass.simpleName}")
  }
}

fun renderWidgets(c: Context, active: List<Event>): Instant {
  val manager = AppWidgetManager.getInstance(c)
  val now = Instant.now()
  val items = widgetItems(active, now)
  var refreshAt = Instant.MAX
  var failed = false
  for (id in widgetIds(c)) {
    try {
      val options = manager.getAppWidgetOptions(id)
      val preset = widgetSize(c, id) ?: continue
      val (width, height) = widgetDimensions(options, preset)
      publishEditLink(c, manager, id, options)
      val spec = c.widgetSpec(id)
      val selected =
          if (spec.event == GROUP) items.take(5) else items.filter { it.first.id == spec.event }
      for ((event, summary) in selected) {
        val clock = event.clock(now, spec.reversed, summary)
        clock.nextRefresh(now)?.let { refreshAt = minOf(refreshAt, it) }
      }
      manager.updateAppWidget(id, widgetViews(c, items, width, height, spec, id, now))
    } catch (e: RuntimeException) {
      failed = true
      android.util.Log.w("DayWidget", "桌面组件 $id 更新失败", e)
    }
  }
  check(!failed) { "部分组件未刷新" }
  c.widgets.edit().putLong("updated", System.currentTimeMillis()).apply()
  return refreshAt
}

internal fun ensureWidgetWork(c: Context) {
  val job =
      PeriodicWorkRequestBuilder<WidgetCheck>(1, TimeUnit.HOURS)
          .setInitialDelay(1, TimeUnit.HOURS)
          .build()
  WorkManager.getInstance(c).enqueueUniquePeriodicWork(WATCH, ExistingPeriodicWorkPolicy.KEEP, job)
}

class WidgetCheck(c: Context, params: WorkerParameters) : CoroutineWorker(c, params) {
  override suspend fun doWork(): Result =
      withContext(Dispatchers.IO) {
        try {
          if (hasWidgets(applicationContext)) synchronize(applicationContext)
          Result.success()
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {
          Result.retry()
        }
      }
}
