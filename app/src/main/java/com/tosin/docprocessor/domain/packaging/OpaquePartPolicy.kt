package com.tosin.docprocessor.domain.packaging

import com.tosin.docprocessor.domain.document.model.OpaquePackagePart

/**
 * Decides whether an unrecognized package part may be preserved verbatim on
 * save (WF-A29). The policy is deliberately conservative: anything that can
 * carry executable content is excluded, everything else is preserved so
 * round trips do not silently lose data.
 */
object OpaquePartPolicy {

    sealed interface Decision {
        data object Preserve : Decision
        data class Exclude(val reason: String) : Decision
    }

    /** Path fragments (lowercased, '/'-separated) that mark active content. */
    private val deniedPathFragments = listOf(
        "vbaproject.bin",
        "vbadata.xml",
        "activex",
        "oleobject",
        "macrosheet",
        "embeddings/oleobject",
        "customui",
        "vnd.sun.star.script"
    )

    /** MIME fragments that mark active or executable content. */
    private val deniedMimeFragments = listOf(
        "macroenabled",
        "vbaProject",
        "activex",
        "oleobject",
        "script"
    )

    /** Directory names whose contents are always treated as active content. */
    private val deniedDirectoryNames = setOf("scripts")

    /** File extensions that mark active content (.xba Basic scripts, .xcu/.xla ODF dialogs). */
    private val deniedExtensions = setOf("xba", "xcu", "xla")

    fun decide(part: OpaquePackagePart): Decision {
        val path = part.path.lowercase().replace('\\', '/')
        val mime = part.mimeType?.lowercase().orEmpty()
        val segments = path.split('/')

        if (deniedPathFragments.any { path.contains(it) } ||
            segments.any { it in deniedDirectoryNames } ||
            path.substringAfterLast('.', "").lowercase() in deniedExtensions
        ) {
            return Decision.Exclude("Active content part is never preserved: ${part.path}")
        }
        if (deniedMimeFragments.any { mime.contains(it) }) {
            return Decision.Exclude("Executable MIME type is never preserved: ${part.mimeType}")
        }
        if (path.endsWith(".bin") && mime == "application/vnd.ms-office.oleObject".lowercase()) {
            return Decision.Exclude("OLE object part is never preserved: ${part.path}")
        }
        return Decision.Preserve
    }

    fun isSafeToPreserve(part: OpaquePackagePart): Boolean = decide(part) is Decision.Preserve
}
