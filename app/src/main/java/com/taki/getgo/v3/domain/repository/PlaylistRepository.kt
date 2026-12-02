package com.taki.getgo.v3.domain.repository

import com.taki.getgo.v3.domain.model.Playlist
import kotlinx.coroutines.flow.Flow

/** Beta playlist storage. The v3 prompt includes playlists; the main GetGo repo stays untouched. */
interface PlaylistRepository {
    fun observePlaylists(): Flow<List<Playlist>>
    fun observeItems(playlistId: String): Flow<List<PlaylistItem>>
    suspend fun savePlaylist(playlist: Playlist, items: List<PlaylistItem>)
    suspend fun markItemDownloaded(playlistId: String, url: String)
    suspend fun setItemSelected(playlistId: String, url: String, selected: Boolean)
    suspend fun nextPendingItems(playlistId: String): List<PlaylistItem>
    suspend fun deletePlaylist(playlistId: String)
    /** Beta3: delete specific items (single or multi-select). */
    suspend fun deletePlaylistItems(playlistId: String, urls: List<String>)
}

data class PlaylistItem(
    val playlistId: String,
    val url: String,
    val title: String,
    val position: Int,
    val selected: Boolean,
    val downloaded: Boolean
)
