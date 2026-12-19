package com.suiyu

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.suiyu.design.LocalGlassContentBackdrop
import com.suiyu.domain.Snapshot
import com.suiyu.storage.*
import java.io.File
import java.time.*
import javax.crypto.AEADBadTagException
import kotlinx.coroutines.*
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class PendingRestore(
    val original: Snapshot,
    val incoming: ImportPlan,
    val password: String,
)

private data class HistoryEntry(val source: String, val name: String)

@Composable
private fun BackupChoice(
    label: String,
    tag: String,
    options: List<Int>,
    value: Int,
    unit: String,
    enabled: Boolean,
    select: (Int) -> Unit,
) {
  val values = (options + value).distinct().sorted()
  GlassDropdownPreference(
      title = label,
      items = values.map { "$it $unit" },
      selectedIndex = values.indexOf(value),
      enabled = enabled,
      backdrop = LocalGlassContentBackdrop.current,
      onSelectedIndexChange = { select(values[it]) },
      insideMargin = PaddingValues(vertical = 12.dp),
      modifier = Modifier.testTag(tag),
  )
}

@Composable
fun BackupPage(data: Snapshot, journal: Journal) {
  val c = LocalContext.current.applicationContext
  val scope = rememberCoroutineScope()
  var secret by remember { mutableStateOf("") }
  var localOn by remember { mutableStateOf(false) }
  var folder by remember { mutableStateOf("") }
  var remoteOn by remember { mutableStateOf(false) }
  var missingRemote by remember { mutableStateOf(false) }
  var server by remember { mutableStateOf("") }
  var user by remember { mutableStateOf("") }
  var credential by remember { mutableStateOf("") }
  var period by remember { mutableIntStateOf(7) }
  var keep by remember { mutableIntStateOf(7) }
  var auto by remember { mutableStateOf(false) }
  var locations by remember { mutableStateOf(false) }
  var loading by remember { mutableStateOf(true) }
  var reload by remember { mutableIntStateOf(0) }
  var stopping by remember { mutableStateOf(false) }
  var wifi by remember { mutableStateOf(true) }
  var status by remember { mutableStateOf(c.backupPrefs.getString("last", null) ?: "尚无备份记录") }
  val workManager = androidx.work.WorkManager.getInstance(c)
  val jobs by
      workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME).collectAsState(initial = emptyList())
  val pendingJob = jobs.firstOrNull { !it.state.isFinished }
  var busy by remember { mutableStateOf(false) }
  var restore by remember { mutableStateOf<PendingRestore?>(null) }
  var history by remember { mutableStateOf(listOf<HistoryEntry>()) }
  var enabled by remember { mutableStateOf(c.backupPrefs.contains("plan")) }
  var confirm by remember { mutableStateOf(false) }
  fun run(action: suspend () -> String) {
    if (busy) return
    busy = true
    scope.launch {
      try {
        status = action()
      } catch (e: CancellationException) {
        throw e
      } catch (_: AEADBadTagException) {
        status = "口令不匹配或备份损坏"
      } catch (_: SecurityException) {
        status = "访问权限不足，请重新选择目录或检查网络授权"
      } catch (e: Exception) {
        if (e is DavException && e.status == 404 && remoteOn) missingRemote = true
        status = describeBackupError(e)
      } finally {
        busy = false
        if (isActive && restore == null) journal.messages.tryEmit(status)
      }
    }
  }
  val localReady = localOn && folder.isNotBlank()
  val webdavReady = remoteOn && server.isNotBlank() && user.isNotBlank() && credential.isNotBlank()
  val anyReady = localReady || webdavReady
  val ready = anyReady && (!localOn || localReady) && (!remoteOn || webdavReady)
  val locationSummary =
      listOfNotNull("本地".takeIf { localOn }, "WebDAV".takeIf { remoteOn })
          .joinToString(" · ")
          .ifEmpty { "未设置" }
  fun config(): BackupConfig {
    require(keep in 1..100) { "保留数应在 1 至 100 之间" }
    if (!localOn && !remoteOn) error("请至少启用本地目录或 WebDAV 备份")
    if (localOn) require(folder.isNotBlank()) { "请先选择本地备份目录" }
    if (remoteOn) {
      require(server.isNotBlank()) { "请填写 WebDAV 目录地址" }
      require(user.isNotBlank()) { "请填写 WebDAV 用户名" }
      require(credential.isNotBlank()) { "请填写 WebDAV 应用密码" }
    }
    return BackupConfig(
        localOn,
        folder.trim(),
        remoteOn,
        normalizedDavUrl(server),
        if (remoteOn) user.trim() else "",
        if (remoteOn) credential else "",
        keep,
        period,
        charging = false,
        unmetered = wifi,
        password = secret,
    )
  }
  fun webdavConfig(): BackupConfig {
    require(server.isNotBlank()) { "请填写 WebDAV 目录地址" }
    require(user.isNotBlank()) { "请填写 WebDAV 用户名" }
    require(credential.isNotBlank()) { "请填写 WebDAV 应用密码" }
    return BackupConfig(
        webdavEnabled = true,
        server = normalizedDavUrl(server),
        user = user.trim(),
        credential = credential,
        keep = keep,
        days = period,
        unmetered = wifi,
        password = secret,
    )
  }
  LaunchedEffect(reload) {
    loading = true
    try {
      val saved = withContext(Dispatchers.IO) { readPlan(c) }
      val draft = withContext(Dispatchers.IO) { readDraft(c) }
      if (saved != null) {
        localOn = saved.localEnabled
        folder = saved.folder
        remoteOn = saved.webdavEnabled
        server = saved.server
        user = saved.user
        credential = saved.credential
        secret = saved.password
        keep = saved.keep.coerceIn(1, 100)
        period = saved.days.coerceIn(1, 365)
        wifi = saved.unmetered
      }
      // 草稿优先于已保存计划：用户可能改了地址或口令但还没点保存计划。
      if (draft != null) {
        localOn = draft.localEnabled
        folder = draft.folder
        remoteOn = draft.webdavEnabled
        server = draft.server
        user = draft.user
        credential = draft.credential
        if (draft.keep in 1..100) {
          keep = draft.keep
          wifi = draft.unmetered
        }
        if (draft.days in 1..365) period = draft.days
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      status = "请重新设置备份计划"
    } finally {
      enabled = c.backupPrefs.contains("plan")
      auto = enabled
      loading = false
    }
  }
  // 输入即落盘草稿（设备密钥加密），退出重进页面后连接信息与周期设置不会丢失。
  LaunchedEffect(loading, localOn, folder, remoteOn, server, user, credential, keep, period, wifi) {
    if (loading) return@LaunchedEffect
    val draft =
        BackupConfig(
            localOn,
            folder,
            remoteOn,
            server.trim(),
            user.trim(),
            credential.trim(),
            keep,
            period,
            charging = false,
            unmetered = wifi,
            password = "",
        )
    withContext(Dispatchers.IO) { writeDraft(c, draft) }
  }
  fun preview(bytes: () -> ByteArray) = run {
    val password = secret
    val result = withContext(Dispatchers.IO) { inspect(bytes(), password) }
    restore = PendingRestore(data, result, password)
    "校验完成，等待确认"
  }
  val export =
      rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { uri ->
        if (uri != null)
            run {
              val password = secret
              val cfg =
                  BackupConfig(
                      localOn,
                      folder.trim(),
                      remoteOn,
                      normalizedDavUrl(server),
                      if (remoteOn) user.trim() else "",
                      if (remoteOn) credential else "",
                      keep,
                      period,
                      charging = false,
                      unmetered = wifi,
                      password = password,
                  )
              withContext(Dispatchers.IO) {
                val snap = data.copy(backup = backupPreferences(c, cfg, auto = enabled))
                val raw = pack(snap, c.store.media, password)
                requireNotNull(c.contentResolver.openOutputStream(uri, "wt")).use { it.write(raw) }
                check(
                    requireNotNull(c.contentResolver.openInputStream(uri))
                        .use { it.bounded() }
                        .contentEquals(raw),
                )
              }
              "文件已保存并读回校验"
            }
      }
  val pick =
      rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null)
            preview { requireNotNull(c.contentResolver.openInputStream(uri)).use { it.bounded() } }
      }
  val tree =
      rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null)
            run {
              c.contentResolver.takePersistableUriPermission(
                  uri,
                  Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
              )
              folder = uri.toString()
              history = emptyList()
              "目录已选择"
            }
      }
  val network =
      rememberLauncherForActivityResult(RequestPermission()) { ok ->
        status = if (ok) "已获得局域网权限" else "未授权局域网访问"
      }
  val valid = secret.length >= 8
  val feedback = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
  Panel {
    SubHeading("${data.events.size} 个事项 · ${data.sessions.size} 段专注")
    Hint(if (busy || loading) "正在处理，请稍候…" else status, feedback)
    Caption("包含回收站、事项照片、专注记录、外观偏好及备份设置（本地目录、WebDAV、自动备份），文件上限 24 MiB。")
  }
  if (loading) return
  Panel {
    Field("备份口令", secret, "password", secret = true) { secret = it }
    Caption(
        if (secret.isNotEmpty() && !valid) "还需输入 ${8 - secret.length} 位"
        else "至少 8 位。还原时需要同一口令，请妥善保管。",
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Action("导出文件", "export", true, Modifier.weight(1f), enabled = valid && !busy) {
        export.launch("岁予-${LocalDate.now()}.suiyu")
      }
      Action("从文件还原", "import", modifier = Modifier.weight(1f), enabled = valid && !busy) {
        pick.launch(arrayOf("*/*"))
      }
    }
    val previous = remember { File(c.noBackupFilesDir, "previous.suiyu").takeIf { it.exists() } }
    if (previous != null)
        Line("撤回上次还原", if (valid) "使用当时的口令" else "请先填写原口令", "undo", enabled = valid && !busy) {
          preview { previous.inputStream().use { it.bounded() } }
        }
  }
  Panel {
    Line("位置与历史", if (locations) "收起" else locationSummary, "locations") { locations = !locations }
    Reveal(locations) {
      Toggle("本地目录", localOn, "useLocal") {
        localOn = it
        history = emptyList()
      }
      Reveal(localOn) {
        Line(
            "选择目录",
            if (folder.isEmpty()) "未选择"
            else Uri.parse(folder).lastPathSegment.orEmpty().takeLast(18),
            "folder",
        ) {
          tree.launch(null)
        }
      }
      Toggle("WebDAV", remoteOn, "useRemote") {
        remoteOn = it
        if (it && server.isBlank()) server = DEFAULT_WEBDAV
        history = emptyList()
        missingRemote = false
      }
      Reveal(remoteOn) {
        Field("WebDAV 目录地址", server, "server") {
          if (server != it) {
            history = emptyList()
            missingRemote = false
          }
          server = it
        }
        Field("用户名", user, "username") {
          if (it != user) {
            history = emptyList()
            missingRemote = false
          }
          user = it
        }
        Field(
            "应用密码",
            credential,
            "credential",
            secret = true,
            trailing = {
              MiniAction("测试连接", "testConnection", enabled = webdavReady && !busy) {
                run {
                  val cfg = webdavConfig()
                  val result =
                      withContext(Dispatchers.IO) {
                        val dav = cfg.targets(c).first().destination as Dav
                        val count = dav.check()
                        count to dav.list().sortedDescending()
                      }
                  server = cfg.server
                  missingRemote = false
                  history = result.second.map { HistoryEntry("WebDAV", it) }
                  "连接成功，目录可读写，共 ${result.first} 个备份"
                }
              }
            },
        ) {
          credential = it
          missingRemote = false
        }
        Caption(
            "支持坚果云与其它 WebDAV。坚果云填邮箱作 用户名、「第三方应用密码」作 应用密码；根地址 https://dav.jianguoyun.com/dav/ 会自动改用「岁予」子目录，不存在的目录在测试连接时自动创建。",
        )
        if (Build.VERSION.SDK_INT >= 37)
            Line("局域网 NAS 授权", "查看权限", "lan") {
              network.launch("android.permission.ACCESS_LOCAL_NETWORK")
            }
        if (missingRemote)
            MiniAction(
                "创建远程目录",
                "createRemoteDir",
                enabled = webdavReady && !busy,
                primary = false,
            ) {
              run {
                val dav = Dav(normalizedDavUrl(server), user.trim(), credential)
                val count =
                    withContext(Dispatchers.IO) {
                      dav.createDirectory()
                      val n = dav.check()
                      n to dav.list().sortedDescending()
                    }
                missingRemote = false
                history = count.second.map { HistoryEntry("WebDAV", it) }
                "已创建目录并连接成功，共 ${count.first} 个备份"
              }
            }
      }
      if (localOn && remoteOn) Caption("已同时启用本地目录与 WebDAV，立即备份和自动备份都会写入两处。")
      BackupChoice("保留版本", "keep", listOf(1, 3, 5, 7, 10, 15, 30, 50, 100), keep, "份", !busy) {
        keep = it
      }
      Caption("每个位置分别保留最近的版本；校验成功后才清理本机在该位置创建的旧版本。")
      Action(
          "立即备份",
          "backupNow",
          true,
          Modifier.fillMaxWidth(),
          enabled = valid && ready && !busy,
      ) {
        run {
          val p = config()
          withContext(Dispatchers.IO) { backup(c, p) }
        }
      }
      Line(
          "刷新历史",
          when {
            busy -> "处理中"
            !ready -> "请先配置备份位置"
            else -> "查看全部备份"
          },
          "history",
          enabled = ready && !busy,
      ) {
        run {
          val cfg = config()
          val entries =
              withContext(Dispatchers.IO) {
                cfg.targets(c).flatMap { target ->
                  target.destination.list().sortedDescending().map {
                    HistoryEntry(target.label, it)
                  }
                }
              }
          history = entries
          "可访问，共 ${entries.size} 个备份"
        }
      }
      history.forEach { entry ->
        val stamp = entry.name.split('-').getOrNull(2)?.toLongOrNull()
        val date = stamp?.let {
          Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime().withNano(0)
        }
        Line(
            "${entry.source} · ${date?.toString()?.replace('T', ' ') ?: entry.name}",
            if (valid) "预检" else "请先填写口令",
            "history.${entry.source}.${entry.name}",
            enabled = valid && !busy,
        ) {
          run {
            val cfg = config()
            val target =
                cfg.targets(c).firstOrNull { it.label == entry.source } ?: error("备份位置已更改，请重新刷新历史")
            val result =
                withContext(Dispatchers.IO) {
                  inspect(checkedFile(entry.name, target.destination.get(entry.name)), secret)
                }
            restore = PendingRestore(data, result, secret)
            "已校验"
          }
        }
      }
    }
  }
  Panel {
    GlassDropdownPreference(
        title = "自动备份",
        items = listOf("关闭", "开启"),
        selectedIndex = if (auto) 1 else 0,
        enabled = !busy,
        modifier = Modifier.testTag("automatic"),
        insideMargin = PaddingValues(vertical = 12.dp),
        backdrop = LocalGlassContentBackdrop.current,
        onSelectedIndexChange = {
          if (it == 0 && enabled) stopping = true
          else {
            auto = it == 1
            if (auto && !ready) locations = true
          }
        },
    )
    Reveal(auto) {
      BackupChoice("备份频率", "period", listOf(1, 3, 5, 7), period, "天", !busy) { period = it }
      if (remoteOn) Toggle("仅非计费网络", wifi, "unmetered") { wifi = it }
      Caption(
          when {
            !anyReady -> "请先在位置与历史中选择本地目录或填写 WebDAV。"
            !ready -> "请补全已启用位置需要的信息。"
            !valid -> "请填写至少 8 位的备份口令。"
            !enabled -> "尚未启用。保存后会在本机加密保存连接和口令。"
            pendingJob == null -> "未发现运行中的计划，请重新保存。"
            else -> "计划已启用。更改设置后请保存，首次执行在一个周期后。"
          },
      )
      Action(
          if (enabled) "保存计划" else "确认启用",
          "schedule",
          true,
          Modifier.fillMaxWidth(),
          enabled = ready && valid && !busy,
      ) {
        confirm = true
      }
    }
  }
  GlassDialog(
      show = stopping,
      title = "关闭自动备份？",
      summary = "将停止计划并清除本机保存的连接和口令。已有备份文件会保留。",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { stopping = false },
  ) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      GlassDialogButton(onClick = { stopping = false }, modifier = Modifier.weight(1f)) {
        Text("取消")
      }
      GlassDialogButton(
          onClick = {
            stopping = false
            run {
              withContext(Dispatchers.IO) { schedule(c, null) }
              enabled = false
              auto = false
              credential = ""
              secret = ""
              history = emptyList()
              "自动备份已关闭"
            }
          },
          role = GlassDialogButtonRole.Destructive,
          modifier = Modifier.weight(1f).testTag("disable"),
      ) {
        Text("关闭")
      }
    }
  }
  GlassDialog(
      show = confirm,
      title = if (enabled) "更新自动备份？" else "启用自动备份？",
      summary =
          "每 $period 天备份到${listOfNotNull("本地目录".takeIf { localOn }, "WebDAV".takeIf { remoteOn }).joinToString(" 与 ").ifEmpty { "所选位置" }}，保留最近 $keep 份。系统可能延后执行。",
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { confirm = false },
  ) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      GlassDialogButton(
          onClick = { confirm = false },
          modifier = Modifier.weight(1f).testTag("cancel"),
      ) {
        Text("取消", style = MiuixTheme.textStyles.button)
      }
      GlassDialogButton(
          onClick = {
            confirm = false
            run {
              val p = config()
              require(p.days in 1..365 && p.password.length >= 8 && p.keep in 1..100) {
                "请检查备份周期、保留份数与口令长度"
              }
              withContext(Dispatchers.IO) { schedule(c, p) }
              server = p.server
              enabled = true
              "计划已保存"
            }
          },
          role = GlassDialogButtonRole.Primary,
          modifier = Modifier.weight(1f).testTag("confirmSchedule"),
      ) {
        Text(if (enabled) "保存" else "启用", style = MiuixTheme.textStyles.button)
      }
    }
  }
  GlassDialog(
      show = restore != null,
      title = "确认整体还原？",
      summary =
          restore
              ?.let { pending ->
                val snap = pending.incoming.snapshot
                val backup = snap.backup
                val dest =
                    listOfNotNull(
                            "本地目录"
                                .takeIf { backup.localEnabled && backup.localFolder.isNotBlank() },
                            "WebDAV"
                                .takeIf {
                                  backup.webdavEnabled && backup.webdavServer.isNotBlank()
                                },
                        )
                        .joinToString("、")
                val configNote =
                    "备份配置（${dest.ifEmpty { "无目标" }}，自动备份${if (backup.autoBackup) "开启" else "关闭"}）将一并恢复；"
                "将替换本机 ${pending.original.events.size} 个事项、专注记录、外观与备份设置。备份含 ${snap.events.size} 个事项、${snap.sessions.size} 段专注、${pending.incoming.photos.size} 张图。${configNote}会保留一份本机安全副本，请记住本次口令。"
              }
              .orEmpty(),
      backdrop = LocalGlassContentBackdrop.current,
      onDismissRequest = { restore = null },
  ) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      GlassDialogButton(
          onClick = { restore = null },
          modifier = Modifier.weight(1f).testTag("cancel"),
      ) {
        Text("取消", style = MiuixTheme.textStyles.button)
      }
      GlassDialogButton(
          onClick = {
            val pending = restore ?: return@GlassDialogButton
            restore = null
            run {
              withContext(Dispatchers.IO + NonCancellable) {
                applyImport(c, pending.original, pending.incoming, pending.password)
              }
              secret = pending.password
              history = emptyList()
              reload += 1
              try {
                withContext(Dispatchers.IO) { synchronize(c) }
                "还原完成"
              } catch (e: CancellationException) {
                throw e
              } catch (_: Exception) {
                "数据已还原，提醒或桌面未刷新。请重新打开应用，无需重复还原。"
              }
            }
          },
          role = GlassDialogButtonRole.Destructive,
          modifier = Modifier.weight(1f).testTag("confirmRestore"),
      ) {
        Text("确认替换", style = MiuixTheme.textStyles.button)
      }
    }
  }
}
