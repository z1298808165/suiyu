package com.suiyu

import android.content.Context
import android.graphics.*
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.suiyu.domain.*
import java.io.File
import kotlin.math.roundToInt

internal fun widgetPhoto(c: Context, key: String?): Bitmap? {
  if (key == null || !key.matches(Regex("[a-f0-9]{64}"))) return null
  val path = File(c.store.media, key).path
  val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  BitmapFactory.decodeFile(path, options)
  options.inJustDecodeBounds = false
  while (
      maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > 1024
  ) {
    options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
  }
  return BitmapFactory.decodeFile(path, options)
}

internal fun Event?.backgroundKey(): String? =
    when {
      this == null -> "sunset"
      photo != null -> photo
      solidColor != null -> null
      else -> "art:$art"
    }

internal fun panel(
    c: Context,
    spec: WidgetSpec,
    width: Int,
    height: Int,
    event: Event?,
    raw: Boolean = false,
): Bitmap {
  // 按组件实际像素尺寸烘焙背景，上限放宽到 1536px：大尺寸组件不会被 640px 上限拉伸变糊。
  val scale = minOf(c.resources.displayMetrics.density, 1536f / maxOf(width, height))
  val w = (width * scale).roundToInt().coerceAtLeast(1)
  val h = (height * scale).roundToInt().coerceAtLeast(1)
  val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)
  val paint =
      Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        color = event?.cardPaper()?.toArgb() ?: spec.paper
      }
  val source = event.backgroundKey()
  // 内置插画（含 sunset）由代码绘制，不是固定图片；无论是否加模糊，都按当前组件尺寸重新绘制。
  val builtIn = source == null || source == "sunset" || source.startsWith("art:")
  val cached =
      if (!raw && !builtIn && spec.photo == source && spec.strength > 0)
          widgetPhoto(c, spec.rendered)
      else null
  val image = cached ?: widgetPhoto(c, event?.photo)
  if (image != null) {
    val zoom = maxOf(w.toFloat() / image.width, h.toFloat() / image.height)
    val crop =
        Matrix().apply {
          setScale(zoom, zoom)
          postTranslate((w - image.width * zoom) / 2, (h - image.height * zoom) / 2)
        }
    paint.shader =
        BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
          setLocalMatrix(crop)
        }
  }
  val radius = spec.radius.coerceIn(0, 40) * scale
  canvas.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, paint)
  if (event != null && image == null && event.solidColor == null) {
    canvas.save()
    canvas.clipPath(
        Path().apply {
          addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, Path.Direction.CW)
        },
    )
    CanvasDrawScope().draw(
        Density(scale),
        LayoutDirection.Ltr,
        androidx.compose.ui.graphics.Canvas(canvas),
        Size(w.toFloat(), h.toFloat()),
    ) {
      motif(event.art)
    }
    if (!raw) {
      val tone = if (Color.luminance(spec.ink) < .45f) 255 else 0
      if (event.festive) {
        val colors =
            intArrayOf(0x10, 0x94, 0x94, 0x10).map { Color.argb(it, tone, tone, tone) }.toIntArray()
        paint.shader =
            LinearGradient(
                0f,
                0f,
                0f,
                h.toFloat(),
                colors,
                floatArrayOf(0f, .30f, .70f, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawPaint(paint)
      } else canvas.drawColor(Color.argb(0x60, tone, tone, tone))
    }
    canvas.restore()
  }
  if (event == null && spec.sunset && image == null) {
    val clip =
        Path().apply {
          addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, Path.Direction.CW)
        }
    canvas.clipPath(clip)
    paint.shader =
        LinearGradient(
            0f,
            0f,
            w.toFloat(),
            h.toFloat(),
            0xfffff4e7.toInt(),
            0xffffc5a8.toInt(),
            Shader.TileMode.CLAMP,
        )
    canvas.drawPaint(paint)
    paint.shader = null
    val r = minOf(w, h) * .106f
    val x = w * .76f
    val y = h * .77f
    paint.color = 0x44fff8d5
    canvas.drawCircle(x, y, r * 1.48f, paint)
    paint.color = 0xfffff1bd.toInt()
    canvas.drawCircle(x, y, r, paint)
    fun hill(start: Float, peak: Float, end: Float, color: Int) {
      paint.color = color
      canvas.drawPath(
          Path().apply {
            moveTo(0f, h * start)
            cubicTo(w * .35f, h * peak, w * .62f, h * 1.02f, w.toFloat(), h * end)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            close()
          },
          paint,
      )
    }
    hill(.91f, .70f, .65f, 0x77e58e76)
    hill(.83f, .95f, .77f, 0x77bc7775)
    hill(.96f, .79f, .92f, 0x669a6374)
  }
  if (image != null && !raw) {
    paint.shader =
        LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat(),
            intArrayOf(0x22000000, 0x66000000),
            null,
            Shader.TileMode.CLAMP,
        )
    if (Color.luminance(spec.ink) < .45f)
        paint.shader =
            LinearGradient(
                0f,
                0f,
                0f,
                h.toFloat(),
                0x55ffffff,
                0x99ffffff.toInt(),
                Shader.TileMode.CLAMP,
            )
    canvas.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, paint)
  }
  // 内置插画的模糊直接作用在按当前尺寸重绘的位图上，尺寸/宽高比变化时自动适配，不套用其他尺寸的缓存图。
  if (
      !raw &&
          builtIn &&
          source != null &&
          spec.strength > 0 &&
          (spec.photo == null || spec.photo == source)
  ) {
    blurBitmap(bitmap, blurRadius(spec.strength) * scale)
  }
  return bitmap
}

