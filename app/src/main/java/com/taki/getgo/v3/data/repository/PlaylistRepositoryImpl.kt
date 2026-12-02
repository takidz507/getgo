package com.taki.getgo.v3.data.repository

import com.taki.getgo.v3.data.local.PlaylistDao
import com.taki.getgo.v3.data.local.PlaylistItemEntity
import com.taki.getgo.v3.data.local.toDomain
import com.taki.getgo.v3.data.local.toEntity
import com.taki.getgo.v3.domain.model.Playlist
import com.taki.getgo.v3.domain.repository.PlaylistItem
import com.taki.getgo.v3.domain.repository.PlaylistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistRepositoryImpl @Inject constructor(
    private val dao: PlaylistDao
) : PlaylistRepository {

    override fun observePlaylists(): Flow<List<Playlist>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeItems(playlistId: String): Flow<List<PlaylistItem>> =
        dao.observeItems(playlistId).map { list -> list.map { it.toDomain() } }

    override suspend fun savePlaylist(playlist: Playlist, items: List<PlaylistItem>) {
        dao.upsertPlaylist(playlist.toEntity())
        dao.upsertItems(items.map { it.toEntity() })
    }

    override suspend fun markItemDownloaded(playlistId: String, url: String) {
        dao.markItemDownloaded(playlistId, url)
        dao.incrementDownloaded(playlistId)
    }

    override suspend fun setItemSelected(playlistId: String, url: String, selected: Boolean) {
        dao.setItemSelected(playlistId, url, selected)
    }

    override suspend fun nextPendingItems(playlistId: String): List<PlaylistItem> =
        dao.nextPendingItems(playlistId).map { it.toDomain() }

    override suspend fun deletePlaylist(playlistId: String) {
        dao.deleteItems(playlistId)
        dao.deletePlaylist(playlistId)
    }

    override suspend fun deletePlaylistItems(playlistId: String, urls: List<String>) {
        if (urls.isEmpty()) return
        // Count first: the downloaded counter is denormalised and
        // must drop for deleted items that were downloaded.
        dao.decrementDownloadedForDeleted(playlistId, urls)
        dao.deleteItemsByUrls(playlistId, urls)
    }
}

private fun PlaylistItemEntity.toDomain(): PlaylistItem = PlaylistItem(
    playlistId = playlistId,
    url = url,
    title = title,
    position = position,
    selected = selected,
    downloaded = downloaded
)

private fun PlaylistItem.toEntity(): PlaylistItemEntity = PlaylistItemEntity(
    playlistId = playlistId,
    url = url,
    title = title,
    position = position,
    selected = selected,
    downloaded = downloaded
)
