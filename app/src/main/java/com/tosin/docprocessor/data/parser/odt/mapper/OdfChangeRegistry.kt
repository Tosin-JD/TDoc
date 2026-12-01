package com.tosin.docprocessor.data.parser.odt.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.elementsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.domain.document.model.RevisionKind
import org.w3c.dom.Element

/** Metadata for one canonical ODF `text:changed-region` (WF-M2). */
data class OdfChangeDefinition(
    val id: String,
    val kind: RevisionKind,
    val author: String? = null,
    val date: String? = null,
    /** `dc:description` carries the pre-change value for format changes. */
    val oldValue: String? = null
)

/**
 * Index of `text:changed-region` definitions keyed by `text:id`, built from
 * `text:tracked-changes` before body parsing so inline `text:change-start`/
 * `text:change-end`/`text:change` markers can resolve kind, author and date.
 */
class OdfChangeRegistry private constructor(
    private val definitions: Map<String, OdfChangeDefinition>
) {
    operator fun get(id: String?): OdfChangeDefinition? = id?.let(definitions::get)

    companion object {
        private val EMPTY = OdfChangeRegistry(emptyMap())

        fun empty(): OdfChangeRegistry = EMPTY

        fun build(root: Element): OdfChangeRegistry {
            val definitions = linkedMapOf<String, OdfChangeDefinition>()
            root.descendantsNs(Ns.TEXT, "tracked-changes").forEach { tracked ->
                tracked.elementsNs(Ns.TEXT, "changed-region").forEach { region ->
                    val id = region.attrNs(Ns.TEXT, "id")?.takeIf { it.isNotBlank() }
                        ?: return@forEach
                    val change = region.elementsNs(Ns.TEXT, "insertion")
                        .firstOrNull()
                        ?: region.elementsNs(Ns.TEXT, "deletion").firstOrNull()
                        ?: region.elementsNs(Ns.TEXT, "format-change").firstOrNull()
                        ?: return@forEach
                    val info = change.firstNs(Ns.OFFICE, "change-info")
                        ?: region.firstNs(Ns.OFFICE, "change-info")
                    definitions[id] = OdfChangeDefinition(
                        id = id,
                        kind = when {
                            change.matchesNs(Ns.TEXT, "deletion") -> RevisionKind.DELETION
                            change.matchesNs(Ns.TEXT, "format-change") -> RevisionKind.FORMAT_CHANGE
                            else -> RevisionKind.INSERTION
                        },
                        author = info?.firstNs(Ns.DC, "creator")?.textContent?.trim()?.ifEmpty { null },
                        date = info?.firstNs(Ns.DC, "date")?.textContent?.trim()?.ifEmpty { null },
                        oldValue = info?.firstNs(Ns.DC, "description")?.textContent?.trim()?.ifEmpty { null }
                    )
                }
            }
            return if (definitions.isEmpty()) EMPTY else OdfChangeRegistry(definitions)
        }
    }
}
