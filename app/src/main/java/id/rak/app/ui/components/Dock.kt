package id.rak.app.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import id.rak.app.R
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.hasLargeText

enum class DockTab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int, @param:DrawableRes val activeIcon: Int) {
    Home(R.string.tab_home, R.drawable.ic_home, R.drawable.ic_home_fill),
    Files(R.string.tab_files, R.drawable.ic_folder, R.drawable.ic_folder_fill),
    Music(R.string.tab_music, R.drawable.ic_music_note, R.drawable.ic_music_note_fill),
}

@Immutable
class DockPlayer(val title: String, val samples: FloatArray, val progress: () -> Float, val playing: Boolean)

/** Mini player and tabs in one surface at the bottom edge. No [player] means an empty queue: tabs only. */
@Composable
fun Dock(
    tab: DockTab,
    onTab: (DockTab) -> Unit,
    player: DockPlayer?,
    modifier: Modifier = Modifier,
    onOpenPlayer: () -> Unit = {},
    onTogglePlay: () -> Unit = {},
    onNext: () -> Unit = {},
    cover: @Composable () -> Unit = {},
    /** For the gesture that pulls the full player up. */
    playerModifier: Modifier = Modifier,
    /** Something more urgent than switching tabs, such as actions for a selection. */
    instead: (@Composable () -> Unit)? = null,
) {
    DockSurface(modifier) {
        val last = remember { Last<DockPlayer>() }.apply { if (player != null) value = player }
        AnimatedVisibility(player != null, enter = expandVertically(RakMotion.player()) + fadeIn(RakMotion.fade()), exit = shrinkVertically(RakMotion.player()) + fadeOut(RakMotion.leave())) {
            Column {
                last.value?.let { MiniPlayer(it, onOpenPlayer, onTogglePlay, onNext, cover, playerModifier) }
                Spacer(Modifier.height(8.dp))
            }
        }
        AnimatedContent(instead, contentKey = { it != null }, transitionSpec = { fades() }, label = "bar") { bar -> if (bar != null) bar() else Tabs(tab, onTab) }
    }
}

/** Kept for the moment in which it leaves the screen. */
private class Last<T : Any> { var value: T? = null }

@Composable
private fun Tabs(tab: DockTab, onTab: (DockTab) -> Unit) {
    val shares = DockTab.entries.map { entry ->
        animateFloatAsState(if (entry == tab) 2f else 1f, RakMotion.tab(), label = "tabShare")
    }
    FittedRow(gap = 4.dp, Modifier.selectableGroup(), share = { shares[it].value }) {
        for (entry in DockTab.entries) Tab(entry, entry == tab) { onTab(entry) }
    }
}

/** The raised bottom edge that carries the player, the tabs and every bar that replaces them. */
@Composable
fun DockSurface(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalRakColors.current
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.line, RakShape.sheet) // shows as a hairline along the top edge
            .padding(top = 1.dp)
            .clip(RakShape.sheet)
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
        content = content,
    )
}

@Composable
private fun Tab(entry: DockTab, active: Boolean, onClick: () -> Unit) {
    val colors = LocalRakColors.current
    val container by animateColorAsState(if (active) colors.primary else colors.primary.copy(alpha = 0f), RakMotion.fade(), label = "tabFill")
    val content by animateColorAsState(if (active) colors.onPrimary else colors.inkMuted, RakMotion.fade(), label = "tabText")
    Box(
        Modifier
            .testTag("tab-${entry.name}")
            .defaultMinSize(minHeight = 52.dp)
            .clip(RakShape.full)
            .background(container)
            .selectable(active, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val icon = @Composable {
            Icon(painterResource(if (active) entry.activeIcon else entry.icon), contentDescription = null, tint = content)
        }
        val label = @Composable {
            Text(stringResource(entry.label), color = content, style = RakType.segment, maxLines = 1, softWrap = false)
        }
        // Large text needs the full width of the tab, so the icon moves on top.
        if (hasLargeText()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { icon(); label() }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { icon(); label() }
        }
    }
}

@Composable
private fun MiniPlayer(
    player: DockPlayer,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    cover: @Composable () -> Unit,
    modifier: Modifier,
) {
    val colors = LocalRakColors.current
    Row(modifier.fillMaxWidth().defaultMinSize(minHeight = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(RakShape.action)
                .clickable(onClickLabel = stringResource(R.string.action_open_player), role = Role.Button, onClick = onOpen)
                .padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(44.dp).clip(RakShape.tile).background(colors.surfaceHigh)) { cover() }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                AnimatedContent(player.title, transitionSpec = { fades() }, label = "dockTitle") {
                    Text(it, style = RakType.rowTitle.copy(fontSize = RakType.segment.fontSize), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Waveform(
                    player.samples, player.progress, Modifier.fillMaxWidth().padding(top = 5.dp),
                    bars = MINI_BARS, height = 14.dp, gap = 2.dp,
                )
            }
        }
        PlayButton(
            player.playing, onTogglePlay,
            size = DpSize(48.dp, 48.dp), playingRadius = 16.dp, iconSize = 28.dp,
            container = colors.surfaceHigh, content = colors.ink,
        )
        IconButton(onNext, Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_skip_next_fill), stringResource(R.string.action_next), tint = colors.ink)
        }
    }
}
