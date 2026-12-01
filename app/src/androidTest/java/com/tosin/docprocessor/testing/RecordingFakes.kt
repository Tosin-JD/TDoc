package com.tosin.docprocessor.testing

import com.tosin.docprocessor.data.clipboard.ClipboardContent
import com.tosin.docprocessor.data.clipboard.ClipboardGateway
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.domain.editor.SelectionSerializer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory recents store that records writes for intent/effect assertions. */
class RecordingRecentFileDao : RecentFileDao {
    private val flow = MutableStateFlow<List<RecentFile>>(emptyList())
    val inserted = mutableListOf<RecentFile>()
    val updated = mutableListOf<Pair<String, RecentFile>>()
    val deleted = mutableListOf<String>()

    override fun getRecentFiles(): Flow<List<RecentFile>> = flow

    override suspend fun insertFile(file: RecentFile) {
        inserted += file
        flow.value = flow.value.filterNot { it.uri == file.uri } + file
    }

    override suspend fun updateFile(oldUri: String, file: RecentFile) {
        updated += oldUri to file
        flow.value = flow.value.filterNot { it.uri == oldUri || it.uri == file.uri } + file
    }

    override suspend fun deleteFile(uri: String) {
        deleted += uri
        flow.value = flow.value.filterNot { it.uri == uri }
    }

    override suspend fun pruneOldFiles(): Int = 0
}

/** Clipboard fake that can replay plain-text, HTML and TDoc-native clips. */
class RecordingClipboardGateway : ClipboardGateway {
    var lastPayload: SelectionSerializer.ClipboardPayload? = null
        private set

    var content: ClipboardContent? = null

    override fun setSelection(payload: SelectionSerializer.ClipboardPayload) {
        lastPayload = payload
        content = ClipboardContent(payload.plainText, payload.html, tdocPayload = null)
    }

    override fun read(): ClipboardContent? = content

    override fun plainText(): String? = content?.plainText

    override fun htmlText(): String? = content?.html
}
