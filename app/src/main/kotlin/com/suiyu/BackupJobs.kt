package com.suiyu

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.documentfile.provider.DocumentFile
import androidx.work.*
import com.suiyu.domain.*
import com.suiyu.storage.*
import java.io.File
import java.security.KeyStore
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val WORK_NAME = "suiyu.backup"
internal const val DEFAULT_WEBDAV = "https://dav.jianguoyun.com/dav/岁予/"

/** 把底层异常翻译成可操作的中文提示，避免所有 WebDAV 失败都显示同一条模糊信息。 */
internal fun describeBackupError(e: Throwable): String {
  if (e is DavException)
      return when (e.status) {
        401 -> "认证失败（401）：请检查用户名与应用密码。坚果云需填写“第三方应用密码”，不是登录密码。"
        403 -> "访问被拒绝（403）：目录不可写、权限不足或服务器暂时限制了请求。"
        404 -> "目录不存在（404）：请核对 WebDAV 地址，可先创建远程目录。"
        405 -> "服务器不接受该操作（405）：请确认地址指向 WebDAV 目录。"
        409 -> "上级目录不存在或路径冲突（409）：请检查目录层级。"
        413,
        507 -> "远端存储空间不足（${e.status}）。"
        423 -> "目录被锁定（423），请稍后再试。"
        in 300..399 -> "地址发生跳转（${e.status}）：请改用最终跳转后的 HTTPS 目录地址。"
        else ->
            "WebDAV 请求失败（${e.operation} ${e.status}）" + (e.detail?.take(40)?.let { "：$it" } ?: "")
      }
  return when (e) {
    is java.net.UnknownHostException -> "无法解析服务器地址，请检查网络或地址拼写"
    is java.net.SocketTimeoutException -> "连接超时，请检查网络后重试"
    is java.net.ConnectException -> "无法连接服务器，请检查网络"
    is javax.net.ssl.SSLException -> "HTTPS 连接校验失败，请检查系统时间与网络环境"
    else ->
        e.message?.takeIf { msg ->
          msg.length < 110 &&
              msg.firstOrNull()?.let { it.code in 0x4E00..0x9FFF } == true &&
              (e is IllegalArgumentException || !msg.contains("/"))
        } ?: "操作失败（${e.javaClass.simpleName}），请检查口令、地址、网络与可用空间"
  }
}

private const val KEY_NAME = "suiyu-backup-credentials"
private val backupLock = Mutex()
internal val Context.backupPrefs
  get() = getSharedPreferences("backup", Context.MODE_PRIVATE)

/** WebDAV 目录地址规范化：补尾斜杠；坚果云只允许在子目录读写，根地址自动落到「岁予」目录。 */
internal fun normalizedDavUrl(raw: String): String {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return trimmed
  val slash = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
  val lower = slash.lowercase()
  return if (lower == "https://dav.jianguoyun.com/dav/" || lower == "https://dav.jianguoyun.com/")
      DEFAULT_WEBDAV
  else slash
}

internal data class BackupTarget(
    val label: String,
    val destination: Destination,
    val ledgerKey: String,
)

@Serializable
internal data class BackupConfig(
    val localEnabled: Boolean = false,
    val folder: String = "",
    val webdavEnabled: Boolean = false,
    val server: String = "",
    val user: String = "",
    val credential: String = "",
    val keep: Int = 7,
    val days: Int = 7,
    val charging: Boolean = false,
    val unmetered: Boolean = true,
    val password: String = "",
) {
  val localReady: Boolean
    get() = localEnabled && folder.isNotBlank()

  val webdavReady: Boolean
    get() = webdavEnabled && server.isNotBlank()

  val hasDestination: Boolean
    get() = localReady || webdavReady

  fun targets(c: Context): List<BackupTarget> = buildList {
    if (localReady) add(BackupTarget("本地", Folder(c, Uri.parse(folder)), folder))
    if (webdavReady) {
      val url = normalizedDavUrl(server)
      add(BackupTarget("WebDAV", Dav(url, user, credential), url))
    }
  }
}

private class Folder(val context: Context, uri: Uri) : Destination {
  val root = requireNotNull(DocumentFile.fromTreeUri(context, uri)) { "请先选择可用目录" }

  override fun list() =
      root.listFiles().filter { it.isFile }.mapNotNull { it.name }.filter(::isBackup)

  override fun put(name: String, bytes: ByteArray) {
    check(isBackup(name) && root.findFile(name) == null)
    val created = requireNotNull(root.createFile("application/octet-stream", name))
    requireNotNull(context.contentResolver.openOutputStream(created.uri)).use { it.write(bytes) }
  }

