package id.rak.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.rak.app.BuildConfig
import id.rak.app.R
import id.rak.app.data.prefs.Settings
import id.rak.app.data.prefs.SettingsRepository
import id.rak.app.ui.components.SegmentRow
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType
import id.rak.app.ui.theme.ThemeMode

@Composable
fun SettingsScreen(repository: SettingsRepository, onBack: () -> Unit) {
    val viewModel = viewModel { SettingsViewModel(repository) }
    val settings by viewModel.state.collectAsStateWithLifecycle()
    val notSaved by viewModel.notSaved.collectAsStateWithLifecycle()
    SettingsContent(settings, onBack, viewModel::save, notSaved)
}

@Composable
internal fun SettingsContent(
    settings: Settings?,
    onBack: () -> Unit,
    save: (suspend SettingsRepository.() -> Boolean) -> Unit,
    notSaved: Boolean = false,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 12.dp, bottom = 24.dp)) {
        IconButton(onBack, Modifier.padding(start = 12.dp).size(48.dp)) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
        }
        Text(
            stringResource(R.string.settings_title),
            Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 4.dp).semantics { heading() },
            style = RakType.displayTitle,
        )
        if (settings != null) {
            Section(R.string.settings_theme)
            SegmentRow(
                listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
                settings.theme.ordinal,
                onSelect = { save { setTheme(ThemeMode.entries[it]) } },
                Modifier.padding(horizontal = RakSpace.edge),
            )
            AnimatedVisibility(settings.theme != ThemeMode.Light) {
                SwitchRow(stringResource(R.string.theme_black), stringResource(R.string.theme_black_body), settings.pureBlack) { save { setPureBlack(it) } }
            }
            Section(R.string.settings_files)
            SwitchRow(stringResource(R.string.settings_hidden), stringResource(R.string.settings_hidden_body), settings.showHidden) { save { setShowHidden(it) } }
            SwitchRow(
                stringResource(R.string.settings_trash), stringResource(if (settings.useTrash) R.string.settings_trash_body else R.string.settings_trash_off_body), settings.useTrash,
            ) { save { setUseTrash(it) } }
            Section(R.string.tab_music)
            SwitchRow(stringResource(R.string.settings_short), stringResource(R.string.settings_short_body), settings.skipShort) { save { setSkipShort(it) } }
            SwitchRow(stringResource(R.string.settings_cover_colors), stringResource(R.string.settings_cover_colors_body), settings.coverColors) { save { setCoverColors(it) } }
            SwitchRow(stringResource(R.string.settings_unplug), stringResource(R.string.settings_unplug_body), settings.pauseOnUnplug) { save { setPauseOnUnplug(it) } }
        }
        if (notSaved) {
            Text(
                stringResource(R.string.settings_not_saved),
                Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = RakType.body,
            )
        }
        Text(
            stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
            Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 28.dp),
            style = RakType.rowMeta,
            color = LocalRakColors.current.inkMuted,
        )
    }
}

@Composable
private fun Section(title: Int) = Text(
    stringResource(title), Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 28.dp, bottom = 12.dp).semantics { heading() }, style = RakType.section,
)

@Composable
private fun SwitchRow(title: String, body: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalRakColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .defaultMinSize(minHeight = 72.dp)
            .padding(horizontal = RakSpace.edge, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = RakType.rowTitle)
            Text(body, style = RakType.rowMeta, color = colors.inkMuted)
        }
        Spacer(Modifier.width(16.dp))
        Switch(
            on, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = colors.primary, checkedThumbColor = colors.onPrimary,
                uncheckedTrackColor = colors.surfaceHigh, uncheckedThumbColor = colors.inkMuted, uncheckedBorderColor = colors.inkMuted,
            ),
        )
    }
}
