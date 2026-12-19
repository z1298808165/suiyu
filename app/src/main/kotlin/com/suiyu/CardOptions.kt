package com.suiyu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.suiyu.design.LocalGlassContentBackdrop
import com.suiyu.design.feedback
import com.suiyu.domain.Event
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
internal fun CardMenu(
    title: String,
    id: String,
    labels: List<String>,
    index: Int,
    select: (Int) -> Unit,
) {
  GlassDropdownPreference(
      title = title,
      items = labels,
      selectedIndex = index,
      backdrop = LocalGlassContentBackdrop.current,
      insideMargin = PaddingValues(vertical = 12.dp),
      modifier = Modifier.testTag(id).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)),
      onSelectedIndexChange = select,
  )
}

@Composable
internal fun EventSelector(
    events: List<Event>,
    current: String,
    enabled: Boolean,
    select: (String) -> Unit,
) {
  var show by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }
  val selectedEvent = events.find { it.id == current }
  Line(
      "关联事项",
      if (current == GROUP) "自动组合" else selectedEvent?.title ?: "重新选择",
      "single",
      enabled = enabled,
  ) {
    query = ""
    show = true
  }
  fun choose(id: String) {
    select(id)
    show = false
  }
  GlassDialog(
      show = show,
      title = "关联事项",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { show = false },
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (events.size > 6) SearchField(query, "widget.search") { query = it }
      val matches =
          remember(events, query) {
            val q = query.trim()
            if (q.isEmpty()) events
            else
                events.filter { item ->
                  item.title.contains(q, true) ||
                      item.notes.contains(q, true) ||
                      item.tags.any { it.contains(q, true) }
                }
          }
      LazyColumn(Modifier.fillMaxWidth().heightIn(max = 344.dp)) {
        if (query.isBlank())
            item {
              RadioButtonPreference(
                  title = "自动组合",
                  selected = current == GROUP,
                  onClick = feedback { choose(GROUP) },
                  modifier = Modifier.testTag("size0"),
                  summary = "按日期自动显示最近的日子",
                  insideMargin = PaddingValues(vertical = 12.dp),
              )
            }
        item {
          Caption(
              if (matches.isEmpty()) {
                if (events.isEmpty()) "还没有事项，可以先使用自动组合" else "没有匹配的事项"
              } else "指定一条事项 · ${matches.size}",
          )
        }
        items(matches, key = { it.id }) { e ->
          RadioButtonPreference(
              title = e.title.ifBlank { e.kind.label },
              selected = current == e.id,
              onClick = feedback { choose(e.id) },
              modifier = Modifier.testTag("pick.${e.id}"),
              summary = "${e.kind.label} · ${e.cardDate()}",
              insideMargin = PaddingValues(vertical = 12.dp),
          )
        }
      }
      GlassDialogButton(onClick = { show = false }, modifier = Modifier.fillMaxWidth()) {
        Text("取消")
      }
    }
  }
}

// 保持旧存档中的插画编号，选择器按主题而非编号顺序展示。
private val themes = listOf("庆祝" to 18..20, "心意" to 12..17, "自然" to 0..5, "星空与几何" to 6..11)

@Composable
internal fun ArtworkPicker(e: Event, select: (Int) -> Unit) {
  var show by remember { mutableStateOf(false) }
  Line("选择插画", artNames[e.art], "illustrations") { show = true }
  GlassDialog(
      show = show,
      title = "选择插画",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { show = false },
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      LazyColumn(
          Modifier.fillMaxWidth().heightIn(max = 392.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        themes.forEach { (title, indices) ->
          item { Caption(title) }
          items(indices.chunked(3)) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              row.forEach { art ->
                val active = e.art == art
                val outline =
                    if (active) Modifier.border(2.dp, palette.primary, RoundedCornerShape(14.dp))
                    else Modifier
                Card(
                    modifier =
                        Modifier.weight(1f)
                            .testTag("art$art")
                            .semantics { selected = active }
                            .then(outline),
                    cornerRadius = 14.dp,
                    pressFeedbackType = PressFeedbackType.Sink,
                    onClick =
                        feedback {
                          select(art)
                          show = false
                        },
                ) {
                  Column(
                      Modifier.fillMaxWidth()
                          .background(if (active) palette.tint else palette.card),
                      horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Canvas(
                        Modifier.fillMaxWidth()
                            .aspectRatio(1.45f)
                            .background(e.copy(art = art).cardPaper()),
                    ) {
                      motif(art)
                    }
                    Box(
                        Modifier.heightIn(min = 36.dp).padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                      Caption(artNames[art], color = if (active) palette.ink else palette.text)
                    }
                  }
                }
              }
            }
          }
        }
      }
      GlassDialogButton(onClick = { show = false }, modifier = Modifier.fillMaxWidth()) {
        Text("取消")
      }
    }
  }
}
