package com.tosin.docprocessor.domain.document

/**
 * Pure validation rules for SAF document rename (WF-A21). Kept Android-free so
 * JVM unit tests can exercise every rule without a provider.
 */
object RenameDocumentPolicy {

    const val MAX_NAME_LENGTH = 255

    /** Characters forbidden by common document providers (Windows-style rules). */
    private val ILLEGAL_CHARACTERS = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    /** DOS device names rejected by Windows-backed providers. */
    private val RESERVED_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )

    fun validateFileName(rawName: String): RenameResult {
        val name = rawName.trim()
        if (name.isEmpty()) {
            return RenameResult.Error("Name cannot be empty.")
        }
        if (name.length > MAX_NAME_LENGTH) {
            return RenameResult.Error("Name is too long (max $MAX_NAME_LENGTH characters).")
        }
        val illegal = name.firstOrNull { it in ILLEGAL_CHARACTERS }
        if (illegal != null) {
            return RenameResult.Error("Name cannot contain \"$illegal\".")
        }
        if (name.startsWith(".") || name.endsWith(".")) {
            // Providers commonly refuse names with leading/trailing dots.
            return RenameResult.Error("Name cannot start or end with a dot.")
        }
        val baseName = name.substringBeforeLast('.', name).uppercase()
        if (baseName in RESERVED_NAMES) {
            return RenameResult.Error("\"$baseName\" is a reserved name.")
        }
        return RenameResult.Success(name)
    }

    /**
     * True when [newName] dropped the extension of [oldName]. Callers may warn
     * but still allow the rename — providers decide whether the type survives.
     */
    fun losesExtension(oldName: String, newName: String): Boolean {
        val oldExt = oldName.substringAfterLast('.', "").lowercase()
        if (oldExt.isEmpty()) return false
        val newExt = newName.substringAfterLast('.', "").lowercase()
        return newExt != oldExt
    }
}

sealed interface RenameResult {
    data class Success(val name: String) : RenameResult
    data class Error(val message: String) : RenameResult
}
