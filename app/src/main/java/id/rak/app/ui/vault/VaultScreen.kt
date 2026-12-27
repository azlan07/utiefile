package id.rak.app.ui.vault

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import id.rak.app.R
import id.rak.app.core.FileKind
import id.rak.app.core.Formatters
import id.rak.app.data.vault.LockedFile
import id.rak.app.data.vault.VaultState
import id.rak.app.ui.components.ActionBar
import id.rak.app.ui.components.BarAction
import id.rak.app.ui.components.DockSurface
import id.rak.app.ui.components.EmptyState
import id.rak.app.ui.components.FileRow
import id.rak.app.ui.components.Place
import id.rak.app.ui.components.RakButton
import id.rak.app.ui.components.RakSheet
import id.rak.app.ui.components.RakTextButton
import id.rak.app.ui.components.text
import id.rak.app.ui.files.SelectionHeader
import id.rak.app.ui.files.SheetAction
import id.rak.app.ui.files.countOf
import id.rak.app.ui.immich.Zoomable
import id.rak.app.ui.player.LightSystemBarIcons
import id.rak.app.ui.settings.SettingsPage
import id.rak.app.ui.theme.LocalRakColors
import id.rak.app.ui.theme.RakMotion
import id.rak.app.ui.theme.RakShape
import id.rak.app.ui.theme.RakSpace
import id.rak.app.ui.theme.RakType

@Immutable
class VaultActions(
    val back: () -> Unit = {},
    val typed: () -> Unit = {},
    val create: (password: String, again: String) -> Unit = { _, _ -> },
    val unlock: (password: String) -> Unit = {},
    /** Android asks for the finger or PIN first. */
    val unlockWithPhone: () -> Unit = {},
    val usePhone: (Boolean) -> Unit = {},
    val declinePhone: () -> Unit = {},
    val changePassword: (old: String, new: String, again: String, onDone: () -> Unit) -> Unit = { _, _, _, _ -> },
    val lockPending: () -> Unit = {},
    val dropPending: () -> Unit = {},
    val takeOut: (List<LockedFile>) -> Unit = {},
    val delete: (List<LockedFile>) -> Unit = {},
    val backUp: () -> Unit = {},
    val restore: (password: String) -> Unit = {},
    val dropBackup: () -> Unit = {},
    /** Hands a copy to another app. */
    val open: (LockedFile) -> Unit = {},
    val read: suspend (LockedFile) -> ByteArray? = { null },
)

private enum class VaultSheet { Menu, Backup, Password }

