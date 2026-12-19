package com.suiyu

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.suiyu.design.*
import com.suiyu.domain.CardLayout
import com.suiyu.domain.Event
import com.suiyu.domain.chinese
import com.suiyu.storage.digest
import java.io.File
import kotlin.math.*
import kotlinx.coroutines.*
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.utils.PressFeedbackType

val artNames =
    listOf(
        "远帆",
        "春汛",
        "落霞",
        "山茶",
        "白桃",
        "木棉",
        "月相",
        "星河",
        "深空",
        "书签",
        "风页",
        "折线",
        "心动",
        "玫瑰",
        "生日",
        "烛光",
        "礼物",
        "相伴",
        "莓果蛋糕",
        "春日花束",
        "夏夜烟花",
    )

fun importPhoto(c: Context, uri: Uri): String {
  val image =
      ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) {
          decoder,
          info,
          _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(max(1, max(info.size.width, info.size.height) / 1440))
      }
  return storeImage(c, image)
}

internal fun storeImage(c: Context, image: android.graphics.Bitmap): String {
  val dir = c.store.media.apply { mkdirs() }
  val temp = File.createTempFile("import", ".jpg", dir)
  try {
    temp.outputStream().use {
      check(image.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, it))
    }
    require(temp.length() <= 6_000_000)
    val id = digest(temp.readBytes())
    val target = File(dir, id)
    check(target.exists() || temp.renameTo(target))
    return id
  } finally {
    temp.delete()
    image.recycle()
  }
}

internal fun Event.cardDate() =
    when {
      lunar ->
          "农历 " + start.chinese().let { if (unknownYear) it.label else "${it.year}年${it.label}" }
      unknownYear -> date.drop(5)
      else -> date
    }

internal fun Event.cardPaper() =
    Color(
        solidColor
            ?: when (art) {
              0 -> 0xffd6f0ec.toInt()
              1,
              2,
              3,
              4,
              5 -> 0xffffe7d4.toInt()
              6,
              7,
              8,
              15,
              20 -> 0xff1b304d.toInt()
              18 -> 0xffffd2be.toInt()
              19 -> 0xffffe79c.toInt()
              else -> 0xfff7e9ed.toInt()
            },
    )

internal fun Event.lightText() = photo != null || cardPaper().luminance() < .20f

internal fun countScale(split: Boolean, tiny: Boolean = false, group: Boolean = false) =
    when {
      group -> 1.30f
      tiny -> 1.36f
      split -> 1.55f
      else -> 1.65f
    }

internal fun emphasizedCount(text: String, factor: Float, mono: Boolean) = buildAnnotatedString {
  append(text)
  for (range in countRanges(text, listOf(text))) {
    addStyle(
        SpanStyle(
            fontSize = factor.em,
            fontWeight = FontWeight.Bold,
            fontFamily = if (mono) FontFamily.Monospace else null,
        ),
        range.first,
        range.last + 1,
    )
  }
}

internal val Event.festive
  get() = art >= 18 && photo == null && solidColor == null

