package id.rak.app.ui.pdf

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.fades
import id.rak.app.ui.components.text
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.vault.PasswordField
import kotlin.math.roundToInt
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

@Immutable
class PdfActions(
    val back: () -> Unit = {},
    val share: () -> Unit = {},
    val openElsewhere: () -> Unit = {},
    val unlock: (password: String) -> Unit = {},
)

/** The pages of a PDF below each other. [page] draws one of them at a width in pixels. */
@Composable
fun PdfScreen(name: String, state: PdfState, page: suspend (index: Int, width: Int) -> Bitmap?, actions: PdfActions) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(actions.back, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back)) }
            Text(name, Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() }, style = RakType.rowTitle, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            if (state != PdfState.Missing) {
                IconButton(actions.share, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_share), stringResource(R.string.action_share)) }
                IconButton(actions.openElsewhere, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_open_in_new), stringResource(R.string.action_open_elsewhere)) }
            }
        }
        AnimatedContent(state, Modifier.fillMaxSize(), contentKey = { it::class }, transitionSpec = { fades() }, label = "pdf") { state -> when (state) {
            PdfState.Loading -> Opening()
            is PdfState.Open -> Pages(state.ratios, page)
            is PdfState.Locked -> if (state.canTry) Password(state, actions.unlock) else EmptyState(
                stringResource(R.string.pdf_locked_title), stringResource(R.string.pdf_locked_elsewhere), action = stringResource(R.string.action_open_elsewhere), onAction = actions.openElsewhere,
            )
            PdfState.Broken -> EmptyState(stringResource(R.string.pdf_broken_title), stringResource(R.string.pdf_broken_body), action = stringResource(R.string.action_open_elsewhere), onAction = actions.openElsewhere)
            PdfState.Missing -> EmptyState(stringResource(R.string.pdf_missing_title), stringResource(R.string.pdf_missing_body))
        } }
    }
}

/** Most files open at once. Only for the others there is something to wait for. */
@Composable
private fun Opening() {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(250); slow = true }
    val spoken = stringResource(R.string.pdf_opening)
    Box(Modifier.fillMaxSize().semantics { contentDescription = spoken }, contentAlignment = Alignment.Center) {
        if (slow) CircularProgressIndicator(color = LocalRakColors.current.primary)
    }
}

@Composable
private fun Password(state: PdfState.Locked, onTry: (String) -> Unit) {
    var password by remember { mutableStateOf("") } // not saved: a password does not belong into Android's memory of this screen
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = RakSpace.edge, vertical = 24.dp)) {
        Text(stringResource(R.string.pdf_locked_title), style = RakType.sheetTitle)
        Text(stringResource(R.string.pdf_locked_body), Modifier.padding(top = 4.dp, bottom = 16.dp), style = RakType.body, color = LocalRakColors.current.inkMuted)
        PasswordField(R.string.vault_password, password, { password = it }, error = if (state.wrong) R.string.vault_wrong else null, onDone = { onTry(password) })
        RakButton(stringResource(if (state.busy) R.string.vault_opening else R.string.vault_open), { onTry(password) }, Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun Pages(ratios: List<Float>, page: suspend (Int, Int) -> Bitmap?) {
    val list = rememberLazyListState()
    val zoom = remember { PageZoom() }
    val scope = rememberCoroutineScope()
    var jumping by rememberSaveable { mutableStateOf(false) }
    // Drawn again only when the fingers have come to rest: sharp letters, but not on every step of the way.
    var detail by remember { mutableIntStateOf(1) }
    LaunchedEffect(zoom) { snapshotFlow { zoom.scale }.debounce(180).collect { detail = if (it < 1.2f) 1 else if (it < 2.2f) 2 else 3 } }
    val here by remember { derivedStateOf { list.layoutInfo.run { val middle = (viewportStartOffset + viewportEndOffset) / 2; visibleItemsInfo.lastOrNull { it.offset <= middle }?.index ?: 0 } } }
    val decay = rememberSplineBasedDecay<Float>()
    val enlarge = { factor: Float, at: Offset, pan: Float ->
        val top = list.firstVisibleItemScrollOffset
        val further = zoom.by(factor, at.copy(y = at.y - list.layoutInfo.beforeContentPadding + top))
        list.requestScrollToItem(list.firstVisibleItemIndex, (top + further - pan).roundToInt())
    }
    Box(Modifier.fillMaxSize().background(LocalRakColors.current.surfaceHigh)) {
        LazyColumn(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .testTag("pages")
                .onSizeChanged { zoom.width = it.width.toFloat(); zoom.moveTo(zoom.x) }
                .pointerInput(zoom) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } > 1) { // one finger belongs to the list
                                val pan = event.calculatePan()
                                val at = event.calculateCentroid()
                                if (at.isSpecified) {
                                    enlarge(event.calculateZoom(), at, pan.y)
                                    zoom.moveTo(zoom.x - pan.x)
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(zoom) {
                    detectTapGestures(onDoubleTap = { at ->
                        scope.launch {
                            var last = zoom.scale
                            Animatable(last).animateTo(if (last > 1.05f) 1f else 2.5f, RakMotion.page()) { enlarge(value / last, at, 0f); last = value }
                        }
                    })
                }
                .draggable(
                    rememberDraggableState { zoom.moveTo(zoom.x - it) }, Orientation.Horizontal, enabled = zoom.scale > 1f,
                    onDragStopped = { speed -> AnimationState(zoom.x, -speed).animateDecay(decay) { zoom.moveTo(value) } },
                ),
            list, contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(ratios.size, key = { it }) { index -> Page(index, ratios.size, detail, page, Modifier.zoomed(zoom) { ratios[index] }) }
        }
        val spoken = stringResource(R.string.pdf_page_button, here + 1, ratios.size)
        Box(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp).clip(RakShape.full).background(LocalRakColors.current.ink)
                .clickable(enabled = ratios.size > 1, role = Role.Button) { jumping = true }.semantics { contentDescription = spoken }.defaultMinSize(minHeight = 48.dp).padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.pdf_page_short, here + 1, ratios.size), Modifier.clearAndSetSemantics { }, color = LocalRakColors.current.ground, style = RakType.crumbHere) }
    }
    if (jumping) JumpSheet(here + 1, ratios.size, onJump = { jumping = false; scope.launch { list.scrollToItem(it - 1) } }, onDismiss = { jumping = false })
}

