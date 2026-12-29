package com.rgplayer.shared.db

interface SqlRow {
    fun getString(column: String): String?
    fun getLong(column: String): Long?
    fun getInt(column: String): Int?
    fun getDouble(column: String): Double?
}

interface SqlDatabase {
    val dbPath: String
    fun execute(sql: String, args: List<Any?> = emptyList())
    fun <T> query(sql: String, args: List<Any?> = emptyList(), mapper: (SqlRow) -> T): List<T>
    fun <T> transaction(block: () -> T): T
    fun checkpoint()
    fun close()
}

object RgPlayerSchema {
    const val SCHEMA_VERSION = 5

    val CREATE_STATEMENTS = listOf(
        """
        CREATE TABLE IF NOT EXISTS meta (
            key TEXT PRIMARY KEY NOT NULL,
            value TEXT NOT NULL
        );
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS library_roots (
            id TEXT PRIMARY KEY NOT NULL,
            uri TEXT NOT NULL UNIQUE,
            display_name TEXT NOT NULL,
            added_at INTEGER NOT NULL
        );
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS tracks (
            id TEXT PRIMARY KEY NOT NULL,
            content_hash TEXT NOT NULL,
            previous_content_hash TEXT,
            relative_path TEXT NOT NULL,
            local_uri TEXT NOT NULL,
            file_name TEXT NOT NULL,
            file_size INTEGER NOT NULL DEFAULT 0,
            file_modified_at INTEGER NOT NULL DEFAULT 0,
            title TEXT NOT NULL,
            artist TEXT NOT NULL,
            album TEXT NOT NULL,
            album_artist TEXT NOT NULL DEFAULT '',
            year INTEGER,
            genre TEXT NOT NULL DEFAULT '',
            track_number INTEGER,
            duration_ms INTEGER NOT NULL DEFAULT 0,
            artwork_path TEXT,
            added_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            is_available_locally INTEGER NOT NULL DEFAULT 1,
            metadata_verified INTEGER NOT NULL DEFAULT 0,
            bpm REAL,
            musical_key TEXT,
            energy REAL,
            brightness REAL,
            play_count INTEGER NOT NULL DEFAULT 0,
            skip_count INTEGER NOT NULL DEFAULT 0,
            last_played_at INTEGER
        );
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS idx_tracks_content_hash ON tracks(content_hash);",
        "CREATE INDEX IF NOT EXISTS idx_tracks_relative_path ON tracks(relative_path);",
        "CREATE INDEX IF NOT EXISTS idx_tracks_artist ON tracks(artist);",
        """
        CREATE TABLE IF NOT EXISTS playlists (
            id TEXT PRIMARY KEY NOT NULL,
            name TEXT NOT NULL,
            description TEXT NOT NULL DEFAULT '',
            cover_path TEXT,
            cover_data TEXT,
            created_at INTEGER NOT NULL,
            updated_at INTEGER NOT NULL,
            sort_order TEXT NOT NULL DEFAULT 'CUSTOM',
            sort_direction TEXT NOT NULL DEFAULT 'ASC',
            is_pinned INTEGER NOT NULL DEFAULT 0,
            deleted_at INTEGER
        );
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS playlist_tracks (
            playlist_id TEXT NOT NULL,
            track_id TEXT NOT NULL,
            position INTEGER NOT NULL,
            added_at INTEGER NOT NULL,
            PRIMARY KEY (playlist_id, track_id),
            FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE,
            FOREIGN KEY (track_id) REFERENCES tracks(id) ON DELETE CASCADE
        );
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS idx_playlist_tracks_playlist ON playlist_tracks(playlist_id, position);",
        """
        CREATE TABLE IF NOT EXISTS lyrics (
            track_id TEXT PRIMARY KEY NOT NULL,
            content_hash TEXT NOT NULL,
            synced_lrc TEXT,
            plain_lyrics TEXT,
            source TEXT NOT NULL DEFAULT 'manual',
            updated_at INTEGER NOT NULL,
            FOREIGN KEY (track_id) REFERENCES tracks(id) ON DELETE CASCADE
        );
        """.trimIndent(),
        "CREATE INDEX IF NOT EXISTS idx_lyrics_hash ON lyrics(content_hash);",
        """
        CREATE TABLE IF NOT EXISTS sync_state (
            key TEXT PRIMARY KEY NOT NULL,
            value TEXT NOT NULL
        );
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS context_resume_points (
            context_key TEXT PRIMARY KEY NOT NULL,
            context_type TEXT NOT NULL,
            context_id TEXT NOT NULL,
            track_id TEXT NOT NULL,
            track_content_hash TEXT NOT NULL DEFAULT '',
            track_relative_path TEXT NOT NULL DEFAULT '',
            track_file_name TEXT NOT NULL DEFAULT '',
            track_title TEXT NOT NULL DEFAULT '',
            position_ms INTEGER NOT NULL DEFAULT 0,
            updated_at INTEGER NOT NULL,
            deleted_at INTEGER
        );
        """.trimIndent(),
    )

    private val V2_MIGRATION_COLUMNS = listOf(
        "previous_content_hash" to "ALTER TABLE tracks ADD COLUMN previous_content_hash TEXT",
        "bpm" to "ALTER TABLE tracks ADD COLUMN bpm REAL",
        "musical_key" to "ALTER TABLE tracks ADD COLUMN musical_key TEXT",
        "energy" to "ALTER TABLE tracks ADD COLUMN energy REAL",
        "brightness" to "ALTER TABLE tracks ADD COLUMN brightness REAL",
        "play_count" to "ALTER TABLE tracks ADD COLUMN play_count INTEGER NOT NULL DEFAULT 0",
        "skip_count" to "ALTER TABLE tracks ADD COLUMN skip_count INTEGER NOT NULL DEFAULT 0",
        "last_played_at" to "ALTER TABLE tracks ADD COLUMN last_played_at INTEGER",
    )

    fun initialize(db: SqlDatabase) {
        db.transaction {
            db.execute("PRAGMA foreign_keys = ON;")
            for (stmt in CREATE_STATEMENTS) {
                db.execute(stmt)
            }
            val existingCols = db.query("PRAGMA table_info(tracks)") { it.getString("name") ?: "" }.toSet()
            for ((col, alterStmt) in V2_MIGRATION_COLUMNS) {
                if (col !in existingCols) {
                    db.execute(alterStmt)
                }
            }
            db.execute("CREATE INDEX IF NOT EXISTS idx_tracks_previous_content_hash ON tracks(previous_content_hash);")
            val playlistCols = db.query("PRAGMA table_info(playlists)") { it.getString("name") ?: "" }.toSet()
            if ("cover_data" !in playlistCols) {
                db.execute("ALTER TABLE playlists ADD COLUMN cover_data TEXT")
            }
            val resumeCols = db.query("PRAGMA table_info(context_resume_points)") { it.getString("name") ?: "" }.toSet()
            if ("deleted_at" !in resumeCols) {
                db.execute("ALTER TABLE context_resume_points ADD COLUMN deleted_at INTEGER")
            }
            db.execute(
                "INSERT OR REPLACE INTO meta(key, value) VALUES (?, ?)",
                listOf("schema_version", SCHEMA_VERSION.toString()),
            )
        }
    }
}