/** [canUsePhone] is false on a phone without a lock screen. [cover] draws over the whole window, behind the system bars too. */
@Composable
fun VaultScreen(state: VaultUiState, canUsePhone: Boolean, actions: VaultActions, cover: @Composable (content: @Composable () -> Unit) -> Unit = { it() }) {
    Secret()
    when (val vault = state.vault) {
        VaultState.Unknown -> Unit // for a blink
        VaultState.None -> Create(state, actions)
        is VaultState.Locked -> Locked(vault, state, actions)
        is VaultState.Open -> Contents(vault, state, canUsePhone, actions, cover)
    }
    if (state.backup != null && state.vault != VaultState.Unknown) RakSheet(stringResource(R.string.vault_restore_title), actions.dropBackup) {
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding()) {
            Text(stringResource(R.string.vault_restore_body), Modifier.padding(top = 8.dp, bottom = 16.dp), style = RakType.body, color = LocalRakColors.current.inkMuted)
            var password by remember { mutableStateOf("") }
            PasswordField(R.string.vault_password, password, { password = it; actions.typed() }, state.error, onDone = { actions.restore(password) })
            RakButton(stringResource(if (state.busy) R.string.vault_opening else R.string.vault_restore), { actions.restore(password) }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
}

/** No screenshots, and a blank card among the recent apps. */
@Composable
private fun Secret() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

@Composable
private fun Create(state: VaultUiState, actions: VaultActions) = SettingsPage(stringResource(R.string.vault_title), actions.back) {
    val muted = LocalRakColors.current.inkMuted
    Column(Modifier.padding(horizontal = RakSpace.edge)) {
        Text(stringResource(R.string.vault_intro), Modifier.padding(top = 8.dp), style = RakType.body, color = muted)
        Text(stringResource(R.string.vault_intro_password), Modifier.padding(top = 12.dp, bottom = 20.dp), style = RakType.body, color = muted)
        // Neither is written into the state that Android keeps.
        var password by remember { mutableStateOf("") }
        var again by remember { mutableStateOf("") }
        val create = { actions.create(password, again) }
        val shown = state.error.takeIf { state.backup == null }
        PasswordField(R.string.vault_password, password, { password = it; actions.typed() }, shown.takeIf { it != R.string.vault_not_same }, R.string.vault_password_hint)
        PasswordField(R.string.vault_password_again, again, { again = it; actions.typed() }, shown.takeIf { it == R.string.vault_not_same }, onDone = create)
        Text(stringResource(R.string.vault_no_recovery), Modifier.padding(top = 4.dp, bottom = 20.dp), style = RakType.rowTitle)
        RakButton(stringResource(if (state.busy) R.string.vault_opening else R.string.vault_create), create, Modifier.fillMaxWidth())
        Text(stringResource(R.string.vault_backup_hint), Modifier.padding(top = 20.dp), style = RakType.rowMeta, color = muted)
    }
}

@Composable
private fun Locked(vault: VaultState.Locked, state: VaultUiState, actions: VaultActions) = SettingsPage(stringResource(R.string.vault_title), actions.back) {
    Column(Modifier.padding(horizontal = RakSpace.edge)) {
        Text(
            stringResource(if (vault.withPhone) R.string.vault_locked_phone_body else R.string.vault_locked_body), Modifier.padding(top = 8.dp, bottom = 20.dp),
            style = RakType.body, color = LocalRakColors.current.inkMuted,
        )
        if (vault.withPhone) RakButton(stringResource(R.string.vault_open_phone), actions.unlockWithPhone, Modifier.fillMaxWidth().padding(bottom = 24.dp))
        var password by remember { mutableStateOf("") }
        val unlock = { actions.unlock(password) }
        PasswordField(R.string.vault_password, password, { password = it; actions.typed() }, state.error.takeIf { state.backup == null }, onDone = unlock)
        val label = stringResource(if (state.busy) R.string.vault_opening else R.string.vault_open)
        if (vault.withPhone) RakTextButton(label, unlock, Modifier.fillMaxWidth()) else RakButton(label, unlock, Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@Composable
internal fun PasswordField(label: Int, value: String, onChange: (String) -> Unit, error: Int? = null, hint: Int? = null, onDone: (() -> Unit)? = null) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("password-$label"),
        label = { Text(stringResource(label)) }, isError = error != null,
        supportingText = (error ?: hint)?.let { { Text(stringResource(it), if (error != null) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier) } },
        trailingIcon = {
            IconButton({ visible = !visible }, Modifier.size(48.dp)) {
                val colors = LocalRakColors.current
                Icon(painterResource(R.drawable.ic_visibility), stringResource(if (visible) R.string.vault_password_hide else R.string.vault_password_show), tint = if (visible) colors.primary else colors.inkMuted)
            }
        },
        singleLine = true, shape = RakShape.box, textStyle = RakType.body,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        // A keyboard learns what is typed, except in a password field.
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = if (onDone == null) ImeAction.Next else ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
    )
}

@Composable
private fun Contents(vault: VaultState.Open, state: VaultUiState, canUsePhone: Boolean, actions: VaultActions, cover: @Composable (content: @Composable () -> Unit) -> Unit) {
    val muted = LocalRakColors.current.inkMuted
    var picked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var doomed by remember { mutableStateOf(emptyList<LockedFile>()) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    var sheet by rememberSaveable { mutableStateOf<VaultSheet?>(null) }
    val selection = vault.files.filter { it.id in picked }
    val clear = { picked = emptyList() }
    val toggle = { file: LockedFile -> picked = if (file.id in picked) picked - file.id else picked + file.id }
    BackHandler(selection.isNotEmpty(), clear)

    Column(Modifier.fillMaxSize()) {
        if (selection.isEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(actions.back, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back)) }
                Spacer(Modifier.weight(1f))
                IconButton({ sheet = VaultSheet.Menu }, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.action_more)) }
            }
            Text(stringResource(R.string.vault_title), Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 4.dp).semantics { heading() }, style = RakType.displayTitle)
            val line = when {
                state.preparing != null -> stringResource(R.string.vault_preparing, state.preparing)
                vault.files.isNotEmpty() -> stringResource(R.string.vault_summary, countOf(vault.files.map { it.entry }).text(), Formatters.size(vault.files.sumOf { it.meta.size }))
                else -> null
            }
            if (line != null) Text(line, Modifier.padding(start = RakSpace.edge, end = RakSpace.edge, top = 4.dp, bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = RakType.body, color = muted)
        } else {
            SelectionHeader(selection.map { it.entry }, onClear = clear, onAll = { picked = vault.files.map { it.id } })
        }
        if (vault.damaged > 0) Text(stringResource(R.string.vault_damaged, Formatters.count(vault.damaged)), Modifier.padding(horizontal = RakSpace.edge, vertical = 8.dp), style = RakType.rowTitle)
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(vault.files, key = { _, file -> file.id }) { index, file ->
                    FileRow(
                        file.entry, "${Formatters.size(file.meta.size)}, ${file.meta.dir.substringAfterLast('/')}", file.id in picked, selecting = selection.isNotEmpty(),
                        onOpen = { if (file.isPhoto) viewing = file.id else actions.open(file) }, onSelect = { toggle(file) }, stringResource(R.string.action_select), Modifier.animateItem(), longPress = true, place = Place.of(index, vault.files.size),
                    )
                }
            }
            // Above the list, or a screen reader takes the empty list for it.
            if (vault.files.isEmpty() && vault.damaged == 0) EmptyState(stringResource(R.string.vault_empty_title), stringResource(R.string.vault_empty_body))
        }
        AnimatedVisibility(selection.isNotEmpty(), enter = expandVertically(RakMotion.player()), exit = shrinkVertically(RakMotion.player())) {
            DockSurface {
                ActionBar(
                    listOf(
                        BarAction(stringResource(R.string.vault_take_out), R.drawable.ic_restore_from_trash) { actions.takeOut(selection); clear() },
                        BarAction(stringResource(R.string.trash_delete_forever), R.drawable.ic_delete_forever) { doomed = selection },
                    ),
                )
            }
        }
    }

    val photos = vault.files.filter { it.isPhoto }
    viewing?.let { id -> photos.indexOfFirst { it.id == id }.takeIf { it >= 0 } }?.let { start -> cover { Photos(photos, start, actions.read) { viewing = null } } }

    if (doomed.isNotEmpty()) RakSheet(stringResource(R.string.trash_confirm_title, countOf(doomed.map { it.entry }).text()), { doomed = emptyList() }) {
        Question(R.string.vault_delete_body, R.string.trash_delete_forever, { actions.delete(doomed); doomed = emptyList(); clear() }, R.string.action_cancel) { doomed = emptyList() }
    }
    when {
        state.offersPhone -> RakSheet(stringResource(R.string.vault_offer_title), actions.declinePhone) {
            Question(R.string.vault_offer_body, R.string.vault_offer_yes, { actions.usePhone(true) }, R.string.vault_offer_no, actions.declinePhone)
        }
        state.pending.isNotEmpty() -> RakSheet(stringResource(R.string.vault_confirm_title, countOf(state.pending).text()), actions.dropPending) {
            Question(R.string.vault_confirm_body, R.string.vault_lock, actions.lockPending, R.string.action_cancel, actions.dropPending)
        }
    }
    val close = { sheet = null }
    when (sheet) {
        VaultSheet.Menu -> RakSheet(stringResource(R.string.vault_title), close) {
            Column(Modifier.padding(top = 8.dp)) {
                if (vault.files.isNotEmpty()) SheetAction(stringResource(R.string.vault_backup), R.drawable.ic_download, { sheet = VaultSheet.Backup })
                SheetAction(stringResource(R.string.vault_change), R.drawable.ic_edit, { sheet = VaultSheet.Password })
                if (canUsePhone) SheetAction(stringResource(if (vault.withPhone) R.string.vault_menu_phone_off else R.string.vault_menu_phone_on), R.drawable.ic_lock, { close(); actions.usePhone(!vault.withPhone) })
            }
        }
        VaultSheet.Backup -> RakSheet(stringResource(R.string.vault_backup), close) { Question(R.string.vault_backup_body, R.string.vault_backup_yes, { close(); actions.backUp() }, R.string.action_cancel, close) }
        VaultSheet.Password -> RakSheet(stringResource(R.string.vault_change), { close(); actions.typed() }) { NewPassword(state, actions, close) }
        null -> Unit
    }
}

