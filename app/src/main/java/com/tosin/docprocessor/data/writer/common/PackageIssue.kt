package com.tosin.docprocessor.data.writer.common

/**
 * A non-fatal or fatal problem found while assembling or validating an output
 * package (WF-A27/A28/A29). Writers surface these as diagnostics; critical
 * issues abort the write.
 */
data class PackageIssue(
    val severity: Severity,
    val code: String,
    val message: String
) {
    enum class Severity { WARNING, ERROR }

    companion object {
        fun warning(code: String, message: String) =
            PackageIssue(Severity.WARNING, code, message)

        fun error(code: String, message: String) =
            PackageIssue(Severity.ERROR, code, message)
    }
}

/** Result of assembling a package: the ZIP entries plus write-time diagnostics. */
data class PackageBuildResult(
    val entries: List<PackageEntry>,
    val diagnostics: List<PackageIssue> = emptyList()
)
