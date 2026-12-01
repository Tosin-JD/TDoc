package com.tosin.docprocessor.data.parser.pdf

/**
 * Thrown when a `.pdf` file cannot be rendered: corrupt/truncated content,
 * unsupported PDF features, or a file that only looks like a PDF by name.
 * Password-protected files surface as
 * [com.tosin.docprocessor.data.parser.exception.EncryptedDocumentException]
 * instead so callers can show a dedicated message.
 */
class PdfParseException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)