@Composable
internal fun EventBackground(
    e: Event,
    modifier: Modifier,
    poster: Boolean = false,
    onPhotoLoaded: ((Boolean) -> Unit)? = null,
) {
  val context = LocalContext.current.applicationContext
  val photo = e.photo
  val report by rememberUpdatedState(onPhotoLoaded)
  val loaded =
      key(photo) {
        produceState<ImageBitmap?>(null, photo) {
              if (photo != null) {
                value = withContext(Dispatchers.IO) { widgetPhoto(context, photo)?.asImageBitmap() }
                report?.invoke(value != null)
              }
            }
            .value
      }
  Box(modifier.background(e.cardPaper())) {
    if (loaded != null)
        Image(loaded, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    else if (e.solidColor == null)
        Canvas(Modifier.matchParentSize()) {
          if (poster && e.festive) celebration(e.art, poster = true) else motif(e.art)
        }
    val shade = if (e.lightText()) Color.Black else Color.White
    if (e.festive) {
      val clear = shade.copy(alpha = .02f)
      val veil = shade.copy(alpha = .58f)
      val brush =
          if (poster) Brush.verticalGradient(0f to clear, .5f to clear, .68f to veil, 1f to veil)
          else Brush.verticalGradient(0f to clear, .3f to veil, .7f to veil, 1f to clear)
      Box(Modifier.matchParentSize().background(brush))
    } else if (e.solidColor == null) {
      val strong = if (photo != null) .60f else .38f
      val soft = if (photo != null) .43f else .12f
      val ends =
          when (e.layout) {
            CardLayout.JOURNAL -> strong to soft
            CardLayout.CORNER -> soft to strong
            else -> strong to strong
          }
      Box(
          Modifier.matchParentSize()
              .background(
                  Brush.horizontalGradient(
                      listOf(shade.copy(alpha = ends.first), shade.copy(alpha = ends.second)),
                  ),
              ),
      )
    }
  }
}

@Composable
internal fun EventFace(
    e: Event,
    main: String,
    mono: Boolean,
    compact: Boolean = false,
    large: Boolean = false,
    rolling: Boolean = false,
    descending: Boolean = false,
) {
  val ink = if (e.lightText()) Color.White else Color(0xff30252a)
  val date = remember(e.date, e.lunar, e.unknownYear) { e.cardDate() }
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val style = e.layout.forWidth(maxWidth.value / LocalDensity.current.fontScale)
    val align =
        when (style) {
          CardLayout.CENTER,
          CardLayout.POSTER -> Alignment.CenterHorizontally
          CardLayout.CORNER,
          CardLayout.REVERSE -> Alignment.End
          else -> Alignment.Start
        }
    val label =
        when (align) {
          Alignment.End -> TextAlign.End
          Alignment.CenterHorizontally -> TextAlign.Center
          else -> TextAlign.Start
        }
    val name: @Composable (Modifier) -> Unit = { modifier ->
      Column(
          modifier,
          horizontalAlignment = align,
          verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
            (if (e.pinned) "置顶 · " else "") + e.title.ifBlank { e.kind.label },
            style = cardTextStyle().semi(),
            color = ink,
            textAlign = label,
            maxLines = if (compact) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!compact)
            Caption(
                date + if (e.reminders.isEmpty()) "" else " · 提醒",
                color = ink.copy(alpha = .85f),
            )
      }
    }
    val split = style == CardLayout.SPLIT || style == CardLayout.REVERSE
    val count: @Composable () -> Unit = {
      val factor = countScale(split, tiny = compact)
      val preferred =
          when {
            compact -> 22f
            large || style == CardLayout.POSTER -> 36f
            else -> 29f
          }
      val units = main.sumOf {
        when {
          it.isDigit() -> .62
          it.isWhitespace() -> .2
          else -> 1.0 / factor
        }
      }
      val room = maxWidth.value * (if (split) .52f else 1f) / LocalDensity.current.fontScale
      val numberSize =
          minOf(preferred, (room / units.coerceAtLeast(1.0)).toFloat().coerceAtLeast(21f)).sp
      if (rolling) RollingLabel(main, numberSize, factor, ink, descending, mono)
      else
          Text(
              emphasizedCount(main, factor, mono),
              style =
                  cardTextStyle()
                      .copy(fontSize = numberSize / factor, lineHeight = numberSize * 1.22f),
              color = ink,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              textAlign = label,
          )
    }
    if (split) {
      Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        if (style == CardLayout.REVERSE)
            Box(Modifier.widthIn(max = this@BoxWithConstraints.maxWidth * .52f)) { count() }
        name(Modifier.weight(1f))
        if (style == CardLayout.SPLIT)
            Box(Modifier.widthIn(max = this@BoxWithConstraints.maxWidth * .52f)) { count() }
      }
    } else
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = align,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (style == CardLayout.POSTER) count()
          name(Modifier.fillMaxWidth())
          if (style != CardLayout.POSTER) count()
        }
  }
}

@Composable
fun Hero(
    event: Event,
    main: String,
    other: String,
    mono: Boolean,
    summary: com.suiyu.domain.Summary? = null,
    reversed: Boolean = false,
    click: (() -> Unit)? = null,
) {
  Card(
      modifier = Modifier.fillMaxWidth().testTag("hero"),
      cornerRadius = PanelCorner(),
      showIndication = click != null,
      pressFeedbackType = if (click == null) PressFeedbackType.None else PressFeedbackType.Sink,
      onClick = click?.let { feedback(it) },
  ) {
    Box(Modifier.fillMaxWidth().heightIn(min = 192.dp), contentAlignment = Alignment.Center) {
      EventBackground(event, Modifier.matchParentSize())
      Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (summary != null) {
          LiveFace(event, summary, mono, large = true, reversed = reversed)
          if (click != null)
              Caption(
                  "轻触切换正数和倒数",
                  color = if (event.lightText()) Color.White else Color(0xff30252a),
              )
        } else
            AnimatedContent(main to other, label = "计数切换") { (count, detail) ->
              Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                EventFace(event, count, mono, large = true)
                Text(
                    detail,
                    Modifier.background(palette.tint, panelShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    style = metaTextStyle().semi(),
                    color = palette.ink,
                )
              }
            }
      }
    }
  }
}

