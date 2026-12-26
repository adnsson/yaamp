package adnsson.musicplayer.data.playlist

import adnsson.musicplayer.data.backup.RestoredPlaylistInput
import adnsson.musicplayer.model.PlaylistEntity
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import org.json.JSONArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

class PlaylistDao(private val dbHelper: AppDatabase) {
    private val _playlistsFlow = MutableStateFlow<List<PlaylistEntity>>(emptyList())
    private val refreshLock = Any()

    @Volatile
    private var loaded = false

    private fun Cursor.toPlaylistEntity(): PlaylistEntity {
        val trackIdCol = getColumnIndexOrThrow("currentTrackId")
        val coverCol = getColumnIndex("coverUri")
        return PlaylistEntity(
            id = getLong(getColumnIndexOrThrow("id")),
            name = getString(getColumnIndexOrThrow("name")),
            trackIds = readIds(this, "trackIdsJson", "trackIds"),
            playbackOrderIds = readIds(this, "playbackOrderIdsJson", "playbackOrderIds"),
            currentTrackId = if (isNull(trackIdCol)) null else getLong(trackIdCol),
            lastPositionMs = getLong(getColumnIndexOrThrow("lastPositionMs")),
            isShuffled = getInt(getColumnIndexOrThrow("isShuffled")) == 1,
            hasStarted = getInt(getColumnIndexOrThrow("hasStarted")) == 1,
            coverUri = if (coverCol >= 0 && !isNull(coverCol)) getString(coverCol) else null
        )
    }

    /**
     * Membaca ulang seluruh tabel lalu meng-emit. Mahal: hanya untuk perubahan struktur playlist,
     * bukan untuk update progres pemutaran. Disinkronkan agar hasil lama tidak menimpa yang baru.
     */
    private fun refreshFlow() = synchronized(refreshLock) {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<PlaylistEntity>()
        db.query("playlists", null, null, null, null, null, "id DESC").use { c ->
            while (c.moveToNext()) {
                list.add(c.toPlaylistEntity())
            }
        }
        _playlistsFlow.value = list
        loaded = true
    }

    /** Pemuatan awal dilakukan di IO saat flow pertama kali dikoleksi, bukan di main thread saat konstruksi. */
    private suspend fun ensureLoaded() {
        if (!loaded) withContext(Dispatchers.IO) { if (!loaded) refreshFlow() }
    }

    fun observeAllPlaylists(): Flow<List<PlaylistEntity>> =
        _playlistsFlow.asStateFlow().onStart { ensureLoaded() }

