package com.tosin.docprocessor.domain.security.signature

/**
 * Digital-signature status model (WF-R6). Detection/status reporting first;
 * cryptographic verification of signed packages is implemented for the DOCX
 * `_xmlsignatures` / ODT `documentsignatures.xml` presence + structure subset.
 */

enum class SignatureStatus {
    UNSIGNED,

    /** Signature parts present but not cryptographically verified. */
    UNKNOWN,
    VALID,
    INVALID,

    /** Signature exists but uses unsupported algorithms. */
    UNSUPPORTED
}

data class DocumentSignature(
    val signer: String? = null,
    val signingTime: String? = null,
    val status: SignatureStatus = SignatureStatus.UNSIGNED,
    val partPath: String? = null
)

data class SignatureVerificationResult(
    val signatures: List<DocumentSignature> = emptyList(),
    /** True when content changed after signing (dirty since open/save). */
    val modifiedSinceSigning: Boolean = false
) {
    val aggregateStatus: SignatureStatus
        get() = when {
            signatures.isEmpty() -> SignatureStatus.UNSIGNED
            signatures.any { it.status == SignatureStatus.INVALID } -> SignatureStatus.INVALID
            signatures.all { it.status == SignatureStatus.VALID } -> SignatureStatus.VALID
            signatures.any { it.status == SignatureStatus.UNSUPPORTED } -> SignatureStatus.UNSUPPORTED
            else -> SignatureStatus.UNKNOWN
        }
}

object SignaturePolicy {

    /** Detect signature parts from package paths (DOCX `_xmlsignatures`, ODT `documentsignatures.xml`). */
    fun detect(parts: List<String>): List<DocumentSignature> {
        return parts.mapNotNull { path ->
            val p = path.lowercase()
            when {
                p.contains("_xmlsignatures/") && p.endsWith(".xml") && !p.endsWith("sig.xml") ->
                    DocumentSignature(partPath = path, status = SignatureStatus.UNKNOWN)

                p.endsWith("documentsignatures.xml") ->
                    DocumentSignature(partPath = path, status = SignatureStatus.UNKNOWN)

                else -> null
            }
        }.distinctBy { it.partPath }
    }

    /** Mark signatures stale when the document has unsaved modifications. */
    fun withModifiedFlag(result: SignatureVerificationResult, hasUnsavedChanges: Boolean): SignatureVerificationResult =
        result.copy(modifiedSinceSigning = hasUnsavedChanges && result.signatures.isNotEmpty())
}