internal fun DrawScope.motif(art: Int) {
  if (art == 0) {
    lake(false)
    return
  }
  if (art >= 18) {
    celebration(art)
    return
  }
  if (art >= 12) {
    warmMotif(art - 12)
    return
  }
  val color = listOf(Color(0xFF368B92), Color(0xFFD59A60), Color(0xFF8277A5))[art % 3]
  val pivot = Offset(size.width * .83f, size.height * .47f)
  val r = size.minDimension * .38f
  when (art / 3) {
    0 -> {
      drawCircle(Color(0xFFFFBE70), r * .47f, pivot)
      repeat(6) { i ->
        drawCircle(
            color.copy(alpha = .21f),
            r * (1.2f + i * .17f),
            Offset(size.width * (i % 2), size.height * 1.2f),
        )
      }
    }
    1 ->
        repeat(12 + art) { i ->
          rotate(i * 137.5f, pivot) {
            drawOval(color.copy(alpha = .32f), pivot - Offset(r / 4, r), Size(r / 2, r))
            drawCircle(Color(0xFFFDC777), r / 6, pivot)
          }
        }
    2 -> {
      drawRect(Color(0xFF1B304D))
      repeat(92) { i ->
        drawCircle(
            Color.White.copy(alpha = .72f),
            (1 + i % 4).toFloat(),
            Offset(i * 317f % size.width, (i * i * 37f) % size.height),
        )
      }
      repeat(3) { drawCircle(color, r * (.7f + it * .21f), pivot, style = Stroke(2f)) }
      drawCircle(Color(0xFFFFDC9E), r * .35f, pivot)
    }
    else ->
        repeat(8) { i ->
          rotate(i * 9f + art, pivot) {
            drawRoundRect(color.copy(alpha = .23f), pivot, Size(r, r * 1.7f), CornerRadius(18f))
          }
        }
  }
}

private fun DrawScope.heart(cx: Float, cy: Float, s: Float, color: Color) {
  val p =
      Path().apply {
        moveTo(cx, cy + s * .55f)
        cubicTo(cx - s * 1.05f, cy - s * .15f, cx - s * .52f, cy - s * .92f, cx, cy - s * .34f)
        cubicTo(cx + s * .52f, cy - s * .92f, cx + s * 1.05f, cy - s * .15f, cx, cy + s * .55f)
        close()
      }
  drawPath(p, color)
}

