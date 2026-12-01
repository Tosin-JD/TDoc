package com.tosin.docprocessor.domain.model

/**
 * Resolved document format for an opened file, independent of the MIME type or
 * file name reported by the storage provider.
 */
enum class DocumentFormat {
    DOCX,
    ODT,

    /** Word 97-2003 binary document (OLE2/CFB container). Import-only. */
    DOC,

    /** An ODF package that is not a text document (e.g. spreadsheet, presentation). */
    ODF_OTHER,

    /** Portable Document Format. Import renders pages to images; read-only. */
    PDF,

    /** Rich Text Format. Text-based markup; parsed and writable in place. */
    RTF,

    /** HyperText Markup Language. Text-based markup; parsed and writable in place. */
    HTML,

    /**
     * Plain text (`.txt`, `.md`, `.log`, `.csv`, and other text MIME payloads).
     * Not a container format: resolution trusts MIME/extension claims and the
     * decoder rejects binary-looking content.
     */
    TXT,
    UNSUPPORTED
}
