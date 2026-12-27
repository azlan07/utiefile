package id.rak.app.ui.preview

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.shrink.canShrink
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.name
import id.rak.app.ui.immich.Zoomable
import id.rak.app.ui.player.LightSystemBarIcons
import id.rak.app.ui.theme.BACK_SHRINKS
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.hasLargeText
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** What the preview leads to. [select] is null where nothing can be selected. */
@Immutable
class PreviewActions(
    val close: () -> Unit = {},
    val open: (FileEntry) -> Unit = {},
    val share: (FileEntry) -> Unit = {},
    val shrink: (FileEntry) -> Unit = {},
    val select: ((FileEntry) -> Unit)? = null,
)

/** A picture over the whole app after a long press on it. Black in every theme, so that nothing competes with it. A tap closes it. */
@Composable
fun PicturePreview(file: FileEntry?, actions: PreviewActions) {
    var last by remember { mutableStateOf(file) }
    if (file != null) last = file
    AnimatedVisibility(file != null, enter = fadeIn(RakMotion.fade()), exit = fadeOut(RakMotion.fade())) {
        val shown = last ?: return@AnimatedVisibility
        val size by transition.animateFloat({ RakMotion.player() }, label = "preview") { if (it == EnterExitState.Visible) 1f else 0.82f }
        Preview(shown, file != null, { size }, actions)
    }
}

@Composable
private fun Preview(file: FileEntry, open: Boolean, size: () -> Float, actions: PreviewActions) {
    val leaving = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    PredictiveBackHandler(open) { gesture ->
        try {
            gesture.collect { leaving.snapTo(it.progress) }
            actions.close()
        } catch (e: CancellationException) {
            scope.launch { leaving.animateTo(0f, RakMotion.player()) }
            throw e
        }
    }
    LightSystemBarIcons(true)
    var failed by remember(file.path) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)).testTag("preview")) {
        val picture = Modifier.graphicsLayer {
            val scale = size() * (1f - leaving.value.coerceAtLeast(0f) * BACK_SHRINKS)
            scaleX = scale; scaleY = scale
        }
        Box(picture) { Zoomable(file.path, stringResource(R.string.preview_spoken, file.name), active = true, onTap = actions.close, failed, R.string.preview_failed) { Picture(file, it) { bad -> failed = bad } } }
        Column(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(start = RakSpace.edge, end = RakSpace.edge, top = 16.dp, bottom = 28.dp),
        ) {
            Text(file.name, color = Color.White, style = RakType.rowTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${Formatters.size(file.size)}, ${Formatters.date(file.modifiedAt)}", color = Color.White.copy(alpha = 0.8f), style = RakType.rowMeta)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(start = 12.dp, end = 12.dp, top = 28.dp, bottom = 12.dp),
        ) {
            val then = { act: (FileEntry) -> Unit -> { actions.close(); act(file) } }
            val all = listOfNotNull(
                Triple(R.drawable.ic_open_in_new, R.string.preview_open, actions.open), Triple(R.drawable.ic_share, R.string.action_share, actions.share),
                Triple(R.drawable.ic_compress, R.string.shrink_action, actions.shrink).takeIf { file.canShrink }, actions.select?.let { Triple(R.drawable.ic_check_box, R.string.action_select, it) },
            )
            for (row in all.chunked(if (hasLargeText()) 2 else 4)) Row { for ((icon, label, act) in row) Action(icon, label, then(act)) }
        }
    }
}

@Composable
private fun RowScope.Action(icon: Int, label: Int, onClick: () -> Unit) = Column(
    Modifier.weight(1f).clip(RakShape.box).clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 64.dp).padding(horizontal = 4.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    Icon(painterResource(icon), contentDescription = null, tint = Color.White)
    Text(stringResource(label), color = Color.White, style = RakType.crumbHere, textAlign = TextAlign.Center)
}

/** The tile from the list stands in until the large picture is there. */
@Composable
private fun Picture(file: FileEntry, modifier: Modifier, onFailed: (Boolean) -> Unit) {
    val context = LocalContext.current
    val request = remember(file.path, file.modifiedAt) {
        ImageRequest.Builder(context).data(File(file.path)).placeholderMemoryCacheKey("${file.path}@${file.modifiedAt}").size(LARGEST, LARGEST).precision(Precision.INEXACT).build()
    }
    AsyncImage(request, contentDescription = null, modifier.fillMaxSize(), contentScale = ContentScale.Fit, onSuccess = { onFailed(false) }, onError = { onFailed(true) })
}

/** Sharp when enlarged, and still far from filling the memory with a 100 megapixel photo. */
private const val LARGEST = 2_400

/** For a preview that is open while the phone is turned. */
val EntrySaver = listSaver<FileEntry?, Any>(
    save = { file -> if (file == null) emptyList() else listOf(file.path, file.name, file.size, file.modifiedAt) },
    restore = { FileEntry(it[0] as String, it[1] as String, isDirectory = false, it[2] as Long, it[3] as Long) },
)
