package com.oneasmr.app.data.stats

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.oneasmr.app.data.local.settings.ListeningBackupTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/** SAF files live in a user-selected shared folder and survive application uninstall. */
class ListeningBackupFiles @Inject constructor(@ApplicationContext context: Context) {
    private val resolver = context.contentResolver

    fun read(uri: Uri): ListeningBackupFile {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        return resolver.openInputStream(uri)?.buffered()?.use { ListeningBackupFile.read(it) }
            ?: throw IOException("Cannot open listening history")
    }

    fun previous(target: ListeningBackupTarget): ListeningBackupFile? {
        val uri = target.fileUri?.let(Uri::parse) ?: return null
        val tree = Uri.parse(target.treeUri)
        if (uri.authority != tree.authority || !DocumentsContract.isTreeUri(uri) ||
            DocumentsContract.getTreeDocumentId(uri) != DocumentsContract.getTreeDocumentId(tree)
        ) return null
        // A file moved, edited or replaced outside the app is no longer ours to retire.
        return runCatching {
            if (displayName(uri) != target.fileName) return null
            read(uri).takeIf { it.savedAt == target.savedAt }
        }.getOrNull()
    }

    fun create(target: ListeningBackupTarget, snapshot: ListeningBackupFile): ListeningBackupTarget {
        val tree = Uri.parse(target.treeUri)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val timestamp = FILE_TIME.format(Instant.ofEpochMilli(snapshot.savedAt).atZone(ZoneId.systemDefault()))
        val name = "OneAsmr-listening-$timestamp.json"
        val uri = DocumentsContract.createDocument(resolver, parent, "application/json", name)
            ?: throw IOException("Cannot create listening backup")
        check(uri.toString() != target.fileUri)
        try {
            val output = resolver.openOutputStream(uri, "w") ?: throw IOException("Cannot open backup for writing")
            output.buffered().use { snapshot.write(it) }
            if (read(uri) != snapshot) throw IOException("Incomplete listening backup")
            return target.copy(
                fileUri = uri.toString(),
                fileName = displayName(uri) ?: name,
                savedAt = snapshot.savedAt,
            )
        } catch (e: Exception) {
            discard(uri)
            throw e
        }
    }

    /** Cleanup failure can leave an extra copy, but must never invalidate a verified backup. */
    fun discard(uri: Uri) {
        runCatching { DocumentsContract.deleteDocument(resolver, uri) }
    }

    private fun displayName(uri: Uri): String? =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private companion object {
        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS", Locale.ROOT)
    }
}
