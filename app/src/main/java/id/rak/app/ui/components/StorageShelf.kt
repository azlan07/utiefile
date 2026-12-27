package id.rak.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import id.rak.app.core.FileKind
import id.rak.app.core.Formatters
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.SETTLE

@Immutable
data class ShelfItem(
    val kind: FileKind,
    val name: String,
    /** Already formatted, for example "31,4 GB". */
    val size: String,
    val bytes: Long,
    /** Read aloud instead of [name] when the short name is not enough. */
    val spokenName: String = name,
)

private const val GAP = 3f
private const val LEAN_ROOM = 20f
private const val MIN_SPINE = 30f

/** DESIGN §4: every spine gets a readable minimum, the rest is shared by size. All values in dp. */
internal fun shelfWidths(shelf: Float, sizes: List<Long>): List<Float> {
    if (sizes.isEmpty()) return emptyList()
    val available = shelf - (sizes.size - 1) * GAP - LEAN_ROOM
    val shared = (available - sizes.size * MIN_SPINE).coerceAtLeast(0f)
    val total = sizes.sumOf { it.toDouble() }
    return sizes.map { size ->
        val part = if (total > 0) size / total else 1.0 / sizes.size
        MIN_SPINE + (shared * part).toFloat()
    }
}

/** Fixed per kind: it gives the shelf its rhythm and is not data. */
private val FileKind.spineHeight
    get() = when (this) {
        FileKind.Photo -> 180.dp
        FileKind.Video -> 168.dp
        FileKind.App -> 150.dp
        FileKind.Audio -> 176.dp
        FileKind.Other -> 138.dp
        FileKind.Document -> 158.dp
    }

/**
 * Storage as books on a shelf: widest first, the last one leans. Without [onOpen] it is a picture that TalkBack skips.
 * [labels] = false also leaves out the names and sizes, for places where the numbers would mean nothing.
 */
@Composable
fun StorageShelf(
    items: List<ShelfItem>,
    modifier: Modifier = Modifier,
    onOpen: ((FileKind) -> Unit)? = null,
    labels: Boolean = true,
    /** The books come up one after the other the first time there are any. */
    rises: Boolean = false,
) {
    val colors = LocalRakColors.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val sorted = remember(items) { items.sortedByDescending { it.bytes } }
        val widths = remember(sorted, maxWidth) { shelfWidths(maxWidth.value, sorted.map { it.bytes }) }
        val rise = rememberRise(rises, ready = items.isNotEmpty())
        Column {
            Row(
                Modifier.fillMaxWidth().height(192.dp).clipToBounds(),
                horizontalArrangement = Arrangement.spacedBy(GAP.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                sorted.forEachIndexed { index, item ->
                    val leaning = index == sorted.lastIndex && sorted.size > 1
                    Spine(item, Modifier.width(widths[index].dp).graphicsLayer { translationY = size.height * (1f - risen(rise.value, index, sorted.size)) }, leaning, labels, onOpen)
                }
            }
            Box(Modifier.fillMaxWidth().height(6.dp).background(colors.ink))
        }
    }
}

/** From 0 to 1, once, as soon as it is [ready]. */
@Composable
internal fun rememberRise(rises: Boolean, ready: Boolean): Animatable<Float, *> {
    var done by rememberSaveable { mutableStateOf(!rises) }
    val rise = remember { Animatable(if (done) 1f else 0f) }
    LaunchedEffect(ready) {
        if (!ready || done) return@LaunchedEffect
        rise.animateTo(1f, RakMotion.arrive())
        done = true
    }
    return rise
}

/** How far the book at [index] is up, when all of them together are at [progress]. Each starts a little after the one before it. */
internal fun risen(progress: Float, index: Int, count: Int): Float {
    val wait = 0.4f / count.coerceAtLeast(1)
    return SETTLE.transform(((progress - index * wait) / 0.6f).coerceIn(0f, 1f))
}

@Composable
private fun Spine(item: ShelfItem, modifier: Modifier, leaning: Boolean, labels: Boolean, onOpen: ((FileKind) -> Unit)?) {
    val spine = LocalRakColors.current.spines.getValue(item.kind)
    val interaction = if (onOpen == null) {
        Modifier.clearAndSetSemantics { }
    } else {
        Modifier
            .clickable(role = Role.Button) { onOpen(item.kind) }
            .semantics { contentDescription = "${item.spokenName}, ${item.size}" }
    }
    FixedScale {
        Column(
            modifier
                .then(if (leaning) Modifier.offset(x = LEAN_ROOM.dp) else Modifier)
                .graphicsLayer {
                    if (leaning) {
                        rotationZ = -7f
                        transformOrigin = TransformOrigin(0f, 1f)
                    }
                }
                .height(item.kind.spineHeight)
                .clip(RakShape.spine)
                .background(spine.fill)
                .then(interaction)
                .padding(top = 10.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!labels) return@Column
            Box(Modifier.weight(1f)) {
                Text(
                    item.name,
                    Modifier.testTag("spine-${item.name}").readUpwards(),
                    color = spine.on,
                    style = RakType.spine,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(Formatters.gigabytes(item.bytes), color = spine.on, style = RakType.spineMeta, maxLines = 1, softWrap = false)
        }
    }
}

/** Turns one line of text a quarter to the left and swaps its measured width and height. */
internal fun Modifier.readUpwards() = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints(maxWidth = constraints.maxHeight))
    layout(placeable.height, placeable.width) {
        placeable.placeWithLayer(
            x = -(placeable.width - placeable.height) / 2,
            y = (placeable.width - placeable.height) / 2,
        ) { rotationZ = -90f }
    }
}

/** Text on a spine or tile of fixed size must not outgrow it, so large font settings are capped. TalkBack still reads all of it. */
@Composable
internal fun FixedScale(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val capped = remember(density) { Density(density.density, density.fontScale.coerceAtMost(1.15f)) }
    CompositionLocalProvider(LocalDensity provides capped, content = content)
}

/** A picture of a well-filled shelf, for screens that cannot know the real one. */
internal fun sampleShelf() = listOf(FileKind.Photo to 314L, FileKind.Video to 248L, FileKind.App to 127L, FileKind.Audio to 96L, FileKind.Other to 36L, FileKind.Document to 21L)
    .map { (kind, size) -> ShelfItem(kind, "", "", size) }
