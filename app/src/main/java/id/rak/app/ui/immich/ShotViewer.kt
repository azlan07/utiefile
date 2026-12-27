package id.rak.app.ui.immich

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.cloud.immich.ImmichApi
import id.rak.app.data.cloud.immich.Shot
import id.rak.app.ui.player.LightSystemBarIcons
import id.rak.app.ui.theme.BACK_SHRINKS
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** One photo or video after the other over the whole screen. Black in every theme, so that nothing competes with the picture. */
@Composable
fun ShotViewer(state: ImmichUiState, onPlace: (Int) -> Unit, onNeed: (Set<String>) -> Unit, onClose: () -> Unit, onDownload: (Shot) -> Unit, video: @Composable (Shot, bars: Boolean, onTap: () -> Unit) -> Unit) {
    val start = state.viewing ?: return
    val pager = rememberPagerState(start) { state.count }
    var bars by rememberSaveable { mutableStateOf(true) }
    val here = state.at(pager.settledPage)
    val current = here?.second
    val leaving = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    PredictiveBackHandler { gesture ->
        try {
            gesture.collect { leaving.snapTo(it.progress) }
            onClose()
        } catch (e: CancellationException) {
            scope.launch { leaving.animateTo(0f, RakMotion.player()) }
            throw e
        }
    }
    LightSystemBarIcons(true)
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect(onPlace) }
    LaunchedEffect(here?.first?.key, current == null) { here?.first?.let { onNeed(setOfNotNull(it.key, state.at(pager.settledPage + 1)?.first?.key)) } }
    val smaller = Modifier.graphicsLayer {
        val left = leaving.value.coerceAtLeast(0f) // on its way back the spring swings past the end
        scaleX = 1f - left * BACK_SHRINKS; scaleY = scaleX
        shape = RoundedCornerShape(28.dp * left); clip = left > 0f
    }
    Box(Modifier.fillMaxSize().then(smaller).background(Color.Black).testTag("viewer")) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, pageSpacing = 16.dp) { place ->
            val shot = state.at(place)?.second
            when {
                shot == null -> Box(Modifier.fillMaxSize())
                shot.isVideo && place == pager.settledPage -> video(shot, bars) { bars = !bars }
                else -> Picture(shot, active = place == pager.settledPage) { bars = !bars }
            }
        }
        AnimatedVisibility(bars, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClose, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.viewer_close), tint = Color.White) }
                Text(current?.let { Formatters.dateTime(it.takenAt).replaceFirstChar { letter -> letter.uppercase() } }.orEmpty(), Modifier.weight(1f).padding(horizontal = 8.dp), color = Color.White, style = RakType.rowTitle)
                if (current != null) IconButton({ onDownload(current) }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_download), stringResource(R.string.viewer_download), tint = Color.White) }
            }
        }
    }
}

/** The small picture is on this phone already and stands in until the big one is there. */
@Composable
internal fun Poster(shot: Shot, modifier: Modifier = Modifier, onFailed: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val small = ImmichApi.thumbnail(shot.id)
    AsyncImage(
        remember(shot.id) { ImageRequest.Builder(context).data(ImmichApi.preview(shot.id)).placeholderMemoryCacheKey(small).build() },
        contentDescription = null, modifier.fillMaxSize(), contentScale = ContentScale.Fit, onSuccess = { onFailed(false) }, onError = { onFailed(true) },
    )
}

@Composable
private fun Picture(shot: Shot, active: Boolean, onTap: () -> Unit) {
    var failed by remember(shot.id) { mutableStateOf(false) }
    val spoken = stringResource(if (shot.isVideo) R.string.immich_video_spoken else R.string.immich_photo_spoken, Formatters.date(shot.takenAt))
    Zoomable(shot.id, spoken, active, onTap, failed) { Poster(shot, it) { bad -> failed = bad } }
}

/** A picture that two fingers or a double tap enlarge. [picture] gets the modifier that holds it. */
@Composable
internal fun Zoomable(key: Any, spoken: String, active: Boolean, onTap: () -> Unit, failed: Boolean, trouble: Int = R.string.viewer_failed, picture: @Composable (Modifier) -> Unit) {
    val zoom = remember(key) { Zoom() }
    LaunchedEffect(active) { if (!active) zoom.reset() }
    Box(
        Modifier.fillMaxSize().clipToBounds().onSizeChanged { zoom.size = it.toSize() }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap) // for TalkBack and keyboards; fingers are handled below
            .semantics { contentDescription = spoken }
            .pointerInput(zoom) { detectTapGestures(onDoubleTap = zoom::toggle, onTap = { onTap() }) }
            .pointerInput(zoom) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        // One finger on a picture that fits belongs to the pager.
                        if (fingers > 1 || zoom.scale > 1f) {
                            zoom.by(event.calculateZoom(), event.calculatePan())
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        picture(Modifier.graphicsLayer { scaleX = zoom.scale; scaleY = zoom.scale; translationX = zoom.offset.x; translationY = zoom.offset.y })
        if (failed) Text(stringResource(trouble), Modifier.padding(horizontal = 32.dp), textAlign = TextAlign.Center, color = Color.White, style = RakType.body)
    }
}

/** How a picture is held: between fitting the screen and five times as large, never pushed out of sight. */
@Stable
internal class Zoom {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var size = Size.Zero

    fun by(factor: Float, pan: Offset) {
        scale = (scale * factor).coerceIn(1f, 5f)
        offset = within(offset + pan)
    }

    fun toggle(at: Offset) {
        if (scale > 1f) return reset()
        scale = 2.5f
        offset = within((Offset(size.width / 2, size.height / 2) - at) * (scale - 1))
    }

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }

    private fun within(offset: Offset): Offset {
        val x = size.width * (scale - 1) / 2
        val y = size.height * (scale - 1) / 2
        return Offset(offset.x.coerceIn(-x, x), offset.y.coerceIn(-y, y))
    }
}
