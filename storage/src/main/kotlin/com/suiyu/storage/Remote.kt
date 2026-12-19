package com.suiyu.storage

import java.io.IOException
import java.io.StringReader
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.xml.sax.InputSource

interface Destination {
  fun list(): List<String>

  fun put(name: String, bytes: ByteArray)

  fun get(name: String): ByteArray

  fun delete(name: String)

  /** 检查目录可访问且可读写，返回目录中的备份数量。 */
  fun check(): Int = list().size
}

/** WebDAV 非 2xx 响应；UI 根据状态码给出可操作的中文提示。 */
class DavException(
    val status: Int,
    val operation: String,
    val url: String,
    val detail: String? = null,
) : IOException("WebDAV $operation $status")

private val namePattern = Regex("suiyu-[a-f0-9]{32}-[0-9]{13}-[a-f0-9]{64}\\.suiyu")
private val probePattern = Regex("suiyu-probe-[a-f0-9]+\\.tmp")

fun isBackup(name: String) = namePattern.matches(name)

private fun backupTimestamp(name: String, owner: String): Long? {
  if (!isBackup(name)) return null
  val prefix = "suiyu-$owner-"
  if (!name.startsWith(prefix)) return null
  return name.substringAfter(prefix).substringBefore('-').toLongOrNull()
}

fun checkedFile(name: String, bytes: ByteArray): ByteArray {
  require(isBackup(name) && name.endsWith("-${digest(bytes)}.suiyu")) { "备份校验失败" }
  return bytes
}

data class Uploaded(val name: String, val pending: Boolean)

fun Destination.publish(
    owner: String,
    bytes: ByteArray,
    keep: Int,
    owned: Set<String>,
    record: (String) -> Unit,
): Uploaded {
  require(keep in 1..100 && owner.matches(Regex("[a-f0-9]{32}")))
  val prefix = "suiyu-$owner-"
  val previous = owned.asSequence().mapNotNull { backupTimestamp(it, owner) }.maxOrNull() ?: 0L
  val timestamp = maxOf(System.currentTimeMillis(), previous + 1)
  val name = "$prefix$timestamp-${digest(bytes)}.suiyu"
  require(isBackup(name)) { "请检查系统时间与备份历史" }
  put(name, bytes)
  checkedFile(name, get(name))
  record(name)
  val clean = runCatching {
    val written =
        list()
            .filter { backupTimestamp(it, owner) != null && (it == name || it in owned) }
            .distinct()
            .sortedDescending()
    check(written.firstOrNull() == name)
    // 清理前验证将保留的副本，防止远端已有损坏包挤掉最后的健康历史。
    for (retained in written.take(keep).drop(1)) checkedFile(retained, get(retained))
    for (old in written.drop(keep)) {
      checkedFile(old, get(old))
      delete(old)
    }
  }
  return Uploaded(name, clean.isFailure)
}

