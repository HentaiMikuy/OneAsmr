package com.oneasmr.app.ui.stats

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oneasmr.app.R
import com.oneasmr.app.data.stats.ListeningBackupFile
import com.oneasmr.app.data.stats.ListeningBackupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class BackupDialogState(
    val busy: Boolean = false,
    val preview: ListeningBackupFile? = null,
    @StringRes val message: Int? = null,
    val mergedCount: Int? = null,
    val error: Boolean = false,
)

@HiltViewModel
internal class ListeningBackupViewModel @Inject constructor(
    private val repository: ListeningBackupRepository,
) : ViewModel() {
    val target = repository.target
    val autoSaveFailed = repository.autoSaveFailed
    private val state = MutableStateFlow(BackupDialogState())
    val ui = state.asStateFlow()

    fun chooseFolder(uri: Uri) = runOperation(R.string.backup_write_failed) {
        saveResult(repository.chooseFolder(uri))
    }

    fun save() = runOperation(R.string.backup_write_failed) {
        saveResult(repository.saveNow())
    }

    private fun saveResult(saved: Boolean) = BackupDialogState(
        message = if (saved) R.string.backup_saved else R.string.backup_waiting,
    )

    fun disable() = runOperation(R.string.backup_disable_failed) {
        repository.disable()
        BackupDialogState(message = R.string.backup_disabled)
    }

    fun preview(uri: Uri) = runOperation(R.string.backup_invalid) {
        BackupDialogState(preview = repository.preview(uri))
    }

    fun confirmRestore() {
        val snapshot = ui.value.preview ?: return
        runOperation(R.string.backup_restore_failed) {
            val count = repository.restore(snapshot)
            BackupDialogState(message = R.string.backup_restored, mergedCount = count)
        }
    }

    fun reset() {
        if (!ui.value.busy) state.value = BackupDialogState()
    }

    private fun runOperation(@StringRes failure: Int, action: suspend () -> BackupDialogState) {
        if (ui.value.busy) return
        state.value = BackupDialogState(busy = true)
        viewModelScope.launch {
            state.value = try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                BackupDialogState(message = failure, error = true)
            }
        }
    }
}
