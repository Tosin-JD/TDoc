package com.tosin.docprocessor.domain.export

import com.tosin.docprocessor.domain.document.DocumentOutputTarget

/**
 * Export format capability policy (WF-S7 Phase A).
 *
 * Single source of truth for which document formats the app can actually
 * produce. Every [DocumentOutputTarget] is [Availability.SUPPORTED]; formats
 * that are named on the roadmap but have no writer are listed as
 * [Availability.UNAVAILABLE] with a user-presentable [FormatCapability.reason]
 * so UI and diagnostics can report them honestly instead of failing
 * ambiguously or silently ignoring them.
 *
 * PDF is intentionally absent from the unavailable list: it is supported, but
 * only through the dedicated "Export as PDF" action (it renders pages, it is
 * not a `DocumentOutputTarget`/Save-As target). Formal PDF/A and tagged PDF
 * remain unavailable — `android.graphics.pdf.PdfDocument` exposes neither XMP
 * metadata/OutputIntent nor structure tags (WF-S12).
 */
object ExportFormatCapabilityPolicy {

    enum class Availability { SUPPORTED, UNAVAILABLE }

    data class FormatCapability(
        /** Stable identifier used by UI keys and diagnostics. */
        val id: String,
        val label: String,
        val availability: Availability,
        /** Human-readable explanation; always non-empty for UNAVAILABLE entries. */
        val reason: String,
        /** Writable target when [availability] is SUPPORTED, else null. */
        val target: DocumentOutputTarget? = null,
        /** File extensions and MIME types that resolve to this format. */
        val aliases: Set<String> = emptySet()
    )

    /** Formats the app can write today, one per [DocumentOutputTarget]. */
    val supported: List<FormatCapability> = DocumentOutputTarget.entries.map { target ->
        FormatCapability(
            id = target.name.lowercase(),
            label = target.label,
            availability = Availability.SUPPORTED,
            reason = "",
            target = target,
            aliases = setOf(target.extension, target.mimeType.lowercase())
        )
    }

    /**
     * Formats named by the roadmap (or commonly requested) that have no
     * writer. Shown disabled in format sheets and used to explain rejections.
     */
    val unavailable: List<FormatCapability> = listOf(
        FormatCapability(
            id = "xps",
            label = "XPS document (.xps)",
            availability = Availability.UNAVAILABLE,
            reason = "XPS export is not implemented. It requires a custom " +
                    "OPC fixed-document writer; see TODOS7.",
            aliases = setOf(
                "xps", "oxps",
                "application/oxps",
                "application/vnd.ms-xpsdocument"
            )
        ),
        FormatCapability(
            id = "epub",
            label = "EPUB ebook (.epub)",
            availability = Availability.UNAVAILABLE,
            reason = "EPUB export is planned as a separate follow-up " +
                    "(TODOS17); no writer exists yet.",
            aliases = setOf("epub", "application/epub+zip")
        ),
        FormatCapability(
            id = "markdown",
            label = "Markdown (.md)",
            availability = Availability.UNAVAILABLE,
            reason = "Markdown export is planned as a follow-up (TODOS16); " +
                    "current text export produces plain text only.",
            // No aliases: ".md"/".markdown" intentionally resolve to the plain
            // text writer today; only the capability id marks it unavailable.
            aliases = emptySet()
        ),
        FormatCapability(
            id = "pdfa",
            label = "PDF/A archival (.pdf)",
            availability = Availability.UNAVAILABLE,
            reason = "Formal PDF/A conformance is not supported by " +
                    "android.graphics.pdf.PdfDocument; only best-effort " +
                    "archival-friendly output is available.",
            aliases = setOf("pdfa", "pdf/a")
        ),
        FormatCapability(
            id = "tagged-pdf",
            label = "Tagged PDF (.pdf)",
            availability = Availability.UNAVAILABLE,
            reason = "Accessibility tagging is not supported by " +
                    "android.graphics.pdf.PdfDocument.",
            aliases = setOf("tagged-pdf", "tagged_pdf")
        )
    )

    fun all(): List<FormatCapability> = supported + unavailable

    fun capability(id: String): FormatCapability? =
        all().firstOrNull { it.id.equals(id, ignoreCase = true) }

    /**
     * Returns the [FormatCapability.reason] when [token] (a file extension or
     * MIME type) names a known unavailable format; null when the token is
     * supported or unknown. Matching is alias-based only — never the
     * capability id — so tokens that double as supported extensions (e.g.
     * ".markdown" → plain text) keep working. Used by output resolution to
     * fail with an actionable message instead of a generic one.
     */
    fun unavailableReason(token: String): String? {
        val normalized = token.substringBefore(';').trim().lowercase()
        if (normalized.isEmpty()) return null
        val bare = normalized.removePrefix(".")
        return unavailable.firstOrNull { capability ->
            bare in capability.aliases || normalized in capability.aliases
        }?.reason
    }
}
