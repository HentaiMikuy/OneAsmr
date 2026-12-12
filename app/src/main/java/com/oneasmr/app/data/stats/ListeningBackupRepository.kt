package com.oneasmr.app.data.stats

import android.net.Uri
import com.oneasmr.app.data.local.ListeningSessionDao
import com.oneasmr.app.data.local.settings.ListeningBackupTarget
import com.oneasmr.app.data.local.settings.SettingsStore
import com.oneasmr.app.data.repository.RootDisplayNameResolver
import com.oneasmr.app.data.repository.ScanRootPermissionStore
import com.oneasmr.app.data.repository.ScanRootsStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Serialize automatic saves, manual saves, folder changes and imports off the player thread. */
@Singleton
class ListeningBackupRepository @Inject constructor(
    private val dao: ListeningSessionDao,
    private val settings: SettingsStore,
    private val files: ListeningBackupFiles,
    private val permissions: ScanRootPermissionStore,
    private val names: RootDisplayNameResolver,
    private val scanRoots: ScanRootsStore,
) {
    private val mutex = Mutex()
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val automaticFailure = MutableStateFlow(false)
    val autoSaveFailed = automaticFailure.asStateFlow()
    val target = settings.listeningBackup.distinctUntilChanged()

    /** Save the latest committed rows. No I/O on the recording path. */
    fun requestSave() {
        requests.trySend(Unit)
    }

    /** Application lifetime, independent of whether a statistics page or player is visible. */
    suspend fun monitor() {
        requestSave() // Catch up on sessions saved just before a previous process stopped.
        for (request in requests) {
            delay(1_000)
            try {
                saveNow()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                automaticFailure.value = true
            }
        }
    }

    suspend fun chooseFolder(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val tree = uri.toString()
            val old = target.first()
            val alreadyGranted = tree in permissions.persistedTreeUris()
            if (!permissions.takePersistable(tree)) throw SecurityException("No persistent folder access")
            val saved = try {
                val destination = old?.takeIf { it.treeUri == tree }
                    ?: ListeningBackupTarget(tree, names.resolve(tree, uri.lastPathSegment ?: tree))
                save(destination).also { if (!it) settings.setListeningBackup(destination) }
            } catch (e: Exception) {
                if (!alreadyGranted && old?.treeUri != tree) releaseIfUnused(tree)
                throw e
            }
            automaticFailure.value = false
            if (old != null && old.treeUri != tree) releaseIfUnused(old.treeUri)
            saved
        }
    }

    suspend fun disable() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val old = target.first() ?: return@withLock
            settings.setListeningBackup(null)
            automaticFailure.value = false
            releaseIfUnused(old.treeUri)
        }
    }

    private suspend fun releaseIfUnused(tree: String) {
        // If another store cannot be read, leave the grant intact. Cleanup must not
        // roll back a completed switch or revoke a folder being scanned.
        try {
            if (scanRoots.roots.first().none { it.treeUri == tree }) permissions.releasePersistable(tree)
        } catch (e: CancellationException) {
            throw e
        } catch (_: java.io.IOException) {
            return
        }
    }

    suspend fun saveNow(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val destination = target.first() ?: return@withLock false
            save(destination).also { automaticFailure.value = false }
        }
    }

    private suspend fun save(destination: ListeningBackupTarget): Boolean {
        if (destination.treeUri !in permissions.persistedTreeUris()) throw SecurityException("Folder access lost")
        val snapshot = ListeningBackupFile.snapshot(dao.getAll(), System.currentTimeMillis()) ?: return false
        val previous = files.previous(destination)
        if (previous?.sessions == snapshot.sessions) return true

        // Never truncate a previous file. Publish the new URI only after a verified read-back.
        val saved = files.create(destination, snapshot)
        settings.setListeningBackup(saved)
        if (previous != null && snapshot.includes(previous)) {
            destination.fileUri?.let { files.discard(Uri.parse(it)) }
        }
        return true
    }

    suspend fun preview(uri: Uri): ListeningBackupFile = withContext(Dispatchers.IO) {
        mutex.withLock { files.read(uri) }
    }

    /** Import only the validated snapshot the user saw. Never gain write access to the source. */
    suspend fun restore(backup: ListeningBackupFile): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            dao.mergeHistory(backup.sessions).also { if (it > 0) requestSave() }
        }
    }
}
