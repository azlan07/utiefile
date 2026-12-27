package id.rak.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.rak.app.ui.theme.RakMotion

/** Gives way a little under the finger. [source] is the one the click is made with. */
@Composable
internal fun Modifier.yields(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.96f else 1f, RakMotion.press(), label = "yields")
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** Fades in and rises a little into place, the first time it is there. With an [order] several follow each other. */
@Composable
internal fun Modifier.comesUp(order: Int = 0): Modifier {
    var done by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (done) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (done) return@LaunchedEffect
        progress.animateTo(1f, RakMotion.follow(order))
        done = true
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 20.dp.toPx()
    }
}

/** A line whose words change: the new ones fade in instead of jumping there. [modifier] goes to the text itself. */
@Composable
internal fun FadingText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, maxLines: Int = Int.MAX_VALUE) =
    AnimatedContent(text, transitionSpec = { fades() using SizeTransform(clip = false) }, label = "text") { Text(it, modifier, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis) }

/** One content takes the place of another. */
internal fun fades(): ContentTransform = fadeIn(RakMotion.fade()) togetherWith fadeOut(RakMotion.leave())

/** Neighbours, such as the tabs above a list: the next one comes from the side where its tab is. */
internal fun sideways(forward: Boolean): ContentTransform {
    val way = if (forward) 1 else -1
    return slideInHorizontally(RakMotion.page()) { way * it / 8 } + fadeIn(RakMotion.appear()) togetherWith
        slideOutHorizontally(RakMotion.page()) { -way * it / 8 } + fadeOut(RakMotion.leave())
}

/** Small round things that turn up: a check mark, the button in the corner. */
internal val popIn: EnterTransition = scaleIn(RakMotion.select(), initialScale = 0.5f) + fadeIn(RakMotion.fade())
internal val popOut: ExitTransition = scaleOut(RakMotion.leave(), targetScale = 0.5f) + fadeOut(RakMotion.leave())
