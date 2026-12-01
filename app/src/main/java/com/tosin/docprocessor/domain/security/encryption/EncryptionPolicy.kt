package com.tosin.docprocessor.domain.security.encryption

/**
 * Encryption-on-save capability policy (WF-R1). Ephemeral per-save request —
 * never persisted in the document model.
 */

enum class EncryptionTargetFormat { DOCX, ODT, RTF, HTML, TXT, PDF, UNKNOWN }

sealed interface EncryptionSupport {
    data object Supported : EncryptionSupport
    data class Unsupported(val reason: String) : EncryptionSupport
}

object EncryptionSupportPolicy {

    /** Password-strength floor: non-empty, at least 4 chars. */
    fun validatePassword(password: CharArray): String? = when {
        password.isEmpty() -> "Password must not be empty"
        password.size < 4 -> "Password must be at least 4 characters"
        else -> null
    }

    fun support(target: EncryptionTargetFormat): EncryptionSupport = when (target) {
        EncryptionTargetFormat.DOCX -> EncryptionSupport.Supported
        // ODT/RTF/HTML/TXT/PDF have no implemented open-password writer.
        else -> EncryptionSupport.Unsupported(
            "Password protection is only supported for DOCX output in this version"
        )
    }
}

data class DocumentEncryptionRequest(
    val password: CharArray,
    val target: EncryptionTargetFormat
) {
    fun clear() {
        password.fill(' ')
    }
}