/** 可分离均值模糊（三遍近似高斯），用于内置插画随组件尺寸自适应模糊。 */
private fun blurBitmap(bitmap: Bitmap, radius: Float) {
  val r = (radius * 0.5f).roundToInt().coerceAtLeast(1)
  val w = bitmap.width
  val h = bitmap.height
  if (w < 3 || h < 3) return
  val pixels = IntArray(w * h)
  bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
  val temp = IntArray(w * h)
  repeat(3) {
    boxBlur(pixels, temp, w, h, r, horizontal = true)
    boxBlur(temp, pixels, w, h, r, horizontal = false)
  }
  bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
}

private fun boxBlur(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
  val window = 2 * r + 1
  if (horizontal) {
    for (y in 0 until h) {
      val row = y * w
      var a = 0
      var red = 0
      var green = 0
      var blue = 0
      for (i in -r..r) {
        val p = src[row + i.coerceIn(0, w - 1)]
        a += p ushr 24 and 0xFF
        red += p shr 16 and 0xFF
        green += p shr 8 and 0xFF
        blue += p and 0xFF
      }
      for (x in 0 until w) {
        dst[row + x] =
            ((a / window) shl 24) or
                ((red / window) shl 16) or
                ((green / window) shl 8) or
                (blue / window)
        val out = src[row + (x - r).coerceAtLeast(0)]
        val inn = src[row + (x + r + 1).coerceAtMost(w - 1)]
        a += (inn ushr 24 and 0xFF) - (out ushr 24 and 0xFF)
        red += (inn shr 16 and 0xFF) - (out shr 16 and 0xFF)
        green += (inn shr 8 and 0xFF) - (out shr 8 and 0xFF)
        blue += (inn and 0xFF) - (out and 0xFF)
      }
    }
  } else {
    for (x in 0 until w) {
      var a = 0
      var red = 0
      var green = 0
      var blue = 0
      for (i in -r..r) {
        val p = src[i.coerceIn(0, h - 1) * w + x]
        a += p ushr 24 and 0xFF
        red += p shr 16 and 0xFF
        green += p shr 8 and 0xFF
        blue += p and 0xFF
      }
      for (y in 0 until h) {
        dst[y * w + x] =
            ((a / window) shl 24) or
                ((red / window) shl 16) or
                ((green / window) shl 8) or
                (blue / window)
        val out = src[(y - r).coerceAtLeast(0) * w + x]
        val inn = src[(y + r + 1).coerceAtMost(h - 1) * w + x]
        a += (inn ushr 24 and 0xFF) - (out ushr 24 and 0xFF)
        red += (inn shr 16 and 0xFF) - (out shr 16 and 0xFF)
        green += (inn shr 8 and 0xFF) - (out shr 8 and 0xFF)
        blue += (inn and 0xFF) - (out and 0xFF)
      }
    }
  }
}

internal fun Pair<Event, Summary>.canReverse() =
    first.kind != Kind.PROGRESS &&
        !first.unknownYear &&
        second.next != null &&
        second.other != "尚未开始"

