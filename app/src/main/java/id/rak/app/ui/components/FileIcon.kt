package id.rak.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.data.files.FileEntry
import id.rak.app.data.music.Cover
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.SpineColor
import java.io.File

/** What a file is, at a glance: its picture if it has one, otherwise a sheet of paper that says so. A folder is a folder. */
@Composable
internal fun FileFace(
    entry: FileEntry, iconHeight: Dp, modifier: Modifier, shape: Shape,
    /** Also looks for the cover inside a song, which is too much work for a long list. */
    covers: Boolean = false,
) {
    var shown by remember(entry.path, entry.modifiedAt) { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (entry.isDirectory) {
            FolderIcon(iconHeight * 0.8f)
            return@Box
        }
        if (!shown) FileIcon(entry, iconHeight)
        val pictured = entry.kind == FileKind.Photo || entry.kind == FileKind.Video || covers && entry.kind == FileKind.Audio
        if (!pictured || !entry.path.startsWith('/')) return@Box // for those in Drive or locked there is only the whole file
        val context = LocalContext.current
        val request = remember(entry.path, entry.modifiedAt) {
            if (entry.kind == FileKind.Audio) return@remember ImageRequest.Builder(context).data(Cover(entry.path, entry.modifiedAt)).crossfade(true).build()
            ImageRequest.Builder(context).data(File(entry.path)).memoryCacheKey("${entry.path}@${entry.modifiedAt}").diskCacheKey("${entry.path}@${entry.modifiedAt}").crossfade(true).build()
        }
        // The ground also lies behind pictures with holes in them.
        val ground = if (shown) LocalRakColors.current.surfaceHigh else Color.Transparent
        AsyncImage(request, contentDescription = null, Modifier.fillMaxSize().clip(shape).background(ground), contentScale = ContentScale.Crop, onSuccess = { shown = true })
        if (shown && entry.kind == FileKind.Video) {
            val size = min(iconHeight * 0.45f, 32.dp)
            Box(Modifier.size(size).clip(RakShape.full).background(Color.Black.copy(alpha = 0.6f)), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_play_arrow_fill), contentDescription = null, Modifier.size(size * 0.75f), tint = Color.White)
            }
        }
    }
}

/** A sheet of paper with a folded corner in the colour of its kind, a sign for what is on it, and the ending of its name. */
@Composable
fun FileIcon(entry: FileEntry, height: Dp, modifier: Modifier = Modifier) {
    val look = LocalRakColors.current.spines.getValue(entry.kind)
    val ending = entry.extension.takeIf { it.length <= 5 }.orEmpty().uppercase() // a longer one does not fit, and half of it says nothing
    val glyph = glyphOf(entry, ending)
    Box(modifier.size(height * 0.8f, height).paper(look).clearAndSetSemantics { }) {
        if (glyph != null) Icon(painterResource(glyph), contentDescription = null, Modifier.align(Alignment.TopCenter).offset(y = height * (if (ending.isEmpty()) 0.3f else 0.21f)).size(height * 0.42f), tint = look.on)
        if (ending.isEmpty()) return@Box
        // Part of the drawing: it grows with the paper and not with the text size. TalkBack and the name next to it say the same.
        val letters = with(LocalDensity.current) { (height * if (glyph == null) 0.27f else 0.22f).toSp() }
        Text(
            ending, Modifier.align(if (glyph == null) Alignment.Center else Alignment.BottomCenter).offset(y = height * (if (glyph == null) 0.08f else -0.07f)),
            color = look.on, style = RakType.fileTile.copy(fontSize = letters, lineHeight = letters * 1.15f), maxLines = 1, softWrap = false,
        )
    }
}

private fun Modifier.paper(look: SpineColor) = drawWithCache {
    val (w, h) = size
    val round = h * 0.11f
    val fold = h * 0.25f
    val sheet = Path().apply {
        moveTo(round, 0f); lineTo(w - fold, 0f); lineTo(w, fold); lineTo(w, h - round)
        arcTo(Rect(w - 2 * round, h - 2 * round, w, h), 0f, 90f, false)
        lineTo(round, h)
        arcTo(Rect(0f, h - 2 * round, 2 * round, h), 90f, 90f, false)
        lineTo(0f, round)
        arcTo(Rect(0f, 0f, 2 * round, 2 * round), 180f, 90f, false)
        close()
    }
    val corner = Path().apply {
        val soft = fold * 0.35f
        moveTo(w - fold, 0f); lineTo(w - fold, fold - soft); quadraticTo(w - fold, fold, w - fold + soft, fold); lineTo(w, fold); close()
    }
    val shade = lerp(look.fill, look.on, 0.22f)
    onDrawBehind {
        drawPath(sheet, look.fill)
        drawPath(corner, shade)
    }
}

/** A folder that is a little open: its back with the tab, and the lighter front. */
@Composable
fun FolderIcon(height: Dp, modifier: Modifier = Modifier) {
    val colors = LocalRakColors.current
    Box(
        modifier.size(height * 1.2f, height).drawWithCache {
            val (w, h) = size
            val round = h * 0.13f
            val shoulder = h * 0.15f
            val back = Path().apply {
                moveTo(round, 0f); lineTo(w * 0.36f, 0f)
                cubicTo(w * 0.42f, 0f, w * 0.43f, shoulder, w * 0.5f, shoulder)
                lineTo(w - round, shoulder)
                arcTo(Rect(w - 2 * round, shoulder, w, shoulder + 2 * round), 270f, 90f, false)
                lineTo(w, h * 0.7f); lineTo(0f, h * 0.7f); lineTo(0f, round)
                arcTo(Rect(0f, 0f, 2 * round, 2 * round), 180f, 90f, false)
                close()
            }
            onDrawBehind {
                drawPath(back, colors.folderBack)
                drawRoundRect(colors.folder, Offset(0f, h * 0.29f), Size(w, h * 0.71f), CornerRadius(round))
            }
        },
    )
}

/** Null for what utiefile does not know but has an ending: that says more than any sign. */
private fun glyphOf(entry: FileEntry, ending: String): Int? = when (entry.kind) {
    FileKind.Photo -> R.drawable.ic_image_fill
    FileKind.Video -> R.drawable.ic_play_arrow_fill
    FileKind.Audio -> R.drawable.ic_music_note_fill
    FileKind.App -> R.drawable.ic_android_fill
    FileKind.Document -> when (entry.extension) {
        "pdf" -> R.drawable.ic_article_fill
        "xls", "xlsx", "ods", "csv" -> R.drawable.ic_table_fill
        "ppt", "pptx", "odp" -> R.drawable.ic_pie_chart_fill
        "epub", "mobi", "azw3" -> R.drawable.ic_menu_book_fill
        "html", "htm", "xml", "json" -> R.drawable.ic_code
        "srt", "vtt", "lrc" -> R.drawable.ic_subtitles_fill
        else -> R.drawable.ic_notes
    }
    FileKind.Other -> when (entry.extension) {
        "zip", "rar", "7z", "tar", "gz", "tgz", "xz", "bz2", "zst" -> R.drawable.ic_folder_zip_fill
        "utievault" -> R.drawable.ic_lock_fill
        else -> if (ending.isEmpty()) R.drawable.ic_notes else null
    }
}