    suspend fun insertPlaylist(playlist: PlaylistEntity): Long = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("name", playlist.name)
            putIdLists(this, playlist.trackIds, playlist.playbackOrderIds)
            if (playlist.currentTrackId != null) put("currentTrackId", playlist.currentTrackId) else putNull("currentTrackId")
            put("lastPositionMs", playlist.lastPositionMs)
            put("isShuffled", if (playlist.isShuffled) 1 else 0)
            put("hasStarted", if (playlist.hasStarted) 1 else 0)
            if (playlist.coverUri != null) put("coverUri", playlist.coverUri) else putNull("coverUri")
        }
        val id = dbHelper.writableDatabase.insert("playlists", null, values)
        refreshFlow()
        id
    }

    suspend fun updatePlaylist(playlist: PlaylistEntity) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("name", playlist.name)
            putIdLists(this, playlist.trackIds, playlist.playbackOrderIds)
            if (playlist.currentTrackId != null) put("currentTrackId", playlist.currentTrackId) else putNull("currentTrackId")
            put("lastPositionMs", playlist.lastPositionMs)
            put("isShuffled", if (playlist.isShuffled) 1 else 0)
            put("hasStarted", if (playlist.hasStarted) 1 else 0)
            if (playlist.coverUri != null) put("coverUri", playlist.coverUri) else putNull("coverUri")
        }
        dbHelper.writableDatabase.update("playlists", values, "id = ?", arrayOf(playlist.id.toString()))
        refreshFlow()
    }

    suspend fun updatePlaybackProgress(playlistId: Long, trackId: Long, positionMs: Long) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("currentTrackId", trackId)
            put("lastPositionMs", positionMs)
            put("hasStarted", 1)
        }
        dbHelper.writableDatabase.update("playlists", values, "id = ?", arrayOf(playlistId.toString()))

        // Cukup tambal entitas di memori; tidak perlu membaca ulang seluruh tabel tiap update progres.
        _playlistsFlow.update { list ->
            if (list.none { it.id == playlistId }) {
                list
            } else {
                list.map {
                    if (it.id == playlistId) {
                        it.copy(currentTrackId = trackId, lastPositionMs = positionMs, hasStarted = true)
                    } else {
                        it
                    }
                }
            }
        }
    }

    suspend fun updatePlaybackSession(
        playlistId: Long,
        orderIds: List<Long>,
        trackId: Long,
        positionMs: Long,
        isShuffled: Boolean
    ) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("playbackOrderIds", orderIds.joinToString(","))
            put("playbackOrderIdsJson", encodeIds(orderIds))
            put("currentTrackId", trackId)
            put("lastPositionMs", positionMs)
            put("isShuffled", if (isShuffled) 1 else 0)
            put("hasStarted", 1)
        }
        dbHelper.writableDatabase.update("playlists", values, "id = ?", arrayOf(playlistId.toString()))
        refreshFlow()
    }

    suspend fun deletePlaylist(playlist: PlaylistEntity) = withContext(Dispatchers.IO) {
        dbHelper.writableDatabase.delete("playlists", "id = ?", arrayOf(playlist.id.toString()))
        refreshFlow()
    }

    suspend fun getAllPlaylistsSnapshot(): List<PlaylistEntity> = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<PlaylistEntity>()
        db.query("playlists", null, null, null, null, null, "id DESC").use { c ->
            while (c.moveToNext()) {
                list.add(c.toPlaylistEntity())
            }
        }
        list
    }

    /**
     * Memulihkan daftar playlist beserta progres pemutarannya.
     * Jika playlist dengan nama yang sama sudah ada, data & progresnya diperbarui;
     * jika belum ada, playlist baru dibuat.
     * @return Map<oldPlaylistId, newPlaylistId> untuk memperbarui HomePinKey.PLAYLIST.
     */
    suspend fun restorePlaylists(items: List<RestoredPlaylistInput>): Map<Long, Long> =
        withContext(Dispatchers.IO) {
            val idMap = mutableMapOf<Long, Long>()
            val existingByName = getAllPlaylistsSnapshot()
                .associateBy { it.name.trim().lowercase() }
            val db = dbHelper.writableDatabase

            db.beginTransaction()
            try {
                for (item in items) {
                    val values = ContentValues().apply {
                        put("name", item.name)
                        put("trackIds", item.trackIds.joinToString(","))
                        put("playbackOrderIds", item.playbackOrderIds.joinToString(","))
                        put("trackIdsJson", encodeIds(item.trackIds))
                        put("playbackOrderIdsJson", encodeIds(item.playbackOrderIds))
                        if (item.currentTrackId != null) {
                            put("currentTrackId", item.currentTrackId)
                        } else {
                            putNull("currentTrackId")
                        }
                        put("lastPositionMs", item.lastPositionMs)
                        put("isShuffled", if (item.isShuffled) 1 else 0)
                        put("hasStarted", if (item.hasStarted) 1 else 0)
                        item.coverUri?.let { put("coverUri", it) }
                    }

                    val existing = existingByName[item.name.trim().lowercase()]
                    val finalId = if (existing != null) {
                        // Playlist dengan nama sama tidak ditimpa: lagu dari cadangan digabung ke akhir,
                        // sedangkan progres dan urutan putar yang sudah ada dipertahankan.
                        val known = existing.trackIds.toHashSet()
                        val added = item.trackIds.filter { known.add(it) }
                        if (added.isNotEmpty()) {
                            val merged = ContentValues().apply {
                                put("trackIds", (existing.trackIds + added).joinToString(","))
                                put("trackIdsJson", encodeIds(existing.trackIds + added))
                                val mergedOrder = existing.playbackOrderIds.ifEmpty { existing.trackIds } + added
                                put("playbackOrderIds", mergedOrder.joinToString(","))
                                put("playbackOrderIdsJson", encodeIds(mergedOrder))
                            }
                            db.update("playlists", merged, "id = ?", arrayOf(existing.id.toString()))
                        }
                        if (existing.coverUri.isNullOrBlank() && item.coverUri != null) {
                            val cover = ContentValues().apply { put("coverUri", item.coverUri) }
                            db.update("playlists", cover, "id = ?", arrayOf(existing.id.toString()))
                        }
                        existing.id
                    } else {
                        db.insert("playlists", null, values)
                    }

                    if (item.oldId > 0L && finalId > 0L) {
                        idMap[item.oldId] = finalId
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            refreshFlow()
            idMap
        }

    private fun readIds(cursor: Cursor, jsonColumn: String, legacyColumn: String): List<Long> {
        val jsonIndex = cursor.getColumnIndex(jsonColumn)
        if (jsonIndex >= 0 && !cursor.isNull(jsonIndex)) {
            val decoded = decodeIds(cursor.getString(jsonIndex))
            if (decoded.isNotEmpty()) return decoded
            // An intentionally empty JSON list is authoritative; do not resurrect legacy values.
            if (cursor.getString(jsonIndex) == "[]") return emptyList()
        }
        val legacyIndex = cursor.getColumnIndex(legacyColumn)
        return if (legacyIndex >= 0 && !cursor.isNull(legacyIndex)) {
            cursor.getString(legacyIndex).orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }
        } else emptyList()
    }

    private fun putIdLists(values: ContentValues, tracks: List<Long>, order: List<Long>) {
        // Keep legacy CSV columns populated for safe downgrade to app versions <= 2.
        values.put("trackIds", tracks.joinToString(","))
        values.put("playbackOrderIds", order.joinToString(","))
        values.put("trackIdsJson", encodeIds(tracks))
        values.put("playbackOrderIdsJson", encodeIds(order))
    }

    private fun encodeIds(ids: List<Long>): String = JSONArray().apply {
        ids.forEach { put(it) }
    }.toString()

    private fun decodeIds(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (index in 0 until array.length()) {
                    val value = array.optLong(index, Long.MIN_VALUE)
                    if (value != Long.MIN_VALUE) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }
}

class AppDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "adnsson_music.db", null, 3) {

    private val dao by lazy { PlaylistDao(this) }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                trackIds TEXT NOT NULL,
                playbackOrderIds TEXT NOT NULL,
                trackIdsJson TEXT NOT NULL DEFAULT '[]',
                playbackOrderIdsJson TEXT NOT NULL DEFAULT '[]',
                currentTrackId INTEGER,
                lastPositionMs INTEGER NOT NULL DEFAULT 0,
                isShuffled INTEGER NOT NULL DEFAULT 0,
                hasStarted INTEGER NOT NULL DEFAULT 0,
                coverUri TEXT
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // SQLiteOpenHelper already wraps onUpgrade in a transaction.
        if (oldVersion < 2 && !hasColumn(db, "playlists", "coverUri")) {
            db.execSQL("ALTER TABLE playlists ADD COLUMN coverUri TEXT")
        }
        if (!hasColumn(db, "playlists", "trackIdsJson")) {
            db.execSQL("ALTER TABLE playlists ADD COLUMN trackIdsJson TEXT NOT NULL DEFAULT '[]'")
        }
        if (!hasColumn(db, "playlists", "playbackOrderIdsJson")) {
            db.execSQL("ALTER TABLE playlists ADD COLUMN playbackOrderIdsJson TEXT NOT NULL DEFAULT '[]'")
        }
        // Convert every legacy CSV list transactionally; keep CSV columns for downgrade compatibility.
        val legacyRows = mutableListOf<Triple<Long, String, String>>()
        db.query("playlists", arrayOf("id", "trackIds", "playbackOrderIds"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                legacyRows += Triple(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty())
            }
        }
        legacyRows.forEach { (id, rawTracks, rawOrder) ->
            val tracks = rawTracks.split(',').mapNotNull { it.trim().toLongOrNull() }
            val order = rawOrder.split(',').mapNotNull { it.trim().toLongOrNull() }
            val values = ContentValues().apply {
                put("trackIdsJson", JSONArray().apply { tracks.forEach { put(it) } }.toString())
                put("playbackOrderIdsJson", JSONArray().apply { order.forEach { put(it) } }.toString())
            }
            db.update("playlists", values, "id = ?", arrayOf(id.toString()))
        }
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v3 keeps the legacy CSV columns in sync, so older app versions can continue reading data.
        // Do not drop newer columns or data during downgrade.
        Log.w("PlaylistDatabase", "Downgrading database schema $oldVersion -> $newVersion; preserving all columns")
    }

    private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean =
        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            var found = false
            while (cursor.moveToNext()) if (cursor.getString(nameIndex) == column) found = true
            found
        }

    fun playlistDao(): PlaylistDao = dao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppDatabase(context).also { INSTANCE = it }
            }
        }
    }
}