private fun DrawScope.warmMotif(index: Int) {
  val w = size.width
  val h = size.height
  val cx = w * .76f
  val cy = h * .50f
  val r = size.minDimension * .30f
  when (index) {
    0 -> { // 心动：暖桃底色与两颗重叠的心
      drawRect(Color(0xFFFFE4DE))
      drawCircle(Color(0xFFFFEFCB), r * 1.15f, Offset(cx, cy))
      heart(cx - r * .22f, cy - r * .10f, r * .85f, Color(0xFFE2647A))
      heart(cx + r * .34f, cy + r * .18f, r * .58f, Color(0xFFF39A8C))
      repeat(7) { i ->
        drawCircle(
            Color.White.copy(alpha = .55f),
            r * (.035f + (i % 3) * .012f),
            Offset(w * (.46f + (i * 137 % 48) / 100f), h * (.14f + (i * 61 % 58) / 100f)),
        )
      }
    }
    1 -> { // 玫瑰：层层花瓣与叶片
      drawRect(Color(0xFFFFE7ED))
      drawCircle(Color(0xFFFFF3F2), r * 1.2f, Offset(cx, cy))
      drawLine(
          Color(0xFF3F7A5A),
          Offset(cx, cy + r * .1f),
          Offset(cx - r * .15f, h * 1.02f),
          r * .085f,
      )
      drawOval(Color(0xFF4C8A67), Offset(cx - r * .78f, cy + r * .38f), Size(r * .72f, r * .30f))
      drawOval(Color(0xFF5B9B76), Offset(cx + r * .12f, cy + r * .62f), Size(r * .68f, r * .28f))
      val petals =
          listOf(Color(0xFFC93E5C), Color(0xFFDF5A70), Color(0xFFF1848F), Color(0xFFFFB3B0))
      repeat(4) { ring ->
        val radius = r * (.78f - ring * .16f)
        repeat(6 - ring) { i ->
          rotate(i * 60f + ring * 27f, Offset(cx, cy)) {
            drawOval(
                petals[ring],
                Offset(cx - radius * .45f, cy - radius),
                Size(radius * .9f, radius * 1.25f),
            )
          }
        }
      }
      drawCircle(Color(0xFFFFD7C2), r * .18f, Offset(cx, cy))
    }
    2 -> { // 生日蛋糕：奶油、蜡烛与彩屑
      drawRect(Color(0xFFFFF0DD))
      drawCircle(Color(0xFFFFF8EA), r * 1.18f, Offset(cx, cy + r * .15f))
      drawRoundRect(
          Color(0xFFF2B8A2),
          Offset(cx - r * .72f, cy + r * .12f),
          Size(r * 1.44f, r * .62f),
          CornerRadius(r * .12f),
      )
      drawRoundRect(
          Color(0xFFFFF5EA),
          Offset(cx - r * .68f, cy - r * .02f),
          Size(r * 1.36f, r * .30f),
          CornerRadius(r * .14f),
      )
      drawRoundRect(
          Color(0xFFE98F86),
          Offset(cx - r * .50f, cy + r * .40f),
          Size(r * 1.0f, r * .24f),
          CornerRadius(r * .06f),
      )
      repeat(3) { i ->
        val x = cx - r * .36f + i * r * .36f
        drawRoundRect(
            Color.White,
            Offset(x - r * .045f, cy - r * .55f),
            Size(r * .09f, r * .56f),
            CornerRadius(r * .03f),
        )
        drawOval(Color(0xFFFFC24B), Offset(x - r * .06f, cy - r * .78f), Size(r * .12f, r * .22f))
        drawCircle(Color.White.copy(alpha = .85f), r * .035f, Offset(x, cy - r * .72f))
      }
      repeat(12) { i ->
        val color =
            listOf(Color(0xFFE2647A), Color(0xFF6FA8DC), Color(0xFFE6B84C), Color(0xFF7BC08A))[
                i % 4]
        drawCircle(
            color.copy(alpha = .75f),
            r * .045f,
            Offset(cx - r * .62f + i * r * .12f, cy + r * .30f + (i % 2) * r * .08f),
        )
      }
    }
    3 -> { // 烛光：深色背景中的暖光
      drawRect(Color(0xFF3B2D3B))
      drawCircle(Color(0xFFFFD58A).copy(alpha = .22f), r * 1.15f, Offset(cx, cy))
      drawOval(
          Color(0xFFFFD58A).copy(alpha = .28f),
          Offset(cx - r * .55f, cy - r * .45f),
          Size(r * 1.1f, r * 1.4f),
      )
      listOf(-.32f, .08f, .42f).forEachIndexed { i, dx ->
        val x = cx + r * dx
        val top = cy - r * (.12f + i % 2 * .08f)
        drawRoundRect(
            Color(0xFFFFF2DF),
            Offset(x - r * .055f, top),
            Size(r * .11f, r * .58f),
            CornerRadius(r * .03f),
        )
        drawOval(Color(0xFFFFB44D), Offset(x - r * .045f, top - r * .20f), Size(r * .09f, r * .21f))
        drawOval(
            Color(0xFFFFF6D8),
            Offset(x - r * .022f, top - r * .13f),
            Size(r * .044f, r * .11f),
        )
      }
    }
    4 -> { // 礼物：丝带礼盒
      drawRect(Color(0xFFEBF0FB))
      drawCircle(Color(0xFFFFF6F6), r * 1.12f, Offset(cx, cy + r * .1f))
      drawRoundRect(
          Color(0xFFE26C7B),
          Offset(cx - r * .68f, cy - r * .10f),
          Size(r * 1.36f, r * .86f),
          CornerRadius(r * .10f),
      )
      drawRoundRect(
          Color(0xFFF08C96),
          Offset(cx - r * .76f, cy - r * .36f),
          Size(r * 1.52f, r * .34f),
          CornerRadius(r * .10f),
      )
      drawRoundRect(
          Color(0xFFFFE3B0),
          Offset(cx - r * .10f, cy - r * .36f),
          Size(r * .20f, r * 1.12f),
          CornerRadius(r * .04f),
      )
      heart(cx - r * .28f, cy - r * .50f, r * .30f, Color(0xFFFFE3B0))
      heart(cx + r * .28f, cy - r * .50f, r * .30f, Color(0xFFFFE3B0))
      drawCircle(Color(0xFFFFE3B0), r * .10f, Offset(cx, cy - r * .42f))
    }
    else -> { // 相伴：一对戒指与星光
      drawRect(Color(0xFFF0EAFA))
      drawCircle(Color(0xFFF8F3FF), r * 1.16f, Offset(cx, cy))
      repeat(2) { i ->
        val ox = cx + (if (i == 0) -r * .28f else r * .28f)
        drawCircle(Color(0xFFE6B84C), r * .40f, Offset(ox, cy + r * .06f), style = Stroke(r * .11f))
        drawCircle(
            Color(0xFFFFF7D9).copy(alpha = .55f),
            r * .16f,
            Offset(ox - r * .06f, cy - r * .16f),
        )
      }
      drawCircle(Color(0xFF8E7CC3), r * .13f, Offset(cx, cy - r * .52f))
      repeat(6) { i ->
        val a = i * 60f
        rotate(a, Offset(cx, cy - r * .52f)) {
          drawLine(
              Color(0xFFFFF6D8).copy(alpha = .85f),
              Offset(cx, cy - r * .70f),
              Offset(cx, cy - r * .92f),
              r * .045f,
          )
        }
      }
    }
  }
}
