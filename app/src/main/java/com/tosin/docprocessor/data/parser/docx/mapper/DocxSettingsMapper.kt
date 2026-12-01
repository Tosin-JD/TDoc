package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.data.parser.docx.opc.OpcPackage
import com.tosin.docprocessor.domain.document.model.DocumentSettings
import com.tosin.docprocessor.domain.document.model.Units
import org.w3c.dom.Document

/** Maps `word/settings.xml` into [DocumentSettings]. */
internal class DocxSettingsMapper(private val opc: OpcPackage) {

    /**
     * Resolves the settings part through the relationship graph, falling back
     * to the conventional path when present without a relationship.
     */
    fun settingsDocument(mainPart: String, diagnostics: com.tosin.docprocessor.data.parser.common.DiagnosticsCollector): Document? {
        val path = partByTypeOrDefault(mainPart, "settings", "word/settings.xml", diagnostics)
        return opc.document(path)
    }

    /** Parses document-level settings from `w:settings`. */
    fun parseSettings(document: Document?): DocumentSettings {
        val root = document?.documentElement ?: return DocumentSettings()
        val protection = root.wFirst("documentProtection")
        val trackChanges = root.wFirst("trackChanges") != null
        val evenOdd = root.wFirst("evenAndOddHeaders") != null
        val defaultTab = Units.twipsToPoints(root.wFirst("defaultTabStop")?.wAttr("val")?.toIntOrNull())
        val view = linkedMapOf<String, String>()
        root.wFirst("view")?.wAttr("val")?.let { view["view"] = it }
        root.wFirst("zoom")?.wAttr("percent")?.let { view["zoomPercent"] = it }
        // WF-R4: w:writeProtection w:recommended="1" is the read-only recommendation.
        val writeProtection = root.wFirst("writeProtection")
        val readOnlyRecommended = writeProtection?.wAttr("recommended")
            ?.let { it == "1" || it == "true" } == true
        return DocumentSettings(
            isProtected = protection?.wAttr("enforcement")?.let { it == "1" || it == "true" } == true ||
                (protection != null && protection.wAttr("enforcement") == null),
            protectionMode = protection?.wAttr("edit"),
            trackChanges = trackChanges,
            doNotTrackMoves = root.wFirst("doNotTrackMoves") != null,
            doNotTrackFormatting = root.wFirst("doNotTrackFormatting") != null,
            evenAndOddHeaders = evenOdd,
            defaultTabStopPoints = defaultTab,
            view = view,
            readOnlyRecommended = readOnlyRecommended
        )
    }

    /**
     * Resolves an ancillary part through the OPC relationship graph, falling
     * back to the conventional part name only when the part exists without a
     * relationship (with a warning so the anomaly is visible).
     */
    fun partByTypeOrDefault(
        mainPart: String,
        typeSuffix: String,
        fallback: String,
        diagnostics: com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
    ): String {
        opc.partByRelationshipType(mainPart, typeSuffix)?.let { return it }
        if (opc.part(fallback) != null) {
            diagnostics.warning(
                "package",
                "Part $fallback has no relationship of type */$typeSuffix; using the default path",
                fallback
            )
        }
        return fallback
    }
}
