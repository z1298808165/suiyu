package com.suiyu

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.suiyu.design.LocalGlassContentBackdrop
import com.suiyu.design.TickWheel
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.preference.CheckboxPreference

private fun offsetLabel(n: Int) = if (n == 0) "当天" else "提前 $n 天"

@Composable
internal fun ReminderDates(offsets: Set<Int>, change: (Set<Int>) -> Unit) {
  var show by remember { mutableStateOf(false) }
  var selected by remember { mutableStateOf(offsets) }
  val label =
      if (offsets.size > 2) "已选 ${offsets.size} 个日期"
      else offsets.sorted().joinToString("、", transform = ::offsetLabel)
  Line("提醒日期", label, "reminderDays") {
    selected = offsets
    show = true
  }
  GlassDialog(
      show = show,
      title = "提醒日期",
      summary = "可多选，至少保留一次提醒",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { show = false },
  ) {
    var customOn by remember(show) { mutableStateOf(false) }
    var customDay by
        remember(show) {
          mutableIntStateOf(
              if (selected.any { it !in listOf(0, 1, 3, 7) })
                  selected.first { it !in listOf(0, 1, 3, 7) }
              else 12,
          )
        }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Column(Modifier.heightIn(max = 210.dp).verticalScroll(rememberScrollState())) {
        for (day in (offsets + listOf(0, 1, 3, 7)).sorted()) {
          CheckboxPreference(
              title = offsetLabel(day),
              checked = day in selected,
              modifier = Modifier.testTag("before$day"),
              onCheckedChange = { enabled ->
                selected = if (enabled) selected + day else selected - day
              },
              insideMargin = PaddingValues(vertical = 8.dp),
          )
        }
      }
      Toggle("自定义提前天数", customOn, "reminder.customToggle") { customOn = it }
      Reveal(customOn) {
        TickWheel(
            customDay,
            { customDay = it },
            1..365,
            tag = "reminder.custom",
            label = { "提前 $it 天" },
            itemHeight = 38.dp,
            visibleItemCount = 3,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassDialogButton(onClick = { show = false }, modifier = Modifier.weight(1f)) { Text("取消") }
        GlassDialogButton(
            onClick = {
              change(if (customOn) selected + customDay else selected)
              show = false
            },
            enabled = customOn || selected.isNotEmpty(),
            role = GlassDialogButtonRole.Primary,
            modifier = Modifier.weight(1f).testTag("reminder.confirm"),
        ) {
          Text("确定")
        }
      }
    }
  }
}

@Composable
internal fun ReminderPermissions(
    active: Boolean,
    exact: Boolean,
    toggle: (Boolean) -> Unit,
    precise: (Boolean) -> Unit,
) {
  val context = LocalContext.current
  val manager = context.getSystemService(AlarmManager::class.java)
  val notifications = context.getSystemService(NotificationManager::class.java)
  var allowed by remember { mutableStateOf(false) }
  var channelOff by remember { mutableStateOf(false) }
  var punctual by remember { mutableStateOf(false) }
  fun check() {
    allowed = notifications.areNotificationsEnabled()
    channelOff =
        notifications.getNotificationChannel(CHANNEL)?.importance ==
            NotificationManager.IMPORTANCE_NONE
    punctual = manager.canScheduleExactAlarms()
  }
  LifecycleResumeEffect(Unit) {
    check()
    onPauseOrDispose {}
  }
  val permission = rememberLauncherForActivityResult(RequestPermission()) { check() }
  fun settings(intent: Intent) {
    try {
      context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
      Toast.makeText(context, "请到系统设置中开启权限", Toast.LENGTH_LONG).show()
    } catch (_: SecurityException) {
      Toast.makeText(context, "系统限制了设置入口，请手动授权", Toast.LENGTH_LONG).show()
    }
  }
  val alarm =
      Intent(
          Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
          Uri.parse("package:${context.packageName}"),
      )
  Toggle("开启提醒", active, "notify") {
    toggle(it)
    if (
        it &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
    ) {
      permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }
  if (!active) return
  if (!allowed || channelOff) {
    val channel = allowed && channelOff
    Line(if (channel) "重要日子通知已关闭" else "通知未开启，无法收到提醒", "去设置", "notification.settings") {
      settings(
          Intent(
                  if (channel) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                  else Settings.ACTION_APP_NOTIFICATION_SETTINGS,
              )
              .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
              .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL),
      )
    }
  }
  Toggle("准点提醒", exact, "exact") { enabled ->
    precise(enabled)
    if (enabled && !manager.canScheduleExactAlarms()) settings(alarm)
  }
  if (exact && !punctual) Line("暂无准点权限，将使用普通提醒", "去授权", "alarm.settings") { settings(alarm) }
}
