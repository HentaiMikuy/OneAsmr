package com.oneasmr.app.ui.stats

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oneasmr.app.R
import java.text.DateFormat
import java.util.Date

private object LocalBackupFolder : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

/** Shared by the stats tab (including its empty state) and Settings > Storage. */
@Composable
internal fun ListeningBackupDialog(
    onDismiss: () -> Unit,
    viewModel: ListeningBackupViewModel = hiltViewModel(),
) {
    val strings = LocalResources.current
    val target by viewModel.target.collectAsStateWithLifecycle(initialValue = null)
    val failed by viewModel.autoSaveFailed.collectAsStateWithLifecycle()
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val folderPicker = rememberLauncherForActivityResult(LocalBackupFolder) { uri ->
        if (uri != null) viewModel.chooseFolder(uri)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.preview(uri)
    }

    fun close() {
        viewModel.reset()
        onDismiss()
    }

    val preview = state.preview
    if (preview != null) {
        AlertDialog(
            onDismissRequest = viewModel::reset,
            title = { Text(strings.getString(R.string.backup_restore_title)) },
            text = {
                Text(
                    strings.getString(
                        R.string.backup_preview,
                        backupTime(strings, preview.savedAt),
                        preview.sessions.size,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmRestore) { Text(strings.getString(R.string.backup_merge)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::reset) { Text(strings.getString(R.string.cancel)) }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = ::close,
        title = { Text(strings.getString(R.string.backup_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val folder = target
                if (folder != null) {
                    Text(strings.getString(R.string.backup_folder, folder.folderName), style = MaterialTheme.typography.titleSmall)
                    Text(
                        folder.savedAt?.let { time ->
                            strings.getString(R.string.backup_latest, backupTime(strings, time), folder.fileName.orEmpty())
                        } ?: strings.getString(R.string.backup_waiting),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (state.busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    val message = state.message
                    if (message != null && !(message == R.string.backup_waiting && folder != null && folder.savedAt == null)) {
                        Text(
                            state.mergedCount?.let { strings.getString(message, it) } ?: strings.getString(message),
                            color = if (state.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (failed && message != R.string.backup_write_failed) {
                        Text(strings.getString(R.string.backup_write_failed), color = MaterialTheme.colorScheme.error)
                    }
                }
                Text(strings.getString(R.string.backup_info), style = MaterialTheme.typography.bodyMedium)
                if (folder != null) {
                    Button(onClick = viewModel::save, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                        Text(strings.getString(R.string.backup_now))
                    }
                }
                OutlinedButton(
                    onClick = { folderPicker.launch(folder?.treeUri?.let(Uri::parse)) },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(strings.getString(if (folder == null) R.string.backup_choose else R.string.backup_change))
                }
                if (folder != null) {
                    TextButton(onClick = viewModel::disable, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                        Text(strings.getString(R.string.backup_disable))
                    }
                }
                HorizontalDivider()
                Text(strings.getString(R.string.backup_restore_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    // Some file managers return JSON as plain text or application/octet-stream.
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(strings.getString(R.string.backup_restore))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::close) { Text(strings.getString(R.string.close)) }
        },
    )
}

private fun backupTime(resources: Resources, epochMs: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, resources.configuration.locales[0])
        .format(Date(epochMs))
