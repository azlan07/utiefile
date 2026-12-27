package id.rak.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakType

/** One pill in two parts: play everything here in order, or shuffled. */
@Composable
fun PlayAllButton(label: String, onPlay: () -> Unit, onShuffle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalRakColors.current
    val play = remember { MutableInteractionSource() }
    val shuffle = remember { MutableInteractionSource() }
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier
                .weight(1f)
                .yields(play)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 8.dp, bottomEnd = 8.dp, bottomStart = 28.dp))
                .background(colors.primary)
                .clickable(role = Role.Button, interactionSource = play, onClick = onPlay)
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_play_arrow_fill), contentDescription = null, tint = colors.onPrimary)
            Text(label, color = colors.onPrimary, style = RakType.button)
        }
        Box(
            Modifier
                .width(72.dp).fillMaxHeight()
                .yields(shuffle)
                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 28.dp, bottomEnd = 28.dp, bottomStart = 8.dp))
                .background(colors.primary)
                .clickable(role = Role.Button, interactionSource = shuffle, onClick = onShuffle),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_shuffle), stringResource(R.string.action_shuffle_these), tint = colors.onPrimary) }
    }
}
