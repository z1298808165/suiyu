package com.suiyu.storage

import com.suiyu.domain.Snapshot
import java.io.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.*
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.Json

fun digest(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

const val MAX_BYTES = 24 * 1024 * 1024
private val magic = "SUIYU001".toByteArray()

fun InputStream.bounded(limit: Int = MAX_BYTES): ByteArray {
  val out = ByteArrayOutputStream()
  val buffer = ByteArray(16384)
  while (true) {
    val count = read(buffer)
    if (count < 0) break
    require(count + out.size() <= limit) { "单份备份超过 24 MiB 限制" }
    out.write(buffer, 0, count)
  }
  return out.toByteArray()
}

private fun cipher(mode: Int, password: String, header: ByteArray): Cipher {
  val spec = PBEKeySpec(password.toCharArray(), header.copyOfRange(8, 24), 600000, 256)
  val key =
      try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
      } finally {
        spec.clearPassword()
      }
  return Cipher.getInstance("AES/GCM/NoPadding").apply {
    init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, header.copyOfRange(24, 36)))
    updateAAD(header)
    key.fill(0)
  }
}

data class ImportPlan(val snapshot: Snapshot, val photos: Map<String, ByteArray>) {
  fun install(dir: File) {
    dir.mkdirs()
    for ((name, data) in photos) {
      require(digest(data) == name)
      val dest = File(dir, name)
      if (dest.exists() && digest(dest.readBytes()) == name) continue
      val temp = File.createTempFile("verified", null, dir)
      try {
        temp.writeBytes(data)
        check(temp.renameTo(dest))
      } finally {
        temp.delete()
      }
    }
  }
}

fun pack(snapshot: Snapshot, dir: File, password: String): ByteArray {
  require(password.length >= 8) { "备份口令至少 8 位" }
  snapshot.validate()
  val buffer = ByteArrayOutputStream()
  val json = Json.encodeToString(snapshot).toByteArray()
  var total = json.size.toLong()
  require(total <= MAX_BYTES)
  ZipOutputStream(buffer).use { zip ->
    zip.putNextEntry(ZipEntry("data.json"))
    zip.write(json)
    zip.closeEntry()
    for (hash in snapshot.events.mapNotNull { it.photo }.distinct()) {
      val file = File(dir, hash)
      total += file.length()
      require(total <= MAX_BYTES && file.length() <= 6_000_000) { "照片与记录合计不能超过 24 MiB" }
      val image = file.readBytes()
      check(digest(image) == hash) { "照片不完整" }
      zip.putNextEntry(ZipEntry(hash))
      zip.write(image)
      zip.closeEntry()
    }
  }
  require(buffer.size() + 52 <= MAX_BYTES) { "备份文件过大" }
  val header = magic + ByteArray(28).also { SecureRandom().nextBytes(it) }
  return header + cipher(Cipher.ENCRYPT_MODE, password, header).doFinal(buffer.toByteArray())
}

fun inspect(bytes: ByteArray, password: String): ImportPlan {
  require(bytes.size in 53..MAX_BYTES && bytes.take(8) == magic.toList()) { "不支持的备份格式" }
  val plain =
      cipher(Cipher.DECRYPT_MODE, password, bytes.copyOf(36)).doFinal(bytes, 36, bytes.size - 36)
  val photos = mutableMapOf<String, ByteArray>()
  return ZipInputStream(plain.inputStream()).use { zip ->
    require(zip.nextEntry?.name == "data.json")
    val data = zip.bounded()
    val snap = Json.decodeFromString<Snapshot>(data.decodeToString(throwOnInvalidSequence = true))
    snap.validate()
    val required = snap.events.mapNotNull { it.photo }.toSet()
    var left = MAX_BYTES - data.size
    while (true) {
      val entry = zip.nextEntry ?: break
      require(entry.name in required && entry.name !in photos)
      val content = zip.bounded(minOf(6_000_000, left))
      require(digest(content) == entry.name)
      photos[entry.name] = content
      left -= content.size
    }
    require(photos.keys == required) { "照片缺失" }
    ImportPlan(snap, photos)
  }
}
