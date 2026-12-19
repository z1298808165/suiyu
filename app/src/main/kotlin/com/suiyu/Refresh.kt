package com.suiyu

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import com.suiyu.domain.*
import java.time.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val CHANNEL = "anniversaries"
private const val ALARM = "com.suiyu.REFRESH"
private val syncLock = Mutex()
private val receiverScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

fun BroadcastReceiver.refresh(context: Context) {
  val pending = goAsync()
  receiverScope.launch {
    try {
      synchronize(context.applicationContext)
    } catch (e: Exception) {
      android.util.Log.e("Suiyu", "更新提醒或桌面失败", e)
    } finally {
      pending.finish()
    }
  }
}

class RefreshReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      ALARM,
      Intent.ACTION_BOOT_COMPLETED,
      Intent.ACTION_DATE_CHANGED,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED,
      Intent.ACTION_MY_PACKAGE_REPLACED,
      AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
        if (intent.action != ALARM) reconcileFocus(context)
        refresh(context)
      }
    }
  }
}

fun launchEvent(c: Context, id: String?, code: Int): PendingIntent =
    PendingIntent.getActivity(
        c,
        code,
        Intent(c, MainActivity::class.java)
            .setAction("${c.packageName}.open.$code")
            .putExtra("event", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

private fun deliver(
    c: Context,
    event: Event,
    key: String,
    privateMode: Boolean,
    milestone: Boolean,
) {
  if (
      c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
  )
      return
  val manager = c.getSystemService(NotificationManager::class.java)
  manager.createNotificationChannel(
      NotificationChannel(CHANNEL, "重要日子", NotificationManager.IMPORTANCE_DEFAULT),
  )
  if (!manager.areNotificationsEnabled() || manager.getNotificationChannel(CHANNEL).importance == 0)
      return
  val id = event.id.hashCode()
  val notification =
      NotificationCompat.Builder(c, CHANNEL)
          .setSmallIcon(R.drawable.ic_day)
          .setContentTitle(if (privateMode) "重要日子提醒" else event.title)
          .setContentText(
              when {
                privateMode -> "轻触查看"
                milestone -> "第 ${event.milestone} 天 · ${event.milestoneDate}"
                else -> {
                  val now = Instant.now()
                  val clock = event.clock(now)
                  "${clock.label(now)} · ${clock.summary.other}"
                }
              },
          )
          .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
          .setOnlyAlertOnce(true)
          .setContentIntent(launchEvent(c, event.id, id))
          .setAutoCancel(true)
          .build()
  try {
    manager.notify(key, id, notification)
  } catch (_: SecurityException) {
    android.util.Log.w("Suiyu", "发送时通知权限已撤销")
  }
}

suspend fun synchronize(c: Context) = syncLock.withLock {
  val snap = c.store.snapshot()
  val active = snap.events.filter { it.state == State.ACTIVE }
  val now = Instant.now()
  val prefs = c.getSharedPreferences("schedule", 0)
  val edit = prefs.edit().clear()
  val widget = hasWidgets(c)
  var earliest =
      if (widget)
          (active.map { it.zoneId } + ZoneId.systemDefault()).distinct().minOf {
            now.atZone(it).toLocalDate().plusDays(1).atStartOfDay(it).toInstant()
          }
      else Instant.MAX
  var precise = Instant.MAX
  for (event in active) {
    if (event.reminders.isEmpty()) continue
    val prefix = "${event.id}.${event.revision}."
    val today = event.today(now)
    val midnight = today.atStartOfDay(event.zoneId).toInstant().toEpochMilli()
    fun due(key: String) = prefs.getLong(prefix + key, 0L) in midnight..now.toEpochMilli()
    val markDue = event.remindMilestone && event.reminders.any { due("mark.$it") }
    if (markDue || event.reminders.any { due(it.toString()) }) {
      deliver(c, event, "${event.id}.$today", snap.prefs.privateMode, markDue)
    }
    for (plan in event.planReminders(now)) {
      edit.putLong(prefix + plan.key, plan.at.toEpochMilli())
      if (event.exact) precise = minOf(precise, plan.at) else earliest = minOf(earliest, plan.at)
    }
  }
  // 两个独立闹钟。普通提醒或跨日刷新被推迟时，不阻塞后面的准点提醒。
  arm(c, 1, earliest, false)
  arm(c, 2, precise, true)
  edit.apply()
  val nextWidget =
      if (widget) {
        ensureWidgetWork(c)
        renderWidgets(c, active)
      } else Instant.MAX
  val manager = c.getSystemService(AlarmManager::class.java)
  val op =
      PendingIntent.getBroadcast(
          c,
          3,
          Intent(c, RefreshReceiver::class.java).setAction(ALARM),
          PendingIntent.FLAG_IMMUTABLE,
      )
  // The launcher ticks locally. Only refresh at display boundaries, without waking a sleeping
  // phone.
  when {
    nextWidget == Instant.MAX -> manager.cancel(op)
    manager.canScheduleExactAlarms() ->
        try {
          manager.setExact(AlarmManager.RTC, nextWidget.toEpochMilli(), op)
        } catch (_: SecurityException) {
          manager.set(AlarmManager.RTC, nextWidget.toEpochMilli(), op)
        }
    else -> manager.set(AlarmManager.RTC, nextWidget.toEpochMilli(), op)
  }
}

private fun arm(c: Context, code: Int, at: Instant, exact: Boolean) {
  val manager = c.getSystemService(AlarmManager::class.java)
  val op =
      PendingIntent.getBroadcast(
          c,
          code,
          Intent(c, RefreshReceiver::class.java).setAction(ALARM),
          PendingIntent.FLAG_IMMUTABLE,
      )
  if (at == Instant.MAX) return manager.cancel(op)
  val whenMs = at.toEpochMilli()
  if (exact && manager.canScheduleExactAlarms()) {
    try {
      manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, op)
      return
    } catch (_: SecurityException) {
      /* 授权可能在检查后被撤回。 */
    }
  }
  manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, op)
}
