package id.rak.app

import androidx.test.core.app.ApplicationProvider
import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.request.SuccessResult
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import id.rak.app.data.db.SongEntity
import id.rak.app.data.music.MusicRepository
import id.rak.app.ui.music.MusicUiState
import id.rak.app.ui.music.albumsOf
import id.rak.app.ui.music.artistsOf
import id.rak.app.ui.music.foldersOf
import id.rak.app.ui.music.shelfOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The songs of the mockup. */
object MusicSamples {
    private fun song(id: Long, title: String, artist: String?, album: String?, seconds: Int, playedAt: Long? = null) = SongEntity(
        id = id, mediaId = id, path = "/s/0/Musik/$title.${if (id == 1L) "flac" else "mp3"}", title = title, artist = artist, album = album, albumId = album?.hashCode()?.toLong(),
        track = null, durationMs = seconds * 1000L, sizeBytes = seconds * 41_000L, addedAt = id, modifiedAt = 1, searchKey = MusicRepository.searchKey(title, artist, album, "$title.mp3"), lastPlayedAt = playedAt,
    )

    val songs = listOf(
        song(1, "Stasiun Terakhir", "Lampu Kota", "Peron Tiga", 252, 10), song(2, "Ombak Kecil", "Pesisir", "Garam", 218, 9), song(3, "Kaset Biru", "Nada Sore", "Sisi B", 302, 8),
        song(4, "Teras Depan", "Lampu Kota", "Rumah Lama", 201, 7), song(5, "Kebun Belakang", "Rimbun Pagi", "Musim Tanam", 285, 6),
        song(6, "Jalan Pulang", "Pesisir", "Garam", 236), song(7, "Rekaman tanpa keterangan sama sekali dari hajatan minggu lalu", null, null, 267),
    )

    val library = albumsOf(songs).let { MusicUiState(songs, it, artistsOf(songs), foldersOf(songs), shelfOf(it)) }

    val samples = FloatArray(57) { 0.25f + 0.7f * abs(sin(it * 0.41) * sin(it * PI / 57)).toFloat() }

    /** Every picture that is asked for turns out to be [bitmap]. */
    @OptIn(DelicateCoilApi::class)
    fun withPicture(bitmap: Bitmap) {
        val one = Interceptor { chain -> SuccessResult(bitmap.asImage(), chain.request, DataSource.MEMORY) }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(one) }.build())
    }

    @OptIn(DelicateCoilApi::class)
    fun withoutPictures() {
        val none = Interceptor { chain -> ErrorResult(null, chain.request, IllegalStateException("no picture")) }
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components { add(none) }.build())
    }
}
