package id.rak.app.data.music

import androidx.compose.runtime.Immutable
import id.rak.app.core.NaturalOrder
import id.rak.app.core.foldForSearch
import id.rak.app.data.db.PlaylistDao
import id.rak.app.data.db.PlaylistEntity
import id.rak.app.data.db.SongEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** [songs] are those that are really there, in the order the owner gave them. */
@Immutable
data class Playlist(val id: Long, val name: String, val songs: List<SongEntity>)

/** Playlists point to songs by id, not by path: that is why they survive files being moved and renamed. */
class PlaylistRepository(private val dao: PlaylistDao, songs: Flow<List<SongEntity>>, private val now: () -> Long = System::currentTimeMillis) {

    val playlists: Flow<List<Playlist>> = combine(dao.observe(), dao.observeSongs(), songs) { lists, places, songs ->
        val byId = songs.associateBy { it.id }
        val filled = places.groupBy({ it.playlistId }, { byId[it.songId] })
        lists.map { Playlist(it.id, it.name, filled[it.id].orEmpty().filterNotNull()) }
            .map { foldForSearch(it.name) to it }.sortedWith { a, b -> NaturalOrder.compare(a.first, b.first) }.map { it.second }
    }

    suspend fun create(name: String, songs: List<Long> = emptyList()): Long = dao.create(PlaylistEntity(name = name, createdAt = now()), songs)

    suspend fun rename(id: Long, name: String) = dao.rename(id, name)

    /** Only the list. The files stay where they are. */
    suspend fun delete(id: Long) = dao.delete(id)

    /** Returns how many were not in it yet. */
    suspend fun add(id: Long, songs: List<Long>): Int = dao.append(id, songs)

    suspend fun remove(id: Long, songId: Long) = dao.remove(id, songId)

    suspend fun reorder(id: Long, songs: List<Long>) = dao.reorder(id, songs)
}
