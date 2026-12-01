package com.tosin.docprocessor.data.parser.exception

/**
 * Thrown when an office package is encrypted/password-protected. Kept distinct
 * from generic parse failures so callers can show a dedicated message and later
 * wire an unlock flow.
 */
class EncryptedDocumentException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)