private val countDigits = Regex("[0-9]+")

// 只在每行计数后缀中查找数字，标题里的年份和序号保持原字号。
internal fun countRanges(text: String, counts: List<String>): List<IntRange> {
  var start = 0
  return text.split('\n').mapIndexedNotNull { index, line ->
    val count = counts.getOrNull(index).orEmpty()
    val offset = start + line.length - count.length
    start += line.length + 1
    if (!line.endsWith(count)) return@mapIndexedNotNull null
    countDigits.find(count)?.range?.let { (offset + it.first)..(offset + it.last) }
  }
}

internal fun highlight(text: String, counts: List<String>, factor: Float): CharSequence =
    SpannableString(text).apply {
      for (range in countRanges(text, counts)) {
        setSpan(
            RelativeSizeSpan(factor),
            range.first,
            range.last + 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        setSpan(
            StyleSpan(Typeface.BOLD),
            range.first,
            range.last + 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
      }
    }

private fun RemoteViews.countdown(
    view: Int,
    clock: EventClock,
    now: java.time.Instant,
    ink: Int,
    size: Float,
) {
  val millis = requireNotNull(clock.goal).toInstant().toEpochMilli() - System.currentTimeMillis()
  // Chronometer formats HH:MM:SS or MM:SS locally. A stale unit suffix is misleading if the host
  // delays a refresh.
  val format =
      when {
        size < 18f -> "%s"
        clock.remaining(now) <= 60 -> "剩余 %s"
        else -> "%s"
      }
  setTextViewTextSize(view, TypedValue.COMPLEX_UNIT_SP, size)
  setTextColor(view, ink)
  setChronometerCountDown(view, true)
  setChronometer(view, android.os.SystemClock.elapsedRealtime() + millis + 999, format, true)
}

internal fun widgetViews(
    c: Context,
    items: List<Pair<Event, Summary>>,
    width: Int,
    height: Int,
    spec: WidgetSpec,
    id: Int? = null,
    now: java.time.Instant = java.time.Instant.now(),
): RemoteViews {
  val pair =
      if (spec.event == GROUP) items.firstOrNull() else items.find { it.first.id == spec.event }
  val font = c.resources.configuration.fontScale
  val tiny = width / font < 96 || height / font < 60
  val slim = height / font < 88
  val group = spec.event == GROUP && width / font >= 196 && height / font >= 96 && items.size > 1
  val rows =
      if (group) items.take(((height / font - 30) / 28).toInt().coerceIn(2, 5))
      else listOfNotNull(pair)
  val flip = spec.toggle && rows.any { it.canReverse() }
  val clocks = rows.associate { (e, summary) -> e.id to e.clock(now, spec.reversed, summary) }
  fun timer(item: Pair<Event, Summary>?) =
      item
          ?.let { clocks[it.first.id] }
          ?.takeIf {
            it.countdown && it.event.kind != Kind.PROGRESS && it.remaining(now) in 1..86400
          }
  fun count(item: Pair<Event, Summary>): String {
    val clock = clocks.getValue(item.first.id)
    if (clock.event.time != null || timer(item) != null) return clock.label(now)
    return if (spec.reversed && item.canReverse()) item.second.other else item.second.main
  }
  val dynamicRows = group && rows.any { timer(it) != null }
  val live = if (!group) timer(pair) else null
  val main =
      when {
        pair == null -> if (spec.event == GROUP) "添加事项" else "重新选择"
        group ->
            rows
                .mapIndexed { index, item ->
                  val text = count(item)
                  val available = ((width / font - 32) / 14).toInt() - text.length - 1
                  val name =
                      if (spec.title) item.first.title.take(available.coerceIn(1, 12))
                      else "${index + 1} ·"
                  "$name  $text"
                }
                .joinToString("\n")
        tiny -> count(pair).replace(" ", "").replace("还有", "余").replace("已过", "满")
        else -> count(pair)
      }
  val title = if (group) "我的日子" else pair?.first?.title.orEmpty()
  val event = pair?.first?.takeIf { spec.event != GROUP }
  val layout = event?.layout?.forWidth((width - 32) / font) ?: CardLayout.JOURNAL
  val split = live == null && !tiny && (layout == CardLayout.SPLIT || layout == CardLayout.REVERSE)
  val showTitle =
      spec.title &&
          title.isNotEmpty() &&
          (!tiny || height / font >= 100) &&
          (!group || height / font >= 185) &&
          (!slim || split || height / font >= 68)
  val wide = width / font >= 220 && height / font >= 118
  val titleSize =
      when {
        group -> 16f
        slim && !split -> 15.5f
        tiny -> 14f
        wide -> 19f
        else -> 18f
      }
  val infoSize =
      when {
        slim || width / font < 150 -> 13.5f
        wide -> 15.5f
        else -> 15f
      }
  val info =
      if (tiny || group || (!split && height / font < 112)) ""
      else pair?.first?.cardDate().orEmpty()
  val countId =
      when {
        tiny || group -> R.id.widgetCount
        layout == CardLayout.SPLIT -> R.id.widgetRight
        layout == CardLayout.REVERSE -> R.id.widgetLeft
        layout == CardLayout.POSTER -> R.id.widgetPoster
        else -> R.id.widgetCount
      }
  val ink =
      if (!spec.customInk && event != null) {
        if (event.lightText()) Color.WHITE else 0xff30252a.toInt()
      } else spec.ink
  val gravity =
      when (if (tiny) CardLayout.CENTER else layout) {
        CardLayout.POSTER,
        CardLayout.CENTER -> Gravity.CENTER_HORIZONTAL
        CardLayout.CORNER,
        CardLayout.REVERSE -> Gravity.END
        else -> Gravity.START
      }
  val padding =
      ((if (tiny) 4 else if (width < 160) 10 else 16) * c.resources.displayMetrics.density)
          .roundToInt()
  val size =
      when {
        group -> 14f
        tiny -> minOf(15f, (width - 8f) / (font * main.length.coerceAtLeast(1)))
        slim && !split ->
            minOf(
                if (showTitle) 14f else 16.5f,
                (width - 20f) / (font * main.length.coerceAtLeast(1)),
            )
        split -> minOf(20f, (width - 32f) / (2 * font * main.length.coerceAtLeast(1)))
        else ->
            minOf(
                if (layout == CardLayout.POSTER) 22f else 19f,
                (width - 22f) / (font * main.length.coerceAtLeast(1)),
            )
      }.coerceAtLeast(10f)
  // day_widget 与 day_widget_v2 内容保持一致并交替使用：每次样式/字号调整切换一次布局 ID，
  // 让桌面把它当作新布局整棵重建已有小部件的视图，避免已有实例沿用此前样式不刷新。
  return RemoteViews(c.packageName, R.layout.day_widget).apply {
    // RemoteViews clips after the launcher has measured the ImageView. Never rescale a baked
    // corner.
    setViewOutlinePreferredRadius(
        R.id.widgetPaper,
        spec.radius.coerceIn(0, 40).toFloat(),
        TypedValue.COMPLEX_UNIT_DIP,
    )
    setImageViewBitmap(
        R.id.widgetPaper,
        panel(c, spec.copy(ink = ink, radius = 0), width, height, event),
    )
    setInt(R.id.widgetPaper, "setImageAlpha", spec.opacity.coerceIn(0, 100) * 255 / 100)
    val tall =
        live == null && !tiny && !group && layout == CardLayout.JOURNAL && height / font >= 170
    val base = if (event == null && spec.sunset && !tiny && !slim && !group) .18f else .06f
    val lower = (height * base * c.resources.displayMetrics.density).roundToInt()
    setViewPadding(R.id.widgetBody, padding, if (tall) padding * 2 else padding / 2, padding, lower)
    setInt(
        R.id.widgetBody,
        "setGravity",
        if (layout == CardLayout.CORNER && !tiny) Gravity.BOTTOM else Gravity.CENTER_VERTICAL,
    )
    for (view in listOf(R.id.widgetTitle, R.id.widgetInfo)) {
      setTextColor(view, ink)
      setInt(view, "setGravity", gravity)
    }
    setTextViewText(R.id.widgetTitle, if (showTitle) title else "")
    setTextViewTextSize(R.id.widgetTitle, TypedValue.COMPLEX_UNIT_SP, titleSize)
    setViewVisibility(R.id.widgetTitle, if (showTitle) View.VISIBLE else View.GONE)
    for (view in listOf(R.id.widgetCount, R.id.widgetLeft, R.id.widgetRight, R.id.widgetPoster)) {
      setViewVisibility(view, if (view == countId) View.VISIBLE else View.GONE)
      if (view != countId) setTextViewText(view, "")
    }
    setTextColor(countId, ink)
    setInt(
        countId,
        "setGravity",
        if (split) {
          if (layout == CardLayout.SPLIT) Gravity.END else Gravity.START
        } else gravity,
    )
    // 小部件内数字略微收一点强调幅度，避免数字压过标题与日期。
    val emphasis = countScale(split, tiny, group) * 0.9f
    val counts = if (group) rows.map(::count) else listOf(main)
    setTextViewText(countId, highlight(main, counts, emphasis))
    setInt(countId, "setMaxLines", if (group) rows.size else if (height >= 100) 2 else 1)
    setTextViewTextSize(countId, TypedValue.COMPLEX_UNIT_SP, size)
    val gap =
        when {
          slim -> 0
          tall -> (height * .10f * c.resources.displayMetrics.density).roundToInt()
          else -> (padding * 0.45f).roundToInt()
        }
    val infoGap = (padding * 0.45f).roundToInt()
    setViewPadding(
        countId,
        0,
        if (showTitle && !split) gap else 0,
        0,
        if (info.isEmpty() || split) 0 else infoGap,
    )
    setTextViewText(R.id.widgetInfo, info)
    setTextViewTextSize(R.id.widgetInfo, TypedValue.COMPLEX_UNIT_SP, infoSize)
    // 左右分栏时标题与日期相邻在同一列，补上两者的上下间距。
    setViewPadding(R.id.widgetInfo, 0, if (split && showTitle) infoGap else 0, 0, 0)
    setViewVisibility(R.id.widgetInfo, if (info.isBlank()) View.GONE else View.VISIBLE)
    val configured = id == null || c.isWidgetConfigured(id)
    setViewVisibility(R.id.widgetTimer, View.GONE)
    setChronometer(R.id.widgetTimer, 0, null, false)
    setViewVisibility(R.id.widgetRows, View.GONE)
    removeAllViews(R.id.widgetRows)
    if (configured && dynamicRows) {
      setViewVisibility(countId, View.GONE)
      setViewVisibility(R.id.widgetRows, View.VISIBLE)
      rows.forEachIndexed { index, item ->
        val row = RemoteViews(c.packageName, R.layout.widget_time_row)
        row.setTextViewText(R.id.rowName, if (spec.title) item.first.title else "${index + 1} ·")
        row.setTextColor(R.id.rowName, ink)
        val clock = timer(item)
        row.setViewVisibility(R.id.rowCount, if (clock == null) View.VISIBLE else View.GONE)
        row.setViewVisibility(R.id.rowTimer, if (clock != null) View.VISIBLE else View.GONE)
        if (clock != null) row.countdown(R.id.rowTimer, clock, now, ink, 16f)
        else {
          val label = count(item)
          row.setTextViewText(R.id.rowCount, highlight(label, listOf(label), emphasis))
          row.setTextColor(R.id.rowCount, ink)
        }
        addView(R.id.widgetRows, row)
      }
    } else if (configured && live != null) {
      setViewVisibility(countId, View.GONE)
      setViewVisibility(R.id.widgetTimer, View.VISIBLE)
      setInt(
          R.id.widgetTimer,
          "setGravity",
          if (tiny || split) Gravity.CENTER_HORIZONTAL else gravity,
      )
      countdown(
          R.id.widgetTimer,
          live,
          now,
          ink,
          minOf(30f, (width - 16f) / (5f * font), height / (if (showTitle) 3.6f else 2f))
              .coerceAtLeast(10f),
      )
    }
    if (id != null) {
      val unconfigured = !configured
      val click =
          when {
            unconfigured || (pair == null && spec.event != GROUP) -> editWidgetIntent(c, id)
            flip -> flipIntent(c, id)
            else -> launchEvent(c, if (group) null else pair?.first?.id, id)
          }
      setOnClickPendingIntent(R.id.widgetRoot, click)
      if (unconfigured) {
        setTextViewText(countId, if (tiny) "点此编辑" else "轻触关联事项")
        setViewVisibility(R.id.widgetInfo, View.GONE)
        setViewVisibility(R.id.widgetTitle, View.GONE)
      }
    }
  }
}
