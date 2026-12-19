package com.suiyu

import android.app.*
import android.content.*
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.suiyu.design.*
import com.suiyu.domain.*
import java.time.LocalDate
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal const val FOCUS_OPEN = "com.suiyu.OPEN_FOCUS"
private const val FOCUS_CHANNEL = "focus"
private const val FOCUS_ID = 31

private fun Context.bootNumber() =
    Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)

// 计时按开机以来的毫秒数运行，修改系统时间不会提前结束。
internal fun reconcileFocus(c: Context) {
  val state = c.getSharedPreferences("focus", 0)
  val start = state.getLong("since", 0L)
  val alarm = c.getSystemService(AlarmManager::class.java)
  val op =
      PendingIntent.getBroadcast(
          c,
          FOCUS_ID,
          Intent(c, FocusReceiver::class.java),
          PendingIntent.FLAG_IMMUTABLE,
      )
  val notifications = c.getSystemService(NotificationManager::class.java)
  if (start <= 0L) {
    alarm.cancel(op)
    return
  }
  val now = SystemClock.elapsedRealtime()
  if (start > now || state.getInt("boot", -2) != c.bootNumber()) {
    state.edit().putLong("since", 0L).putBoolean("interrupted", true).apply()
    alarm.cancel(op)
    return
  }
  val duration = state.getInt("minutes", 25) * 60_000L
  val end = start + duration - state.getLong("used", 0L)
  if (now < end) {
    if (alarm.canScheduleExactAlarms()) {
      try {
        alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, end, op)
        return
      } catch (_: SecurityException) {
        /* 准点权限已撤销，改用普通提醒。 */
      }
    }
    alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, end, op)
    return
  }
  state.edit().putLong("since", 0L).putLong("used", duration).apply()
  alarm.cancel(op)
  if (
      c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
          android.content.pm.PackageManager.PERMISSION_GRANTED
  )
      return
  notifications.createNotificationChannel(
      NotificationChannel(FOCUS_CHANNEL, "专注结束", NotificationManager.IMPORTANCE_DEFAULT),
  )
  val open =
      PendingIntent.getActivity(
          c,
          FOCUS_ID,
          Intent(c, MainActivity::class.java).setAction(FOCUS_OPEN),
          PendingIntent.FLAG_IMMUTABLE,
      )
  notifications.notify(
      FOCUS_ID,
      NotificationCompat.Builder(c, FOCUS_CHANNEL)
          .setSmallIcon(R.drawable.ic_day)
          .setContentTitle("专注时间到")
          .setContentText("轻触查看并记录本段专注")
          .setAutoCancel(true)
          .setContentIntent(open)
          .build(),
  )
}

class FocusReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) = reconcileFocus(context)
}

