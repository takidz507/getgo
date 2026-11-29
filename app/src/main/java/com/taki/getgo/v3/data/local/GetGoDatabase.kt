package com.taki.getgo.v3.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * GetGo v3 Room database (version 2 — Phase 2 adds the format
 * options columns on `downloads`).
 *
 * - downloads: every job the user started, its progress and its
 *   pause/resume state, so a queue survives leaving the app and
 *   even a process restart.
 * - playlists + playlist_items: beta playlist support (the v3
 *   prompt includes it; the main GetGo repo stays untouched).
 * - metadata_cache: title/thumbnail/formats per link, 24h TTL.
 *
 * exportSchema is off on purpose for a beta: the schema is still
 * moving, and no migration path is promised yet. The database is
 * built with fallbackToDestructiveMigration for the same reason —
 * a beta may drop the tables on a schema bump; before any public
 * release, turn schema export on and add real migrations.
 */
@Database(
    entities = [
        DownloadItemEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        MetadataEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class GetGoDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun metadataDao(): MetadataDao

    companion object {
        const val NAME = "getgo_v3.db"
    }
}
