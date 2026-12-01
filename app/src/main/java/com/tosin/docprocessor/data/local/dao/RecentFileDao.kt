package com.tosin.docprocessor.data.local.dao

import com.tosin.docprocessor.data.local.entities.RecentFile
import kotlinx.coroutines.flow.Flow

interface RecentFileDao {
    fun getRecentFiles(): Flow<List<RecentFile>>

    suspend fun insertFile(file: RecentFile)

    /**
     * Replaces the entry identified by [oldUri] with [file] in one step
     * (WF-A21 rename / WF-A23 move). [file]'s `lastAccessed` is preserved as
     * given so the recents ordering does not jump. No-op when [oldUri] is
     * absent — behaves like [insertFile] then.
     */
    suspend fun updateFile(oldUri: String, file: RecentFile)

    suspend fun deleteFile(uri: String)

    suspend fun pruneOldFiles(): Int
}