@Composable
fun FocusPage(data: Snapshot, journal: Journal) {
  val ctx = LocalContext.current
  val state = remember { ctx.getSharedPreferences("focus", 0) }
  var title by rememberSaveable { mutableStateOf(state.getString("title", "专注").orEmpty()) }
  var minutes by rememberSaveable { mutableIntStateOf(state.getInt("minutes", 25)) }
  var total by remember { mutableLongStateOf(state.getLong("used", 0)) }
  var since by remember {
    mutableLongStateOf(
        state.getLong("since", 0).takeIf { it <= SystemClock.elapsedRealtime() } ?: 0,
    )
  }
  var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
  var interrupted by remember { mutableStateOf(state.getBoolean("interrupted", false)) }
  var notifications by remember {
    mutableStateOf(ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled())
  }
  var confirmReset by remember { mutableStateOf(false) }
  val saving by journal.saving.collectAsStateWithLifecycle()
  val permission = rememberLauncherForActivityResult(RequestPermission()) { notifications = it }
  LifecycleResumeEffect(Unit) {
    notifications = ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    onPauseOrDispose {}
  }
  val running = since > 0
  val target = minutes * 60_000L
  val used = minOf(target, total + if (running) (now - since).coerceAtLeast(0L) else 0L)
  fun record(start: Long, elapsed: Long) {
    total = elapsed
    since = start
    interrupted = false
    state
        .edit()
        .putString("title", title)
        .putInt("minutes", minutes)
        .putLong("since", start)
        .putInt("boot", ctx.bootNumber())
        .putBoolean("interrupted", false)
        .putLong("used", elapsed)
        .apply()
    ctx.getSystemService(NotificationManager::class.java).cancel(FOCUS_ID)
    reconcileFocus(ctx)
  }
  fun reload() {
    reconcileFocus(ctx)
    now = SystemClock.elapsedRealtime()
    total = state.getLong("used", 0)
    since = state.getLong("since", 0)
    interrupted = state.getBoolean("interrupted", false)
  }
  LaunchedEffect(since) {
    reload()
    notifications = ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    while (since > 0) {
      now = SystemClock.elapsedRealtime()
      val remaining = target - total - (now - since)
      if (remaining <= 0) {
        reload()
        break
      }
      delay(minOf(remaining, 1000L))
    }
  }
  val left = (minutes * 60000L - used + 999) / 1000
  Reveal(interrupted) { Hint("设备重启后计时已中断，已暂停的时长仍保留。") }
  Panel {
    if (!running && used == 0L) {
      Field("专注项目", title, "project") { title = it.take(80) }
      val times = listOf(5, 15, 25, 45, 60)
      Options(times.map { "$it 分" }, times.indexOf(minutes), "minutes") { minutes = times[it] }
    } else Heading(title.ifBlank { "专注" })
    Text(
        "%02d:%02d".format(left / 60, left % 60),
        style = MiuixTheme.textStyles.title1.semi().copy(fontFamily = FontFamily.Monospace),
        color = palette.ink,
        modifier = Modifier.align(Alignment.CenterHorizontally),
    )
    FocusHourglass(
        progress = if (target > 0) used.toFloat() / target else 0f,
        running = running,
        modifier =
            Modifier.align(Alignment.CenterHorizontally)
                .padding(top = 4.dp, bottom = 6.dp)
                .size(width = 136.dp, height = 196.dp)
                .testTag("focus.hourglass"),
    )
    fun toggle() {
      now = SystemClock.elapsedRealtime()
      if (running) record(0, (total + now - since).coerceIn(0L, target)) else record(now, total)
    }
    fun finish() {
      if (used < 1000L) {
        record(0, 0)
        return
      }
      val entry =
          FocusLog(
              title = title.ifBlank { "专注" },
              date = LocalDate.now().toString(),
              seconds = used / 1000,
          )
      journal.change({ record(0, 0) }) { log(entry) }
    }
    when {
      running || used == 0L ->
          Action(if (running) "暂停" else "开始专注", "focus.toggle", true, Modifier.fillMaxWidth()) {
            toggle()
          }
      left > 0 ->
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Action("继续专注", "focus.toggle", true, Modifier.weight(1f), enabled = !saving) {
              toggle()
            }
            Action(
                "结束并记录",
                "finish",
                false,
                Modifier.weight(1f),
                enabled = !saving && used >= 1000L,
            ) {
              finish()
            }
          }
      else ->
          Action("结束并记录", "finish", true, Modifier.fillMaxWidth(), enabled = !saving) { finish() }
    }
    if (!running && used in 1L..999L) {
      Caption("不足 1 秒，继续计时后即可记录。")
    }
    if (!running && used > 0)
        Line("放弃本段", "不计入统计", "reset", enabled = !saving) { confirmReset = true }
    if (!notifications && left > 0L) {
      Line("结束提醒", "允许通知", "focus.permission") {
        permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
      }
      Caption("通知关闭时仍可计时。如系统未弹出授权窗口，可在应用设置中开启通知。")
    }
  }
  GlassDialog(
      show = confirmReset,
      title = "放弃这段专注？",
      summary = "本段计时将清零，已记录的历史不受影响。",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { confirmReset = false },
  ) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      GlassDialogButton(
          onClick = { confirmReset = false },
          modifier = Modifier.weight(1f).testTag("focus.keep"),
      ) {
        Text("保留")
      }
      GlassDialogButton(
          onClick = {
            confirmReset = false
            record(0, 0)
          },
          role = GlassDialogButtonRole.Destructive,
          modifier = Modifier.weight(1f).testTag("focus.discard"),
      ) {
        Text("放弃")
      }
    }
  }
  FocusHistory(data.sessions, saving) { entry -> journal.change { deleteFocus(entry) } }
}

