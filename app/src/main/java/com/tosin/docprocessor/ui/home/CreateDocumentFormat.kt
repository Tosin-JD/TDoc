package com.tosin.docprocessor.ui.home

import com.tosin.docprocessor.domain.model.MimeTypes

/**
 * Formats offered by the Home create flow. Each entry maps to a
 * `CreateDocument` launcher MIME type and the suggested file name shown in
 * the system save dialog. WF-A12's template gallery will extend this sheet
 * with template-backed entries.
 */
enum class CreateDocumentFormat(
    val mimeType: String,
    val suggestedName: String,
    val label: String,
    val description: String
) {
    DOCX(
        mimeType = MimeTypes.DOCX,
        suggestedName = "Untitled.docx",
        label = "Word document (.docx)",
        description = "Microsoft Word format"
    ),
    ODT(
        mimeType = MimeTypes.ODT,
        suggestedName = "Untitled.odt",
        label = "OpenDocument text (.odt)",
        description = "OpenDocument format"
    )
}
