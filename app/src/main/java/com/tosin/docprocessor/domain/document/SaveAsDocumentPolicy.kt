package com.tosin.docprocessor.domain.document

/**
 * Pure rules for Save As (WF-A26): suggested names and format/extension
 * consistency checks before a `CreateDocument` URI is committed.
 */
object SaveAsDocumentPolicy {

    /**
     * Suggested file name for the target format. The current extension is
     * replaced when it does not already match the target.
     */
    fun suggestSaveAsName(currentFileName: String, target: DocumentOutputTarget): String {
        val base = currentFileName.substringBeforeLast('.', currentFileName).ifBlank { "Untitled" }
        val currentExt = currentFileName.substringAfterLast('.', "").lowercase()
        return if (currentExt == target.extension) {
            currentFileName
        } else {
            "$base.${target.extension}"
        }
    }

    /**
     * Checks that [fileName]'s extension agrees with [target]. Returns an
     * error message when they conflict — a mismatched package would produce an
     * invalid file (e.g. DOCX bytes named `.odt`).
     */
    fun validateTarget(fileName: String, target: DocumentOutputTarget): SaveAsResult {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        if (extension.isEmpty()) {
            return SaveAsResult.Error("File name must include an extension.")
        }
        val expected = when (target) {
            DocumentOutputTarget.DOCX -> setOf("docx", "docm", "dotx", "dotm")
            DocumentOutputTarget.ODT -> setOf("odt")
            DocumentOutputTarget.RTF -> setOf("rtf")
            DocumentOutputTarget.HTML -> setOf("html", "htm")
            DocumentOutputTarget.TXT -> setOf("txt", "md", "markdown", "log", "csv")
        }
        if (extension !in expected) {
            return SaveAsResult.Error(
                "\"$fileName\" does not match the selected ${target.label} format."
            )
        }
        return SaveAsResult.Success
    }
}

sealed interface SaveAsResult {
    data object Success : SaveAsResult
    data class Error(val message: String) : SaveAsResult
}
