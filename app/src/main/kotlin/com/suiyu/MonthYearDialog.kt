package com.suiyu

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.suiyu.design.LocalGlassContentBackdrop
import com.suiyu.design.TickWheel
import java.time.YearMonth
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal const val CALENDAR_MIN_YEAR = 1901
internal const val CALENDAR_MAX_YEAR = 2100

/** 年、月两个独立拨盘；松手落位后确认即可跳到对应月份。 */
@Composable
internal fun MonthYearDialog(
    show: Boolean,
    initial: YearMonth,
    onDismiss: () -> Unit,
    onPick: (YearMonth) -> Unit,
) {
  var year by remember { mutableIntStateOf(initial.year) }
  var month by remember { mutableIntStateOf(initial.monthValue) }
  LaunchedEffect(show, initial) {
    if (show) {
      year = initial.year
      month = initial.monthValue
    }
  }
  GlassDialog(
      show = show,
      title = "跳到年月",
      summary = "上下滑动年、月拨盘，数字自动吸附对齐",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = onDismiss,
  ) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1.45f), horizontalAlignment = Alignment.CenterHorizontally) {
          Caption("年份")
          TickWheel(
              year,
              { year = it },
              CALENDAR_MIN_YEAR..CALENDAR_MAX_YEAR,
              tag = "wheel.year",
              label = { "${it} 年" },
              itemHeight = 42.dp,
              visibleItemCount = 5,
          )
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
          Caption("月份")
          TickWheel(
              month,
              { month = it },
              1..12,
              tag = "wheel.month",
              wrapAround = true,
              label = { "${it} 月" },
              itemHeight = 42.dp,
              visibleItemCount = 5,
          )
        }
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassDialogButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).testTag("month.cancel"),
        ) {
          Text("取消", style = MiuixTheme.textStyles.button)
        }
        GlassDialogButton(
            onClick = { onPick(YearMonth.of(year, month)) },
            role = GlassDialogButtonRole.Primary,
            modifier = Modifier.weight(1f).testTag("month.confirm"),
        ) {
          Text("跳转", style = MiuixTheme.textStyles.button)
        }
      }
    }
  }
}
