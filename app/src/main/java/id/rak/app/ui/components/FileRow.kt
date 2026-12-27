package id.rak.app.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.data.files.FileEntry
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakType
import java.io.File

/**
 * A file or folder in a list. Tapping the tile selects, so choosing files never needs a long press.
 * The long press itself belongs to the list, because it can go on as a drag over many rows.
 */
@Composable
fun FileRow(
    entry: FileEntry,
    meta: String,
    selected: Boolean,
    selecting: Boolean,
    onOpen: () -> Unit,
    /** Null where nothing can be selected. */
    onSelect: (() -> Unit)?,
    selectLabel: String? = null,
    modifier: Modifier = Modifier,
    /** Lights up for a moment, for example after "Buka lokasi file". */
    pointedOut: Boolean = false,
    /** For lists that do not handle the long press themselves. */
    longPress: Boolean = false,
    /** For pictures: a long press shows them instead of selecting them. */
    onPreview: (() -> Unit)? = null,
    /** Its place in the block of rows it belongs to. Null inside a [Block], which is one already. */
    place: Place? = Place.Only,
) {
    val colors = LocalRakColors.current
    val hold = onPreview ?: onSelect
    val holdLabel = if (onPreview != null) stringResource(R.string.action_preview) else selectLabel
    val ground by animateColorAsState(if (pointedOut) colors.selected else colors.surface, RakMotion.tint(), label = "rowGround")
    val chosen = animateFloatAsState(if (selected) 1f else 0f, RakMotion.fade(), label = "rowChosen")
    Row(
        modifier
            .fillMaxWidth()
            .then(if (place == null) Modifier.blockRow() else Modifier.inBlock(place))
            .defaultMinSize(minHeight = 68.dp)
            .background(ground)
            .drawBehind { drawRect(colors.selected, alpha = chosen.value) }
            .combinedClickable(role = Role.Button, onLongClick = hold.takeIf { longPress }, onLongClickLabel = holdLabel, onClick = if (selecting && onSelect != null) onSelect else onOpen)
            .semantics {
                if (selecting) this.selected = selected
                if (hold != null && !longPress) onLongClick(holdLabel) { hold(); true }
                if (onPreview != null && onSelect != null && selectLabel != null) customActions = listOf(CustomAccessibilityAction(selectLabel) { onSelect(); true })
            }
            .padding(start = BlockEdge - TILE_TOUCH, end = BlockEdge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clearAndSetSemantics { } // for TalkBack the row already offers "Pilih"
                .clip(RakShape.box)
                .then(if (onSelect != null) Modifier.clickable(onClick = onSelect) else Modifier)
                .padding(horizontal = TILE_TOUCH, vertical = 10.dp),
        ) {
            FileTile(entry, selected)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp - TILE_TOUCH, top = 8.dp, bottom = 8.dp)) {
            Text(entry.name, style = RakType.rowTitle, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            Text(meta, style = RakType.rowMeta, color = colors.inkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val TILE_TOUCH = 8.dp

/** 44 by 48: a folder, a picture of the content, or the file type on its shelf colour. */
@Composable
fun FileTile(entry: FileEntry, selected: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalRakColors.current
    val radius by animateDpAsState(if (selected) 22.dp else 4.dp, RakMotion.select(), label = "tileRadius")
    Box(modifier.size(44.dp, 48.dp).alpha(if (entry.isHidden && !selected) 0.6f else 1f), contentAlignment = Alignment.Center) {
        Crossfade(selected, animationSpec = RakMotion.fade(), label = "tile") { isSelected ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    isSelected -> Box(Modifier.size(44.dp).graphicsLayer { shape = RoundedCornerShape(radius.coerceAtLeast(0.dp)); clip = true }.background(colors.primary), Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = colors.onPrimary)
                    }
                    entry.isDirectory -> FolderShape(Modifier.size(44.dp, 36.dp))
                    else -> FileFace(entry, Modifier.fillMaxSize(), RoundedCornerShape(4.dp))
                }
            }
        }
    }
}

@Composable
fun FolderShape(modifier: Modifier) =
    Box(modifier.background(LocalRakColors.current.folder, RoundedCornerShape(topStart = 4.dp, topEnd = 12.dp, bottomEnd = 8.dp, bottomStart = 8.dp)))

/** A picture on this phone. Those in Drive or in the locked folder would have to be fetched first. */
val FileEntry.canPreview get() = !isDirectory && kind == FileKind.Photo && path.startsWith('/')

@Composable
private fun FileFace(entry: FileEntry, modifier: Modifier, shape: RoundedCornerShape) {
    val spine = LocalRakColors.current.spines.getValue(entry.kind)
    Box(modifier.clip(shape).background(spine.fill), contentAlignment = Alignment.Center) {
        // Longer than five letters does not fit a book spine and says little.
        FixedScale { Text(entry.extension.take(5).uppercase(), Modifier.clearAndSetSemantics { }, color = spine.on, style = RakType.fileTile, maxLines = 1, softWrap = false) }
        if ((entry.kind == FileKind.Photo || entry.kind == FileKind.Video) && entry.path.startsWith('/')) { // for those in Drive or locked there is only the whole file
            val context = LocalContext.current
            val request = remember(entry.path, entry.modifiedAt) {
                ImageRequest.Builder(context).data(File(entry.path)).memoryCacheKey("${entry.path}@${entry.modifiedAt}").diskCacheKey("${entry.path}@${entry.modifiedAt}").crossfade(true).build()
            }
            AsyncImage(request, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/** The same file as a cell of the three-column grid. */
@Composable
fun FileCell(
    entry: FileEntry,
    selected: Boolean,
    selecting: Boolean,
    onOpen: () -> Unit,
    onSelect: () -> Unit,
    selectLabel: String,
    modifier: Modifier = Modifier,
    tileHeight: Dp = 104.dp,
    pointedOut: Boolean = false,
    onPreview: (() -> Unit)? = null,
) {
    val colors = LocalRakColors.current
    val holdLabel = if (onPreview != null) stringResource(R.string.action_preview) else selectLabel
    val ground by animateColorAsState(if (pointedOut) colors.selected else colors.ground, RakMotion.tint(), label = "cellGround")
    val chosen = animateFloatAsState(if (selected) 1f else 0f, RakMotion.fade(), label = "cellChosen")
    Column(
        modifier
            .clip(RakShape.box)
            .background(ground)
            .drawBehind { drawRect(colors.selected, alpha = chosen.value) }
            .clickable(role = Role.Button, onClick = if (selecting) onSelect else onOpen)
            .semantics {
                if (selecting) this.selected = selected
                onLongClick(holdLabel) { (onPreview ?: onSelect)(); true }
                if (onPreview != null) customActions = listOf(CustomAccessibilityAction(selectLabel) { onSelect(); true })
            }
            .padding(4.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(tileHeight).alpha(if (entry.isHidden) 0.6f else 1f), contentAlignment = Alignment.Center) {
            if (entry.isDirectory) FolderShape(Modifier.size(72.dp, 60.dp)) else FileFace(entry, Modifier.fillMaxSize(), RoundedCornerShape(10.dp))
            // By its full name, or the column around it offers one that slides.
            androidx.compose.animation.AnimatedVisibility(selected, enter = popIn, exit = popOut) {
                Box(Modifier.size(44.dp).clip(RakShape.full).background(colors.primary), Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = colors.onPrimary)
                }
            }
        }
        Text(entry.name, Modifier.padding(top = 6.dp), style = RakType.gridName, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
    }
}
