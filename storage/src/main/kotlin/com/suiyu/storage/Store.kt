package com.suiyu.storage

import android.content.Context
import androidx.room.*
import com.suiyu.domain.*
import java.io.File
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

@Entity(tableName = "records")
data class Record(@PrimaryKey val id: String, val type: String, val body: String)

@Dao
interface Records {
  @Query("SELECT * FROM records ORDER BY id") fun watch(): Flow<List<Record>>

  @Query("SELECT * FROM records ORDER BY id") suspend fun all(): List<Record>

  @Query("SELECT * FROM records WHERE id = :key") suspend fun find(key: String): Record?

  @Upsert suspend fun put(rows: List<Record>)

  @Query("DELETE FROM records WHERE id = :key") suspend fun delete(key: String)

  @Query("DELETE FROM records WHERE type = 'focus' AND id = :key AND body = :expected")
  suspend fun deleteFocus(key: String, expected: String): Int

  @Query("DELETE FROM records") suspend fun clear()
}

@Database(entities = [Record::class], version = 1)
abstract class SuiyuDatabase : RoomDatabase() {
  abstract fun records(): Records
}

private fun List<Record>.decode() =
    Snapshot(
        events = filter { it.type == "event" }.map { Json.decodeFromString<Event>(it.body) },
        sessions = filter { it.type == "focus" }.map { Json.decodeFromString<FocusLog>(it.body) },
        prefs =
            find { it.id == "settings" }?.let { Json.decodeFromString<Preferences>(it.body) }
                ?: Preferences(),
        backup = BackupPreferences(),
    )

private fun Event.row() = Record(id, "event", Json.encodeToString(this))

private fun FocusLog.row() = Record(id, "focus", Json.encodeToString(this))

private fun Preferences.row() = Record("settings", "settings", Json.encodeToString(this))

class SuiyuStore(context: Context) {
  private val db = Room.databaseBuilder(context, SuiyuDatabase::class.java, "suiyu.db").build()
  private val dao = db.records()
  val media = File(context.filesDir, "photos")
  val changes = dao.watch().map { it.decode() }

  suspend fun snapshot() = dao.all().decode()

  suspend fun settings(value: Preferences) = dao.put(listOf(value.row()))

  suspend fun log(value: FocusLog) = dao.put(listOf(value.row()))

  suspend fun deleteFocus(value: FocusLog) {
    check(dao.deleteFocus(value.id, value.row().body) == 1) { "记录已变更或已删除，请重新查看" }
  }

  suspend fun save(event: Event) = db.withTransaction {
    event.validate()
    val old = dao.find(event.id)?.let { Json.decodeFromString<Event>(it.body) }
    check((old?.revision ?: 0L) == event.revision) { "事项已变更，请重新打开" }
    dao.put(listOf(event.copy(revision = event.revision + 1).row()))
  }

  suspend fun reorder(entries: List<Event>) = db.withTransaction {
    entries.forEachIndexed { i, e -> save(e.copy(rank = i.toLong())) }
  }

  suspend fun purge() = db.withTransaction {
    val cutoff = System.currentTimeMillis() - 30L * 86400000L
    snapshot()
        .events
        .filter { it.state == State.TRASH && (it.deletedAt ?: Long.MAX_VALUE) < cutoff }
        .forEach { dao.delete(it.id) }
  }

  suspend fun replace(expected: Snapshot, incoming: Snapshot) = db.withTransaction {
    incoming.validate()
    check(snapshot() == expected) { "还原期间数据有更新，请重新预览" }
    dao.clear()
    dao.put(
        incoming.events.map { it.row() } +
            incoming.sessions.map { it.row() } +
            incoming.prefs.row(),
    )
  }
}

fun Snapshot.validate() {
  require(format == 1 && events.size <= 20000 && sessions.size <= 100000) { "版本或记录数不受支持" }
  require(prefs.appearance in setOf("AUTO", "LIGHT", "DARK"))
  val ids = HashSet<String>()
  events.forEach {
    it.validate()
    require(ids.add(it.id))
  }
  sessions.forEach {
    UUID.fromString(it.id)
    LocalDate.parse(it.date)
    require(ids.add(it.id) && it.seconds in 1..86400 && it.title.length <= 80)
  }
}