@Composable
private fun ColumnScope.Question(body: Int, yes: Int, onYes: () -> Unit, no: Int, onNo: () -> Unit) {
    Text(stringResource(body), Modifier.padding(top = 8.dp, bottom = 24.dp).weight(1f, fill = false).verticalScroll(rememberScrollState()), style = RakType.body, color = LocalRakColors.current.inkMuted)
    RakButton(stringResource(yes), onYes, Modifier.fillMaxWidth())
    RakTextButton(stringResource(no), onNo, Modifier.fillMaxWidth().padding(top = 4.dp))
}

@Composable
private fun NewPassword(state: VaultUiState, actions: VaultActions, onDone: () -> Unit) = Column(Modifier.verticalScroll(rememberScrollState()).imePadding()) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val change = { actions.changePassword(old, new, again, onDone) }
    Text(stringResource(R.string.vault_change_body), Modifier.padding(top = 8.dp, bottom = 16.dp), style = RakType.body, color = LocalRakColors.current.inkMuted)
    PasswordField(R.string.vault_password_old, old, { old = it; actions.typed() }, state.error.takeIf { it == R.string.vault_wrong })
    PasswordField(R.string.vault_password_new, new, { new = it; actions.typed() }, state.error.takeIf { it == R.string.vault_too_short || it == R.string.vault_create_failed }, R.string.vault_password_hint)
    PasswordField(R.string.vault_password_again, again, { again = it; actions.typed() }, state.error.takeIf { it == R.string.vault_not_same }, onDone = change)
    RakButton(stringResource(if (state.busy) R.string.vault_opening else R.string.vault_change), change, Modifier.fillMaxWidth().padding(top = 8.dp))
}

