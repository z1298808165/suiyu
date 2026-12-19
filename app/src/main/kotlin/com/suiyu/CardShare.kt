package com.suiyu

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.suiyu.design.LocalGlassContentBackdrop
import com.suiyu.domain.Event
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole

internal fun shareImageIntent(context: Context, bitmap: Bitmap): Intent {
  val dir = File(context.cacheDir, "shared-cards")
  check(dir.isDirectory || dir.mkdirs())
  val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
  dir.listFiles()
      ?.filter { it.name.startsWith("card-") && it.lastModified() < cutoff }
      ?.forEach { it.delete() }
  val file = File.createTempFile("card-", ".png", dir)
  try {
    file.outputStream().buffered().use {
      check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.cards", file)
    return Intent(Intent.ACTION_SEND).apply {
      type = "image/png"
      clipData = ClipData.newUri(context.contentResolver, "事项卡片", uri)
      putExtra(Intent.EXTRA_STREAM, uri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  } catch (e: Exception) {
    file.delete()
    throw e
  }
}

@Composable
internal fun CardShareDialog(
    show: Boolean,
    event: Event,
    count: String,
    other: String,
    mono: Boolean,
    dismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var busy by remember { mutableStateOf(false) }
  var error by remember(show) { mutableStateOf<String?>(null) }
  val layer = rememberGraphicsLayer()
  val ready = remember(show, event, count, mono) { CompletableDeferred<Unit>() }
  fun send(image: Boolean) {
    if (busy) return
    busy = true
    error = null
    scope.launch {
      try {
        val intent =
            if (image) {
              check(withTimeoutOrNull(5000) { ready.await() } != null)
              val bitmap = layer.toImageBitmap().asAndroidBitmap()
              withContext(Dispatchers.IO) { shareImageIntent(context, bitmap) }
            } else
                Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_TEXT, "${event.title} · $count\n$other")
                }
        context.startActivity(Intent.createChooser(intent, "分享日子"))
        dismiss()
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        error = "分享失败，请重试或选择文字分享。"
      } finally {
        busy = false
      }
    }
  }
  GlassDialog(
      show = show,
      title = "分享事项",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { if (!busy) dismiss() },
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      // 只录制公开的卡片区域，隐藏置顶、提醒状态和私人备注。
      val card = remember(event) { event.copy(pinned = false, reminders = emptySet()) }
      var loaded by remember(event.photo) { mutableStateOf(event.photo == null) }
      var failed by remember(event.photo) { mutableStateOf(false) }
      Box(
          Modifier.fillMaxWidth()
              .heightIn(min = 180.dp)
              .testTag("share.preview")
              .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
                if (loaded && show) ready.complete(Unit)
              }
              .clip(panelShape),
          contentAlignment = Alignment.Center,
      ) {
        EventBackground(card, Modifier.matchParentSize(), poster = card.festive) {
          loaded = it
          failed = !it
        }
        Box(
            Modifier.padding(horizontal = 18.dp)
                .padding(top = if (card.festive) 148.dp else 18.dp, bottom = 20.dp),
        ) {
          EventFace(card, count, mono, large = true)
        }
      }
      Caption(
          error
              ?: when {
                failed -> "无法读取背景照片，请更换照片或分享文字。"
                !loaded -> "正在加载背景照片…"
                else -> "图片只包含上方卡片，备注和标签不会分享。"
              },
      )
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassDialogButton(
            onClick = { send(false) },
            enabled = !busy,
            modifier = Modifier.weight(1f).testTag("share.text"),
        ) {
          Text("分享文字")
        }
        GlassDialogButton(
            onClick = { send(true) },
            enabled = loaded && !busy,
            role = GlassDialogButtonRole.Primary,
            modifier = Modifier.weight(1f).testTag("share.image"),
        ) {
          Text(if (busy) "准备中…" else "分享图片")
        }
      }
    }
  }
}
