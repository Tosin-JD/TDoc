package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.DocumentIdentity
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.StableNodeId

object RichDocumentEditingTestSupport {
    fun position(
        blockId: String,
        utf16Offset: Int
    ): DocumentPosition =
        DocumentPosition(
            blockId = StableNodeId(blockId),
            utf16Offset = utf16Offset
        )
}
