package id.rak.app.ui.vault

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.rak.app.R
import id.rak.app.core.Formatters
import id.rak.app.data.files.FileEntry
import id.rak.app.data.files.OperationKind
import id.rak.app.data.files.OperationManager
import id.rak.app.data.files.OperationSpec
import id.rak.app.data.vault.BACKUP_SUFFIX
import id.rak.app.data.vault.LockedFile
import id.rak.app.data.vault.MIN_PASSWORD
import id.rak.app.data.vault.Vault
import id.rak.app.data.vault.VaultState
import id.rak.app.ui.components.UiText
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class VaultUiState(
    val vault: VaultState = VaultState.Unknown,
    /** Chosen in a folder and waiting for a yes. */
    val pending: List<FileEntry> = emptyList(),
    /** A backup that was tapped. */
    val backup: String? = null,
    /** The phone's own lock could open the vault from now on. */
    val offersPhone: Boolean = false,
    /** Working out a key takes about a second, on purpose. */
    val busy: Boolean = false,
    val error: Int? = null,
    /** On its way to another app. */
    val preparing: String? = null,
)

class VaultViewModel(
    private val vault: Vault, private val operations: OperationManager, pending: List<FileEntry>, backup: String?, private val downloads: () -> String, private val phoneIsLocked: () -> Boolean,
    private val notify: (UiText) -> Unit,
) : ViewModel() {
    private val own = MutableStateFlow(VaultUiState(pending = pending, backup = backup))
    val state: StateFlow<VaultUiState> = combine(own, vault.state) { own, vault -> own.copy(vault = vault) }.stateIn(viewModelScope, SharingStarted.Eagerly, own.value)
    private var opening: Job? = null

    init { viewModelScope.launch { vault.look() } }

    fun typed() = own.update { it.copy(error = null) }

    fun create(password: String, again: String) = check(password, again) {
        if (!vault.create(password)) return@check R.string.vault_create_failed
        own.update { it.copy(offersPhone = phoneIsLocked()) }
        null
    }

    fun unlock(password: String) = work { if (vault.unlock(password)) null else R.string.vault_wrong }

    /** Android has already asked. */
    fun unlockWithPhone() = work { if (vault.unlockWithPhone()) null else R.string.vault_phone_failed }

    /** Android has already asked when [on]. */
    fun usePhone(on: Boolean) {
        own.update { it.copy(offersPhone = false) }
        viewModelScope.launch {
            val done = vault.usePhone(on)
            notify(UiText(if (!done) R.string.vault_phone_refused else if (on) R.string.vault_phone_on else R.string.vault_phone_off))
        }
    }

    fun declinePhone() = own.update { it.copy(offersPhone = false) }

    fun changePassword(old: String, new: String, again: String, onDone: () -> Unit) = check(new, again) {
        when {
            !vault.checkPassword(old) -> R.string.vault_wrong
            !vault.changePassword(new) -> R.string.vault_create_failed
            else -> { notify(UiText(R.string.vault_changed)); onDone(); null }
        }
    }

    fun lockPending() {
        val files = own.value.pending
        dropPending()
        val key = vault.key() ?: return
        operations.submit(OperationSpec(OperationKind.Lock, files.size, "", "")) { _, onProgress, onChange -> vault.add(key, files.map { it.path }, onProgress, onChange) }
    }

    fun dropPending() = own.update { it.copy(pending = emptyList()) }

    fun takeOut(files: List<LockedFile>) {
        val key = vault.key() ?: return
        operations.submit(OperationSpec(OperationKind.Unlock, files.size, "", "")) { ask, onProgress, onChange -> vault.takeOut(key, files, ask, onProgress, onChange) }
    }

    fun delete(files: List<LockedFile>) {
        viewModelScope.launch {
            val failed = vault.delete(files.map { it.id })
            notify(if (failed.isEmpty()) UiText(R.string.trash_deleted, files.size) else UiText(R.string.trash_delete_failed, failed.first()))
        }
    }

    fun backUp() {
        val count = (vault.state.value as? VaultState.Open)?.files?.size ?: return
        val day = Instant.ofEpochMilli(Formatters.clock()).atZone(ZoneId.systemDefault()).toLocalDate()
        val dir = downloads()
        operations.submit(OperationSpec(OperationKind.Backup, count, dir, dir.substringAfterLast('/'))) { _, onProgress, onChange -> vault.backUp(dir, "utiefile-terkunci-$day$BACKUP_SUFFIX", onProgress, onChange) }
    }

    fun restore(password: String) = work {
        val path = own.value.backup ?: return@work null
        when (vault.checkBackup(path, password)) {
            Vault.RestoreCheck.NotABackup -> R.string.vault_not_backup
            Vault.RestoreCheck.WrongPassword -> R.string.vault_wrong
            Vault.RestoreCheck.VaultIsLocked -> R.string.vault_restore_locked
            Vault.RestoreCheck.Ready -> {
                dropBackup()
                val key = vault.key()
                operations.submit(OperationSpec(OperationKind.Restore, 1, "", "")) { _, onProgress, _ -> vault.restore(key, path, password, onProgress) }
                null
            }
        }
    }

    fun dropBackup() = own.update { it.copy(backup = null, error = null) }

    suspend fun read(file: LockedFile): ByteArray? = vault.read(file)

    /** [start] hands the copy to another app. */
    fun openElsewhere(file: LockedFile, start: (FileEntry) -> Unit) {
        opening?.cancel()
        own.update { it.copy(preparing = file.meta.name) }
        opening = viewModelScope.launch {
            try {
                val copy = vault.copyToView(file)
                if (copy == null) notify(UiText(R.string.vault_view_failed, file.meta.name)) else start(copy)
            } finally {
                own.update { it.copy(preparing = null) }
            }
        }
    }

    fun left() = vault.left()
    fun cameBack() = vault.cameBack()

    private fun check(password: String, again: String, act: suspend () -> Int?) {
        val error = if (password.length < MIN_PASSWORD) R.string.vault_too_short else if (password != again) R.string.vault_not_same else null
        if (error != null) own.update { it.copy(error = error) } else work(act)
    }

    /** One after the other: a second tap while the key is worked out does nothing. */
    private fun work(act: suspend () -> Int?) {
        if (own.value.busy) return
        own.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val error = act()
            own.update { it.copy(busy = false, error = error) }
        }
    }

    /** Whoever leaves the screen has to open it again. */
    override fun onCleared() = vault.lock()
}