  override fun get(name: String) =
      requireNotNull(
              context.contentResolver.openInputStream(requireNotNull(root.findFile(name)).uri),
          )
          .use { it.bounded() }

  override fun delete(name: String) {
    check(isBackup(name) && root.findFile(name)?.delete() == true)
  }
}

private fun deviceKey(): SecretKey {
  val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
  (store.getKey(KEY_NAME, null) as? SecretKey)?.let {
    return it
  }
  return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
      .apply {
        init(
            KeyGenParameterSpec.Builder(
                    KEY_NAME,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
      }
      .generateKey()
}

private fun encrypt(text: String): String {
  val aes = Cipher.getInstance("AES/GCM/NoPadding")
  aes.init(Cipher.ENCRYPT_MODE, deviceKey())
  return Base64.encodeToString(aes.iv + aes.doFinal(text.toByteArray()), Base64.NO_WRAP)
}

private fun decrypt(token: String): String {
  val bytes = Base64.decode(token, Base64.NO_WRAP)
  val aes = Cipher.getInstance("AES/GCM/NoPadding")
  aes.init(Cipher.DECRYPT_MODE, deviceKey(), GCMParameterSpec(128, bytes, 0, 12))
  return aes.doFinal(bytes, 12, bytes.size - 12).decodeToString()
}

internal fun readDraft(c: Context): BackupConfig? {
  val token = c.backupPrefs.getString("draft", null) ?: return null
  return runCatching { Json.decodeFromString<BackupConfig>(decrypt(token)) }.getOrNull()
}

internal fun writeDraft(c: Context, draft: BackupConfig) {
  val clean = draft.copy(password = "")
  c.backupPrefs.edit().putString("draft", encrypt(Json.encodeToString(clean))).apply()
}

internal fun readPlan(c: Context): BackupConfig? {
  val token = c.backupPrefs.getString("plan", null) ?: return null
  return runCatching { Json.decodeFromString<BackupConfig>(decrypt(token)) }.getOrNull()
}

internal suspend fun schedule(c: Context, plan: BackupConfig?, verify: Boolean = true) =
    backupLock.withLock {
      scheduleLocked(c, plan, verify)
    }

private suspend fun scheduleLocked(c: Context, plan: BackupConfig?, verify: Boolean) {
  val manager = WorkManager.getInstance(c)
  if (plan == null || plan.days == 0 || !plan.hasDestination) {
    manager.cancelUniqueWork(WORK_NAME).result.get()
    check(c.backupPrefs.edit().remove("plan").commit())
    return
  }
  require(plan.days in 1..365 && plan.password.length >= 8 && plan.keep in 1..100) {
    "请检查备份周期、保留份数与口令长度"
  }
  val normalized = plan.copy(folder = plan.folder.trim(), server = normalizedDavUrl(plan.server))
  val targets = normalized.targets(c)
  require(targets.isNotEmpty()) { "请先启用并配置至少一处备份位置" }
  if (verify) targets.forEach { it.destination.check() }
  val token = encrypt(Json.encodeToString(normalized))
  val constraints =
      Constraints.Builder()
          .setRequiresCharging(normalized.charging)
          .apply {
            if (normalized.webdavReady)
                setRequiredNetworkType(
                    if (normalized.unmetered) NetworkType.UNMETERED else NetworkType.CONNECTED,
                )
          }
          .build()
  val request =
      PeriodicWorkRequestBuilder<BackupWorker>(normalized.days.toLong(), TimeUnit.DAYS)
          .setInitialDelay(normalized.days.toLong(), TimeUnit.DAYS)
          .setConstraints(constraints)
          .build()
  check(c.backupPrefs.edit().putString("plan", token).commit())
  manager
      .enqueueUniquePeriodicWork(
          WORK_NAME,
          ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
          request,
      )
      .result
      .get()
}

/** 把当前备份配置写入归档；包含本地目录、WebDAV 地址/账号/应用密码与自动备份设置。 */
internal fun backupPreferences(
    c: Context,
    config: BackupConfig? = null,
    auto: Boolean = c.backupPrefs.contains("plan"),
): BackupPreferences {
  val src = config ?: readDraft(c) ?: readPlan(c) ?: BackupConfig()
  return BackupPreferences(
      localEnabled = src.localEnabled && src.folder.isNotBlank(),
      localFolder = src.folder,
      webdavEnabled = src.webdavEnabled && src.server.isNotBlank(),
      webdavServer = normalizedDavUrl(src.server),
      webdavUser = src.user,
      webdavCredential = src.credential,
      autoBackup = auto,
      period = src.days.coerceIn(1, 365),
      keep = src.keep.coerceIn(1, 100),
      unmetered = src.unmetered,
  )
}

internal fun BackupPreferences.toConfig(password: String) =
    BackupConfig(
        localEnabled = localEnabled && localFolder.isNotBlank(),
        folder = localFolder,
        webdavEnabled = webdavEnabled && webdavServer.isNotBlank(),
        server = normalizedDavUrl(webdavServer),
        user = webdavUser,
        credential = webdavCredential,
        keep = keep.coerceIn(1, 100),
        days = period.coerceIn(1, 365),
        charging = false,
        unmetered = unmetered,
        password = password,
    )

internal suspend fun backup(c: Context, manual: BackupConfig? = null): String =
    backupLock.withLock {
      val cfg = manual ?: readPlan(c) ?: return@withLock "计划已停用"
      require(cfg.password.length >= 8) { "备份口令至少 8 位" }
      val normalized = cfg.copy(folder = cfg.folder.trim(), server = normalizedDavUrl(cfg.server))
      val targets = normalized.targets(c)
      require(targets.isNotEmpty()) { "请先启用并配置至少一处备份位置" }
      val prefs = c.backupPrefs
      val owner =
          prefs.getString("owner", null)
              ?: UUID.randomUUID().toString().replace("-", "").also {
                check(prefs.edit().putString("owner", it).commit())
              }
      val snap =
          c.store
              .snapshot()
              .copy(backup = backupPreferences(c, normalized, auto = prefs.contains("plan")))
      val bytes = pack(snap, c.store.media, normalized.password)
      val done = mutableListOf<String>()
      val failed = mutableListOf<String>()
      var first: Throwable? = null
      for (target in targets) {
        val ledger = "owned." + digest(target.ledgerKey.toByteArray())
        val owned = prefs.getStringSet(ledger, emptySet()).orEmpty()
        try {
          val result =
              target.destination.publish(owner, bytes, normalized.keep, owned) { name ->
                check(
                    prefs
                        .edit()
                        .putStringSet(ledger, (owned + name).sortedDescending().take(200).toSet())
                        .commit(),
                )
              }
          done +=
              "${target.label} 已验证 ${snap.events.size} 项" + if (result.pending) "，旧版本待清理" else ""
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          if (first == null) first = e
          failed += "${target.label} 未完成：${describeBackupError(e)}"
        }
      }
      if (done.isEmpty()) throw first ?: IllegalStateException("备份失败")
      val time = LocalDateTime.now().withNano(0)
      val status =
          "$time · " +
              done.joinToString("；") +
              if (failed.isNotEmpty()) "；" + failed.joinToString("；") else ""
      prefs.edit().putString("last", status).apply()
      if (failed.isEmpty()) prefs.edit().putString("lastSuccess", status).apply()
      status
    }

internal suspend fun applyImport(
    c: Context,
    expected: Snapshot,
    plan: ImportPlan,
    password: String,
) = backupLock.withLock {
  val file = File(c.noBackupFilesDir, "previous.suiyu")
  val temp = File.createTempFile("safety", null, c.noBackupFilesDir)
  try {
    val current = expected.copy(backup = backupPreferences(c))
    temp.writeBytes(pack(current, c.store.media, password))
    check(inspect(temp.readBytes(), password).snapshot == current)
    check(temp.renameTo(file))
    plan.install(c.store.media)
    c.store.replace(expected, plan.snapshot)
    c.getSharedPreferences("schedule", 0).edit().clear().commit()
    val restored = plan.snapshot.backup
    val config = restored.toConfig(password)
    writeDraft(c, config)
    if (restored.autoBackup && config.hasDestination) {
      // 新设备可能还没有本地目录授权：计划恢复失败时退回关闭自动备份，不阻断数据还原。
      runCatching { scheduleLocked(c, config, verify = false) }
          .onFailure { scheduleLocked(c, null, verify = false) }
    } else {
      scheduleLocked(c, null, verify = false)
    }
  } finally {
    temp.delete()
  }
}

class BackupWorker(c: Context, params: WorkerParameters) : CoroutineWorker(c, params) {
  override suspend fun doWork(): Result =
      withContext(Dispatchers.IO) {
        try {
          backup(applicationContext)
          Result.success()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          applicationContext.backupPrefs
              .edit()
              .putString("last", "最近自动备份失败：${describeBackupError(e)}")
              .apply()
          if (e is java.io.IOException && runAttemptCount < 3) Result.retry() else Result.failure()
        }
      }
}