private fun durationLabel(seconds: Long): String =
    when {
      seconds < 60 -> "$seconds 秒"
      seconds % 60 == 0L -> "${seconds / 60} 分钟"
      else -> "${seconds / 60} 分 ${seconds % 60} 秒"
    }

@Composable
private fun FocusRow(entry: FocusLog, enabled: Boolean, remove: () -> Unit) {
  Row(
      Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(Modifier.weight(1f)) {
      Body(entry.title)
      Caption(entry.date)
    }
    Hint(durationLabel(entry.seconds))
    IconAction(
        MiuixIcons.Symbol.Delete,
        "删除${entry.date}的${entry.title}记录",
        "focus.delete.${entry.id}",
        enabled,
        remove,
    )
  }
}

@Composable
private fun FocusHistory(sessions: List<FocusLog>, saving: Boolean, remove: (FocusLog) -> Unit) {
  val sums =
      remember(sessions) {
        sessions.groupBy { it.date }.mapValues { it.value.sumOf(FocusLog::seconds) }
      }
  val recent = remember(sessions) { sessions.sortedByDescending { it.date } }
  var deleting by remember { mutableStateOf<FocusLog?>(null) }
  val pending = deleting
  GlassDialog(
      show = pending != null,
      title = "删除这条专注记录？",
      summary =
          pending
              ?.let { "${it.title} · ${it.date} · ${durationLabel(it.seconds)}\n删除后将从统计中扣除，无法撤销。" }
              .orEmpty(),
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { deleting = null },
  ) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      GlassDialogButton(
          onClick = { deleting = null },
          modifier = Modifier.weight(1f).testTag("focus.delete.cancel"),
      ) {
        Text("取消")
      }
      GlassDialogButton(
          onClick = {
            deleting?.let(remove)
            deleting = null
          },
          enabled = !saving && pending != null,
          role = GlassDialogButtonRole.Destructive,
          modifier = Modifier.weight(1f).testTag("focus.delete.confirm"),
      ) {
        Text("删除")
      }
    }
  }
  val today = LocalDate.now()
  Panel {
    if (sums.isEmpty()) {
      SubHeading("从一小段专注开始")
      Hint("结束并记录后，这里会显示近 30 天的专注时间。")
      return@Panel
    }
    val month =
        remember(sums, today) {
          (29 downTo 0).map { sums[today.minusDays(it.toLong()).toString()] ?: 0L }
        }
    val peak = month.maxOrNull() ?: 0L
    Heading("累计 ${durationLabel(sums.values.sum())} · ${sums.size} 天")
    Hint("近 30 天 ${durationLabel(month.sum())} · 今天 ${durationLabel(month.last())}")
    if (peak > 0L)
        Row(
            Modifier.fillMaxWidth().height(70.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          month.forEach { seconds ->
            Spacer(
                Modifier.weight(1f)
                    .height((3 + 66 * seconds / peak).toInt().dp)
                    .background(if (seconds == 0L) palette.tint else palette.accent, panelShape),
            )
          }
        }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val lastPage = recent.lastIndex / 10
    val current = page.coerceIn(0, lastPage)
    LaunchedEffect(lastPage) { page = current }
    if (recent.size > 3)
        Line("全部 ${recent.size} 段记录", if (expanded) "收起" else "展开", "focus.history") {
          expanded = !expanded
          page = 0
        }
    val from = if (expanded) current * 10 else 0
    val shown = recent.subList(from, minOf(recent.size, from + if (expanded) 10 else 3))
    for (entry in shown) key(entry.id) { FocusRow(entry, !saving) { deleting = entry } }
    if (expanded && lastPage > 0)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          IconAction(MiuixIcons.Symbol.ChevronBackward, "上一页", "focus.prev", current > 0) {
            page = current - 1
          }
          Caption("${current + 1} / ${lastPage + 1}")
          IconAction(MiuixIcons.Symbol.ChevronForward, "下一页", "focus.next", current < lastPage) {
            page = current + 1
          }
        }
  }
}