class Dav
internal constructor(url: String, user: String, password: String, transport: OkHttpClient) :
    Destination {
  constructor(
      url: String,
      user: String,
      password: String,
  ) : this(url, user, password, OkHttpClient())

  private val root =
      try {
        (url.trim().trimEnd('/') + "/").toHttpUrl().also {
          require(
              it.isHttps &&
                  it.username.isEmpty() &&
                  it.password.isEmpty() &&
                  it.query == null &&
                  it.fragment == null,
          ) {
            "请输入 HTTPS 目录地址，不含用户名或查询参数"
          }
        }
      } catch (e: IllegalArgumentException) {
        throw IllegalArgumentException(
            e.message?.takeIf { it.startsWith("请输入") }
                ?: "请输入有效的 HTTPS 目录地址，例如 https://dav.jianguoyun.com/dav/岁予/",
            e,
        )
      }
  private val auth = Credentials.basic(user, password, Charsets.UTF_8)
  private val client =
      transport
          .newBuilder()
          .followRedirects(false)
          .followSslRedirects(false)
          .callTimeout(90, TimeUnit.SECONDS)
          .build()

  private fun execute(method: String, name: String = "", bytes: ByteArray? = null): ByteArray {
    require(name.isEmpty() || isBackup(name) || probePattern.matches(name)) { "非法文件名" }
    val target = if (name.isEmpty()) root else root.newBuilder().addPathSegment(name).build()
    return executeOn(method, target, bytes)
  }

  private fun executeOn(method: String, target: HttpUrl, bytes: ByteArray? = null): ByteArray {
    val request = Request.Builder().url(target).header("Authorization", auth)
    if (method == "PUT") request.header("If-None-Match", "*")
    if (method == "PROPFIND") request.header("Depth", "1")
    val type =
        if (method == "PROPFIND") "application/xml; charset=utf-8" else "application/octet-stream"
    // PROPFIND 与 MKCOL 不要求请求体，仅在上传或携带 XML 时附带正文。
    request.method(method, bytes?.toRequestBody(type.toMediaType()))
    client.newCall(request.build()).execute().use { response ->
      if (!response.isSuccessful) {
        val detail = runCatching {
          response.body
              ?.byteStream()
              ?.bounded(4096)
              ?.decodeToString()
              ?.replace(Regex("<[^>]+>"), " ")
              ?.replace(Regex("\\s+"), " ")
              ?.trim()
              ?.takeIf { it.isNotEmpty() }
        }
            .getOrNull()
        throw DavException(response.code, method, target.toString(), detail)
      }
      return if (method == "GET" || method == "PROPFIND")
          requireNotNull(response.body)
              .byteStream()
              .bounded(if (method == "GET") MAX_BYTES else 1024 * 1024)
      else byteArrayOf()
    }
  }

  override fun list(): List<String> {
    val query = "<d:propfind xmlns:d=\"DAV:\"><d:prop><d:getcontentlength/></d:prop></d:propfind>"
    val xml = execute("PROPFIND", bytes = query.toByteArray()).decodeToString()
    require(!xml.contains("<!DOCTYPE", true) && !xml.contains("<!ENTITY", true))
    val parser =
        DocumentBuilderFactory.newInstance()
            .apply {
              isNamespaceAware = true
              isExpandEntityReferences = false
            }
            .newDocumentBuilder()
    parser.setEntityResolver { _, _ -> InputSource(StringReader("")) }
    val nodes = parser.parse(InputSource(StringReader(xml))).getElementsByTagNameNS("DAV:", "href")
    val dir = root.pathSegments.filter { it.isNotEmpty() }
    return (0 until nodes.length)
        .mapNotNull { i ->
          val file = root.resolve(nodes.item(i).textContent.trim()) ?: return@mapNotNull null
          val parts = file.pathSegments.filter { it.isNotEmpty() }
          val name = parts.lastOrNull() ?: return@mapNotNull null
          // 坚果云返回小写百分号编码（%e5%b2%81…），不能直接比较 HttpUrl 字符串；
          // 改用解码后的目录分段与主机信息判定是否位于当前目录。
          val sameDirectory =
              file.scheme == root.scheme &&
                  file.host == root.host &&
                  file.port == root.port &&
                  parts.size == dir.size + 1 &&
                  parts.dropLast(1) == dir
          name.takeIf { sameDirectory && isBackup(it) }
        }
        .distinct()
  }

  override fun check(): Int {
    fun attempt(): Int {
      val count = list().size
      val probe = "suiyu-probe-${UUID.randomUUID().toString().replace("-", "")}.tmp"
      execute("PUT", probe, "ok".toByteArray())
      try {
        execute("DELETE", probe)
      } catch (e: DavException) {
        throw DavException(e.status, "DELETE(probe)", e.url, e.detail)
      }
      return count
    }
    return try {
      attempt()
    } catch (e: DavException) {
      // 目录不存在（404/409）时自动逐级 MKCOL 后再试一次，不让用户手动点创建。
      if (e.status == 404 || e.status == 409) {
        createDirectory()
        attempt()
      } else throw e
    }
  }

  /** 逐级 MKCOL 创建当前配置的远程目录；已存在的层级（405/301）跳过。 */
  fun createDirectory() {
    var url = root.newBuilder().encodedPath("/").build()
    for (segment in root.pathSegments.filter { it.isNotEmpty() }) {
      url = url.newBuilder().addPathSegment(segment).build()
      val collection = url.newBuilder().encodedPath(url.encodedPath.trimEnd('/') + "/").build()
      try {
        executeOn("MKCOL", collection)
      } catch (e: DavException) {
        // 已存在的层级可能返回 405/301；坚果云对 /dav/ 根集合返回 403，继续创建下一级子目录即可。
        if (e.status != 405 && e.status != 301 && e.status != 403) throw e
      }
    }
  }

  override fun put(name: String, bytes: ByteArray) {
    try {
      execute("PUT", name, bytes)
    } catch (e: DavException) {
      if (e.status == 404 || e.status == 409) {
        createDirectory()
        execute("PUT", name, bytes)
      } else throw e
    }
  }

  override fun delete(name: String) {
    execute("DELETE", name)
  }

  override fun get(name: String) = execute("GET", name)
}
