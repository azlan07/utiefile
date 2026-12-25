package id.rak.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.data.music.Cover
import id.rak.app.data.music.PlayerColors
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakType

@Immutable
class Sleeve(val key: String, val title: String, val cover: Cover?, val artwork: Artwork)

private val HEIGHTS = listOf(178.dp, 178.dp, 168.dp, 178.dp, 160.dp)

/** Records on a shelf: the first one shows its cover, the others their backs, in the colour of their covers. */
@Composable
fun AlbumShelf(sleeves: List<Sleeve>, colorsOf: suspend (Cover) -> PlayerColors?, onPlay: (Sleeve) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            sleeves.forEachIndexed { index, sleeve ->
                val label = stringResource(R.string.music_play_album, sleeve.title)
                val shape = Modifier.height(HEIGHTS[index % HEIGHTS.size]).clip(RakShape.spine)
                val click = Modifier.clickable(role = Role.Button) { onPlay(sleeve) }.semantics { contentDescription = label }
                if (index == 0) CoverArt(sleeve.cover, sleeve.artwork, Modifier.weight(1f).then(shape).then(click)) else Back(sleeve, colorsOf, shape.then(click))
            }
        }
        Box(Modifier.fillMaxWidth().height(6.dp).background(LocalRakColors.current.ink))
    }
}

@Composable
private fun Back(sleeve: Sleeve, colorsOf: suspend (Cover) -> PlayerColors?, modifier: Modifier) {
    val fill by produceState(sleeve.artwork.colors.background, sleeve.cover) { sleeve.cover?.let { cover -> colorsOf(cover) }?.let { value = it.background } }
    FixedScale {
        Box(modifier.width(38.dp).background(Color(fill)).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(sleeve.title, Modifier.readUpwards(), color = Color.White, style = RakType.spine.copy(fontSize = RakType.segment.fontSize), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
