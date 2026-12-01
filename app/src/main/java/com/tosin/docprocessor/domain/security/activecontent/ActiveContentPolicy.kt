package com.tosin.docprocessor.domain.security.activecontent

import com.tosin.docprocessor.domain.document.model.OpaquePackagePart

/**
 * Active-content detection and open/save policy (WF-R9/WF-R10).
 *
 * The app never executes macros or active content. This policy classifies
 * package parts and format variants into findings, decides what happens at
 * open time (WF-R10 gate) and reports what will be stripped on save.
 * Pure Kotlin — no Android types.
 */

enum class ActiveContentType {
    VBA_MACRO,
    MACRO_ENABLED_VARIANT,
    ODF_SCRIPT,
    ACTIVEX_OLE,
    EXTERNAL_ACTIVE_RELATION,
    UNKNOWN_ACTIVE
}

enum class ActiveContentSeverity { INFO, WARNING, BLOCK }

data class ActiveContentFinding(
    val type: ActiveContentType,
    val location: String,
    val severity: ActiveContentSeverity,
    val message: String
)

/** Result of assessing a document/package for active content. */
data class ActiveContentAssessment(
    val findings: List<ActiveContentFinding> = emptyList(),
    /** True when the source format itself is macro-enabled (.docm/.dotm etc.). */
    val macroEnabledSource: Boolean = false,
    /** Parts that will be excluded on save. */
    val willStripOnSave: List<String> = emptyList(),
    /** User-facing warnings to surface at open/save. */
    val warnings: List<String> = emptyList()
) {
    val hasFindings: Boolean get() = findings.isNotEmpty()
    val hasExecutableContent: Boolean get() = findings.any { it.severity != ActiveContentSeverity.INFO }
}

object ActiveContentPolicy {

    /** MIME fragments marking macro-enabled OOXML variants. */
    private val macroMimeFragments = listOf("macroenabled", "macro-enabled")

    /** Path fragments marking active/executable package parts. */
    private val deniedPathFragments = listOf(
        "vbaproject.bin", "vbadata.xml", "activex", "oleobject",
        "macrosheet", "embeddings/oleobject", "customui",
        "vnd.sun.star.script", "scripts/"
    )

    private val deniedMimeFragments = listOf(
        "macroenabled", "vbaproject", "activex", "oleobject", "script"
    )

    private val deniedExtensions = setOf("xba", "xcu", "xla", "bin")

    /** Classify a single package part. */
    fun classifyPart(part: OpaquePackagePart): ActiveContentFinding? {
        val path = part.path.lowercase().replace('\\', '/')
        val mime = part.mimeType?.lowercase().orEmpty()
        val type = when {
            path.contains("vbaproject") || mime.contains("vbaproject") -> ActiveContentType.VBA_MACRO
            path.contains("activex") || mime.contains("activex") -> ActiveContentType.ACTIVEX_OLE
            path.contains("oleobject") || mime.contains("oleobject") -> ActiveContentType.ACTIVEX_OLE
            path.contains("script") || mime.contains("script") -> ActiveContentType.ODF_SCRIPT
            path.endsWith(".bin") && mime.contains("ole") -> ActiveContentType.ACTIVEX_OLE
            else -> return null
        }
        return ActiveContentFinding(
            type = type,
            location = part.path,
            severity = ActiveContentSeverity.WARNING,
            message = "Active content part detected: ${part.path} (will not be executed or preserved)"
        )
    }

    /** Assess preserved/opaque parts plus the source MIME for macro variants. */
    fun assess(
        parts: List<OpaquePackagePart>,
        sourceMimeType: String?,
        sourceFormatName: String? = null
    ): ActiveContentAssessment {
        val findings = mutableListOf<ActiveContentFinding>()
        val stripped = mutableListOf<String>()
        val mime = sourceMimeType?.lowercase().orEmpty()
        val macroEnabled = macroMimeFragments.any { mime.contains(it) } ||
                sourceFormatName?.lowercase()?.contains("macro") == true
        if (macroEnabled) {
            findings += ActiveContentFinding(
                type = ActiveContentType.MACRO_ENABLED_VARIANT,
                location = sourceMimeType ?: sourceFormatName ?: "document",
                severity = ActiveContentSeverity.WARNING,
                message = "Macro-enabled document: macros are not supported and will be removed on save."
            )
        }
        for (part in parts) {
            classifyPart(part)?.let { finding ->
                findings += finding
                stripped += part.path
            }
        }
        val warnings = findings.map { it.message }
        return ActiveContentAssessment(
            findings = findings,
            macroEnabledSource = macroEnabled,
            willStripOnSave = stripped,
            warnings = warnings
        )
    }
}

/**
 * Open-time gate decision for macro-enabled documents (WF-R10). The policy
 * never offers "enable macros" — the app cannot execute them.
 */
enum class MacroOpenDecision {
    /** Open normally (no macro content detected). */
    ALLOW_EDIT,

    /** Require user confirmation; open editable without macros. */
    REQUIRE_CONFIRMATION,

    /** Open read-only (user chose or policy default for risky sources). */
    ALLOW_READ_ONLY,

    /** Refuse to open. */
    BLOCK
}

data class MacroOpenResult(
    val decision: MacroOpenDecision,
    val reason: String,
    /** User-facing dialog copy seeds. */
    val title: String,
    val message: String
)

object MacroOpenPolicy {

    /**
     * Decides how to handle opening a document given its active-content
     * assessment. Default is safe: require confirmation and prefer opening
     * content-only (macros stripped) or read-only.
     */
    fun decide(
        assessment: ActiveContentAssessment,
        isEncrypted: Boolean = false
    ): MacroOpenResult {
        if (isEncrypted) {
            return MacroOpenResult(
                MacroOpenDecision.BLOCK, "encrypted",
                "Encrypted document",
                "This document is password-protected and cannot be opened."
            )
        }
        if (!assessment.hasFindings) {
            return MacroOpenResult(MacroOpenDecision.ALLOW_EDIT, "clean", "", "")
        }
        val hasVba = assessment.findings.any { it.type == ActiveContentType.VBA_MACRO }
        val hasMacroVariant = assessment.macroEnabledSource
        if (hasVba || hasMacroVariant) {
            return MacroOpenResult(
                MacroOpenDecision.REQUIRE_CONFIRMATION, "macro-enabled",
                "Macro-enabled document",
                "This document contains macros, which TDoc cannot run. " +
                        "Macros will be removed when you save. Open without macros?"
            )
        }
        return MacroOpenResult(
            MacroOpenDecision.REQUIRE_CONFIRMATION, "active-content",
            "Active content detected",
            "This document contains active content (scripts/embeddings) that TDoc does not support. " +
                    "It will be removed on save. Continue?"
        )
    }
}