/** The page is as wide as the zoom says, its place in the list only as wide as the screen. Read while measuring, so nothing is composed again. */
private fun Modifier.zoomed(zoom: PageZoom, ratio: () -> Float) = layout { page, room ->
    val width = (room.maxWidth * zoom.scale).roundToInt()
    val height = (width * ratio()).roundToInt()
    val placed = page.measure(Constraints.fixed(width, height))
    layout(room.maxWidth, height) { placed.place(-zoom.x.roundToInt(), 0) }
}

@Composable
private fun Page(index: Int, count: Int, detail: Int, draw: suspend (Int, Int) -> Bitmap?, modifier: Modifier) {
    val spoken = stringResource(R.string.pdf_page_spoken, index + 1, count)
    val width = LocalWindowInfo.current.containerSize.width.coerceAtLeast(1) * detail
    var failed by remember(index) { mutableStateOf(false) }
    // The coarse picture stays until the fine one is there.
    val picture by produceState<ImageBitmap?>(null, index, width) {
        val drawn = draw(index, width)
        if (drawn != null) value = drawn.asImageBitmap()
        failed = drawn == null && value == null
    }
    val shown = animateFloatAsState(if (picture == null) 0f else 1f, RakMotion.fade(), label = "page")
    Box(modifier.background(Color.White).semantics { contentDescription = spoken; role = Role.Image }, contentAlignment = Alignment.Center) {
        picture?.let { Image(it, contentDescription = null, Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }, contentScale = ContentScale.FillBounds) }
        if (failed) Text(stringResource(R.string.pdf_page_failed), Modifier.padding(24.dp), color = Color(0xFF122025), style = RakType.body, textAlign = TextAlign.Center)
    }
}

@Composable
private fun JumpSheet(here: Int, count: Int, onJump: (Int) -> Unit, onDismiss: () -> Unit) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(here.toString().let { TextFieldValue(it, TextRange(0, it.length)) }) }
    var wrong by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val go = { value.text.trim().toIntOrNull()?.takeIf { it in 1..count }?.let(onJump) ?: run { wrong = true } }
    RakSheet(stringResource(R.string.pdf_jump_title), onDismiss) {
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedTextField(
            value, { value = it; wrong = false }, Modifier.fillMaxWidth().padding(top = 16.dp).focusRequester(focus).testTag("page-field"),
            label = { Text(stringResource(R.string.pdf_jump_label, count)) }, isError = wrong, supportingText = if (wrong) ({ Text(stringResource(R.string.pdf_jump_wrong, count)) }) else null,
            singleLine = true, shape = RakShape.box, textStyle = RakType.body,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go), keyboardActions = KeyboardActions { go() },
        )
        RakButton(stringResource(R.string.pdf_jump), { go() }, Modifier.fillMaxWidth().padding(top = 16.dp).imePadding())
    }
}
