package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.BlockNode

/**
 * Breaks the body ↔ inline/table/page dependency cycle.
 *
 * [emit] applies the full list-aware flow grouping; [emitBlocks] serialises each
 * block directly, which is what header/footer stories and text boxes require.
 */
internal interface OdtFlowEmitter {
    fun emit(blocks: List<BlockNode>, imagePaths: Map<String, String>, plan: OdtListPlan): String
    fun emitBlocks(blocks: List<BlockNode>, imagePaths: Map<String, String>, plan: OdtListPlan): String
}
