package id.rak.app.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion

/** Rounded square while playing, fully round when paused. The shape alone tells the state at a glance. */
@Composable
fun PlayButton(
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: DpSize = DpSize(142.dp, 88.dp),
    playingRadius: Dp = 28.dp,
    iconSize: Dp = 40.dp,
    container: Color = LocalRakColors.current.primary,
    content: Color = LocalRakColors.current.onPrimary,
) {
    val radius by animateDpAsState(if (playing) playingRadius else size.height / 2, RakMotion.press(), label = "playRadius")
    val label = stringResource(if (playing) R.string.action_pause else R.string.action_play)
    Box(
        modifier
            .size(size)
            .graphicsLayer { shape = RoundedCornerShape(radius.coerceAtLeast(0.dp)); clip = true } // the spring may overshoot
            .background(container)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(playing, animationSpec = RakMotion.fade(), label = "playIcon") { isPlaying ->
            Icon(
                painterResource(if (isPlaying) R.drawable.ic_pause_fill else R.drawable.ic_play_arrow_fill),
                contentDescription = null,
                Modifier.size(iconSize),
                tint = content,
            )
        }
    }
}
