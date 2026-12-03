package com.tosin.docprocessor.domain.layout

class LayoutRevisionCacheImpl : LayoutRevisionCache {
    private var currentRevision: LayoutRevision? = null
    private var dirtyBlocks = mutableSetOf<String>()

    override fun revision(): LayoutRevision? = currentRevision

    fun setRevision(revision: LayoutRevision) {
        if (currentRevision?.documentRevision == revision.documentRevision &&
            currentRevision?.widthKey == revision.widthKey &&
            currentRevision?.fontScaleKey == revision.fontScaleKey
        ) return
        currentRevision = revision
        dirtyBlocks.clear()
    }

    override fun invalidate(blockIds: Set<String>) {
        dirtyBlocks.addAll(blockIds)
    }

    fun isDirty(blockId: String): Boolean = blockId in dirtyBlocks

    override fun clear() {
        currentRevision = null
        dirtyBlocks.clear()
    }
}
