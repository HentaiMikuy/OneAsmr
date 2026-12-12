package com.oneasmr.app.data.local.settings

import kotlinx.serialization.Serializable

/** Only the last verified file created for this folder is eligible for rotation. */
@Serializable
data class ListeningBackupTarget(
    val treeUri: String,
    val folderName: String,
    val fileUri: String? = null,
    val fileName: String? = null,
    val savedAt: Long? = null,
)
