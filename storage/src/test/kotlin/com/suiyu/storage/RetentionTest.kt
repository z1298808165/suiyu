package com.suiyu.storage

import org.junit.Assert.*
import org.junit.Test

class RetentionTest {
  private class Files : Destination {
    val objects = mutableMapOf<String, ByteArray>()
    var corrupt = false

    override fun list() = objects.keys.toList()

    override fun get(name: String) = objects.getValue(name)

    override fun put(name: String, bytes: ByteArray) {
      objects[name] = if (corrupt) byteArrayOf() else bytes
    }

    override fun delete(name: String) {
      objects.remove(name)
    }
  }

  @Test
  fun rotationProtectsOtherOwnersAndDamagedHistory() {
    for (keep in listOf(1, 3, 7)) {
      val files = Files()
      val owned = mutableSetOf<String>()
      val foreign = files.publish("b".repeat(32), byteArrayOf(0), 1, emptySet()) {}
      fun upload(i: Int) =
          files.publish("a".repeat(32), byteArrayOf(i.toByte()), keep, owned) { owned.add(it) }
      repeat(10) { assertFalse(upload(it).pending) }
      assertEquals(keep, files.list().count { it in owned })
      assertTrue(foreign.name in files.objects)
      if (keep > 1) {
        val history = files.list().filter { it in owned }.sortedDescending()
        files.objects[history.first()] = byteArrayOf()
        assertTrue(upload(11).pending)
        assertTrue(files.list().containsAll(history))
      }
    }
  }

  @Test
  fun verifiedBeforeRotation() {
    val store = Files()
    val own = mutableSetOf<String>()
    fun send(n: Int, keep: Int) =
        store.publish("a".repeat(32), byteArrayOf(n.toByte()), keep, own) { own.add(it) }
    val original = send(1, 1)
    store.corrupt = true
    assertTrue(runCatching { send(2, 1) }.isFailure)
    assertTrue(original.name in store.objects)
    store.corrupt = false
    store.objects["other"] = byteArrayOf()
    val latest = send(3, 1)
    assertTrue(latest.name in store.objects && "other" in store.objects)
    assertFalse(original.name in store.objects)
  }
}