/** Larger ones would not fit into the app's memory twice, so another app gets them. */
private val LockedFile.isPhoto get() = entry.kind == FileKind.Photo && meta.size <= 60_000_000

/** One picture after the other, read straight from the locked files. No copy of them is kept anywhere. */
@Composable
private fun Photos(photos: List<LockedFile>, start: Int, read: suspend (LockedFile) -> ByteArray?, onClose: () -> Unit) {
    val pager = rememberPagerState(start) { photos.size }
    var bars by rememberSaveable { mutableStateOf(true) }
    BackHandler(onBack = onClose)
    LightSystemBarIcons(true)
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("locked-photos")) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { photos[it].id }, pageSpacing = 16.dp) { place ->
            val photo = photos[place]
            // null while reading, empty when that failed
            val bytes by produceState<ByteArray?>(null, photo.id) { value = read(photo) ?: ByteArray(0) }
            var failed by remember(photo.id) { mutableStateOf(false) }
            Zoomable(photo.id, stringResource(R.string.vault_photo, photo.meta.name), active = place == pager.settledPage, onTap = { bars = !bars }, failed = failed || bytes?.isEmpty() == true) { held ->
                val context = LocalContext.current
                bytes?.takeIf { it.isNotEmpty() }?.let {
                    val request = remember(it) { ImageRequest.Builder(context).data(it).memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build() }
                    AsyncImage(request, contentDescription = null, held.fillMaxSize(), contentScale = ContentScale.Fit, onError = { failed = true })
                }
            }
        }
        if (bars) Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose, Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.viewer_close), tint = Color.White) }
            Text(photos[pager.settledPage.coerceAtMost(photos.lastIndex)].meta.name, Modifier.weight(1f).padding(horizontal = 8.dp), color = Color.White, style = RakType.rowTitle, maxLines = 1)
        }
    }
}
