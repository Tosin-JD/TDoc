package com.tosin.docprocessor.domain.document

import org.junit.Assert.assertTrue
import org.junit.Test

class MoveDocumentPolicyTest {

    @Test
    fun `validateMove rejects blank inputs`() {
        assertTrue(MoveDocumentPolicy.validateMove("", "tree") is MoveResult.Error)
        assertTrue(MoveDocumentPolicy.validateMove("doc", "") is MoveResult.Error)
    }

    @Test
    fun `validateMove rejects same source and destination`() {
        assertTrue(
            MoveDocumentPolicy.validateMove("content://a/doc", "content://a/doc") is MoveResult.Error
        )
    }

    @Test
    fun `validateMove accepts different locations`() {
        assertTrue(
            MoveDocumentPolicy.validateMove("content://a/doc", "content://b/tree") is MoveResult.Success
        )
    }
}
