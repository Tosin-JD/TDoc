package com.tosin.docprocessor.domain.browser

/** File-type filter chips shown above the browser list (WF-A20). */
enum class DocumentBrowserFilter(val label: String) {
    ALL("All"),
    DOCUMENTS("Documents"),
    PDF("PDF"),
    TEXT("Text"),
    OTHER("Other");

    companion object {
        /** Broad category of a file for filtering; directories are never filtered. */
        fun categoryOf(mimeType: String?, fileName: String): DocumentBrowserFilter {
            val mime = mimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when {
                mime == "application/pdf" || ext == "pdf" -> PDF
                mime.startsWith("text/") ||
                    mime == "application/json" ||
                    ext in TEXT_EXTENSIONS -> TEXT
                mime in OFFICE_MIMES || ext in OFFICE_EXTENSIONS -> DOCUMENTS
                else -> OTHER
            }
        }

        private val OFFICE_MIMES = setOf(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.template",
            "application/vnd.ms-word.document.macroenabled.12",
            "application/vnd.ms-word.template.macroenabled.12",
            "application/vnd.oasis.opendocument.text",
            "application/msword"
        )
        private val OFFICE_EXTENSIONS = setOf("docx", "docm", "dotx", "dotm", "odt", "doc")
        private val TEXT_EXTENSIONS = setOf("txt", "md", "markdown", "log", "csv", "rtf", "html", "htm")
    }
}
