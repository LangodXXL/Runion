package com.solyakov.runion.core.network

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class HistoryItem(val id: String, val name: String, val mine: Boolean, val text: String?)

class History(private val path: String) {
    private val lock = Mutex()
    private val revision = MutableStateFlow(0)
    val updates = revision.asStateFlow()

    private val database by lazy {
        BundledSQLiteDriver().open(path).also { db ->
            db.prepare("""CREATE TABLE IF NOT EXISTS message_part (
                owner INTEGER, room TEXT, id TEXT, part INTEGER, total INTEGER,
                name TEXT, mine INTEGER, content BLOB,
                PRIMARY KEY(owner, room, id, mine, part)
            )""").use { it.step() }
        }
    }

    internal suspend fun add(owner: Long, room: String, part: Fragment, mine: Boolean) = withContext(Dispatchers.IO) {
        lock.withLock {
            database.prepare("INSERT OR IGNORE INTO message_part VALUES (?, ?, ?, ?, ?, ?, ?, ?)").use {
                it.bindLong(1, owner)
                it.bindText(2, room)
                it.bindText(3, part.id)
                it.bindLong(4, part.index.toLong())
                it.bindLong(5, part.count.toLong())
                it.bindText(6, part.name)
                it.bindLong(7, if (mine) 1 else 0)
                it.bindBlob(8, part.bytes)
                it.step()
            }
            revision.value++
        }
    }

    suspend fun list(owner: Long, room: String): List<HistoryItem> = withContext(Dispatchers.IO) {
        lock.withLock {
            database.prepare("""SELECT id, name, mine, CASE WHEN name = '' THEN content END
                FROM message_part WHERE owner = ? AND room = ? GROUP BY id, mine
                HAVING count(*) = max(total) ORDER BY min(rowid)""").use {
                it.bindLong(1, owner)
                it.bindText(2, room)
                buildList {
                    while (it.step()) {
                        val name = it.getText(1)
                        add(HistoryItem(it.getText(0), name, it.getLong(2) != 0L,
                            if (name.isEmpty()) it.getBlob(3).decodeToString() else null))
                    }
                }
            }
        }
    }

    suspend fun save(owner: Long, room: String, item: HistoryItem, write: suspend (ByteArray) -> Unit) =
        withContext(Dispatchers.IO) {
            lock.withLock {
                database.prepare("""SELECT content FROM message_part
                    WHERE owner = ? AND room = ? AND id = ? AND mine = ? ORDER BY part""").use {
                    it.bindLong(1, owner)
                    it.bindText(2, room)
                    it.bindText(3, item.id)
                    it.bindLong(4, if (item.mine) 1 else 0)
                    while (it.step()) write(it.getBlob(0))
                }
            }
        }
}
