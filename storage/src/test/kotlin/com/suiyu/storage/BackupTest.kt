package com.suiyu.storage

import com.suiyu.domain.*
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class BackupTest {
  @Test
  fun portableArchive() {
    val dir = Files.createTempDirectory("suiyu-test").toFile()
    val pixel = byteArrayOf(1, 2, 3)
    val image = dir.resolve(digest(pixel))
    val key = "suiyu-test-passphrase"
    val e = Event(title = "生日", date = "2025-07-25", lunar = true, photo = image.name)
    val backup =
        BackupPreferences(
            localEnabled = true,
            localFolder = "content://tree/primary%3ADocuments",
            webdavEnabled = true,
            webdavServer = "https://dav.jianguoyun.com/dav/岁予/",
            webdavUser = "demo@example.com",
            webdavCredential = "app-password",
            autoBackup = true,
            period = 3,
            keep = 10,
            unmetered = false,
        )
    val snap =
        Snapshot(events = listOf(e), sessions = emptyList(), prefs = Preferences(), backup = backup)
    try {
      assertTrue(runCatching { pack(snap, dir, key) }.isFailure)
      image.writeBytes(pixel)
      val raw = pack(snap, dir, key)
      val recovered = inspect(raw, key)
      assertEquals(snap, recovered.snapshot)
      assertEquals(backup, recovered.snapshot.backup)
      assertArrayEquals(pixel, recovered.photos[image.name])
      assertTrue(runCatching { inspect(raw, "not-the-password") }.isFailure)
      raw[raw.lastIndex] = raw.last().inc()
      assertTrue(runCatching { inspect(raw, key) }.isFailure)
      assertTrue(runCatching { snap.copy(events = listOf(e, e)).validate() }.isFailure)
    } finally {
      image.delete()
      dir.delete()
    }
  }
}
