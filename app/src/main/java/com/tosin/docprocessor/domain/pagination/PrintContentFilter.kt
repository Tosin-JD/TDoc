package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement

/** Selects the body stream and header/footer stories for a print run. */
internal class PrintContentFilter {

    fun headersOf(data: DocumentData): List<DocumentElement.HeaderFooter> =
        data.content.filterIsInstance<DocumentElement.HeaderFooter>()
            .filter { it.content.kind == HeaderFooterKind.HEADER }

    fun footersOf(data: DocumentData): List<DocumentElement.HeaderFooter> =
        data.content.filterIsInstance<DocumentElement.HeaderFooter>()
            .filter { it.content.kind == HeaderFooterKind.FOOTER }

    fun bodyOf(
        data: DocumentData,
        startIndex: Int,
        includeComments: Boolean = false
    ): List<DocumentElement> =
        data.elements.drop(startIndex).filterNot {
            it is DocumentElement.HeaderFooter ||
                    (!includeComments && it is DocumentElement.Comment) ||
                    it is DocumentElement.Bookmark ||
                    it is DocumentElement.Field ||
                    it is DocumentElement.Metadata
        }
}
