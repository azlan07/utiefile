package id.rak.app.ui.music

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import id.rak.app.R
import id.rak.app.core.NaturalOrder
import id.rak.app.core.foldForSearch
import id.rak.app.data.db.SongEntity
import id.rak.app.data.files.name
import id.rak.app.data.music.Cover
import id.rak.app.data.music.Playlist
import id.rak.app.ui.components.Artwork

val SongEntity.cover get() = Cover(path, modifiedAt)

/** Songs of one album look alike, also without a picture. */
val SongEntity.artwork get() = Artwork.of(album ?: path.substringBeforeLast('/'))

enum class SongSort { Title, Artist, Added }

/** An album, an artist or a folder with its songs in playing order. */
@Immutable
data class SongGroup(val key: String, val name: String, val detail: String?, val songs: List<SongEntity>) {
    val first get() = songs.first()
    val lastPlayedAt = songs.maxOf { it.lastPlayedAt ?: 0 }
    val addedAt = songs.maxOf { it.addedAt }
}

enum class ListKind(@StringRes val title: Int?) { Liked(R.string.playlist_liked), Played(R.string.playlist_played), Own(null) }

/** A playlist on screen. The first two make themselves, [id] is only there for the owner's own. */
@Immutable
data class SongList(val kind: ListKind, val songs: List<SongEntity>, val id: Long = 0, val name: String = "") {
    val key get() = if (kind == ListKind.Own) id.toString() else kind.name
}

private const val MOST_PLAYED = 50

internal fun songListsOf(playlists: List<Playlist>, songs: List<SongEntity>): List<SongList> = listOf(
    SongList(ListKind.Liked, songs.filter { it.likedAt != null }.sortedByDescending { it.likedAt }),
    SongList(ListKind.Played, songs.filter { it.playCount > 0 }.sortedWith(compareByDescending<SongEntity> { it.playCount }.thenByDescending { it.lastPlayedAt }).take(MOST_PLAYED)),
) + playlists.map { SongList(ListKind.Own, it.songs, it.id, it.name) }

private const val SHORT_MILLIS = 30_000L

internal fun List<SongEntity>.withoutShort(skip: Boolean) = if (skip) filter { it.durationMs >= SHORT_MILLIS } else this

/** Folding is done once per song, not once per comparison: a library can have thousands of songs. */
private inline fun List<SongEntity>.naturally(crossinline name: (SongEntity) -> String): List<SongEntity> =
    map { foldForSearch(name(it)) to it }.sortedWith { a, b -> NaturalOrder.compare(a.first, b.first) }.map { it.second }

internal fun List<SongEntity>.sortedFor(sort: SongSort): List<SongEntity> = when (sort) {
    SongSort.Title -> naturally { it.title }
    SongSort.Artist -> naturally { "${it.artist ?: "\uFFFF"}\u0000${it.title}" } // unknown artists last
    SongSort.Added -> sortedByDescending { it.addedAt }
}

/** By album id, because "Greatest Hits" is the name of many albums. Songs without a tag do not form an album. */
internal fun albumsOf(songs: List<SongEntity>): List<SongGroup> =
    songs.filter { it.album != null }.groupBy { it.albumId?.toString() ?: it.album!! }.map { (key, group) ->
        val artists = group.mapNotNull { it.artist }.distinct()
        SongGroup(key, group.first().album!!, artists.singleOrNull(), group.sortedWith(compareBy({ it.track ?: Int.MAX_VALUE }, { it.title })))
    }.sortedByName()

internal fun artistsOf(songs: List<SongEntity>): List<SongGroup> =
    songs.filter { it.artist != null }.groupBy { foldForSearch(it.artist!!) }.map { (key, group) ->
        SongGroup(key, group.first().artist!!, null, group.sortedWith(compareBy({ it.album ?: "\uFFFF" }, { it.track ?: Int.MAX_VALUE }, { it.title })))
    }.sortedByName()

internal fun foldersOf(songs: List<SongEntity>): List<SongGroup> =
    songs.groupBy { it.path.substringBeforeLast('/') }.map { (path, group) ->
        SongGroup(path, path.substringAfterLast('/'), null, group.naturally { it.path })
    }.sortedByName()

private fun List<SongGroup>.sortedByName() = map { foldForSearch(it.name) to it }.sortedWith { a, b -> NaturalOrder.compare(a.first, b.first) }.map { it.second }

/** What stands on the shelf: the albums heard last, then the newest ones. */
internal fun shelfOf(albums: List<SongGroup>): List<SongGroup> = albums.sortedWith(compareByDescending<SongGroup> { it.lastPlayedAt }.thenByDescending { it.addedAt }).take(5)
