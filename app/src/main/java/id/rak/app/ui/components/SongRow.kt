package id.rak.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.rak.app.data.music.Cover
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

/** A song in a list. [current] marks the one that is playing. */
@Composable
fun SongRow(
    title: String,
    detail: String,
    duration: String,
    cover: Cover?,
    artwork: Artwork,
    current: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    /** Its place in a block of rows. Null where the rows lie on a sheet. */
    place: Place? = null,
) {
    val edge = if (place == null) RakSpace.edge else BlockEdge
    val colors = LocalRakColors.current
    Row(
        modifier
            .fillMaxWidth()
            .then(if (place == null) Modifier else Modifier.inBlock(place))
            .background(if (current) colors.selected else colors.surface.copy(alpha = 0f))
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onLongClickLabel = longClickLabel, onClick = onClick)
            .semantics { selected = current }
            .defaultMinSize(minHeight = 66.dp)
            .padding(start = edge, end = if (trailing == null) edge else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(cover, artwork, Modifier.size(48.dp).clip(RakShape.tile))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(title, style = RakType.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = RakType.rowMeta, color = colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(duration, style = RakType.rowMeta, color = colors.inkMuted, maxLines = 1)
        if (trailing != null) trailing()
    }
}
