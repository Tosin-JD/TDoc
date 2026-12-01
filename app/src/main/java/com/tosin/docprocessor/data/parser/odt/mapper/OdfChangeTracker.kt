package com.tosin.docprocessor.data.parser.odt.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.RevisionDetails
import com.tosin.docprocessor.domain.document.model.RevisionKind
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * Tracks `text:change-start`/`text:change-end` spans while walking inline
 * children. Text produced inside an open span becomes children of one
 * [InlineNode.Revision]; unclosed spans are flushed with a diagnostic.
 */
internal class OdfChangeTracker(private val context: OdfMapContext) {

    private data class OpenChange(
        val id: String?,
        val nodes: MutableList<InlineNode>,
        val definition: OdfChangeDefinition?
    )

    /** Walks [container], delegating ordinary elements back to [parseElement]. */
    fun parse(
        container: Element,
        style: TextStyle,
        parseElement: (Element, TextStyle) -> List<InlineNode>
    ): List<InlineNode> {
        val output = mutableListOf<InlineNode>()
        val changes = mutableListOf<OpenChange>()
        val children = container.childNodes
        for (index in 0 until children.length) {
            when (val node = children.item(index)) {
                is org.w3c.dom.Text -> if (node.nodeValue.isNotEmpty()) {
                    val text = InlineNode.Text(node.nodeValue, style, SourceAnchor(context.part, "text()"))
                    appendChanged(changes, output, text)
                }

                is Element -> when {
                    node.matchesNs(Ns.TEXT, "change-start") -> {
                        changes += OpenChange(changeId(node), mutableListOf(), resolveChange(node))
                    }

                    node.matchesNs(Ns.TEXT, "change-end") -> {
                        val id = changeId(node)
                        val matchedIndex = changes.indexOfLast { id == null || it.id == id }
                        if (matchedIndex < 0) {
                            context.diagnostics.warning(
                                "text:change-end", "change-end without matching change-start"
                            )
                        } else {
                            while (changes.lastIndex > matchedIndex) {
                                val unclosed = changes.removeAt(changes.lastIndex)
                                context.diagnostics.warning(
                                    "text:change-start", "change-start without matching change-end"
                                )
                                appendChanged(
                                    changes,
                                    output,
                                    revisionNode(unclosed.id, unclosed.nodes, unclosed.definition)
                                )
                            }
                            val matched = changes.removeAt(changes.lastIndex)
                            if (matched.nodes.isNotEmpty()) {
                                appendChanged(
                                    changes,
                                    output,
                                    revisionNode(matched.id, matched.nodes, matched.definition)
                                )
                            }
                        }
                    }

                    else -> {
                        val parsed = parseElement(node, style)
                        parsed.forEach { appendChanged(changes, output, it) }
                    }
                }

                else -> if (node.nodeType == Node.CDATA_SECTION_NODE && !node.nodeValue.isNullOrEmpty()) {
                    val text = InlineNode.Text(node.nodeValue.orEmpty(), style, SourceAnchor(context.part, "text()"))
                    appendChanged(changes, output, text)
                }
            }
        }
        while (changes.isNotEmpty()) {
            val unclosed = changes.removeAt(changes.lastIndex)
            if (unclosed.nodes.isNotEmpty()) {
                context.diagnostics.warning(
                    "text:change-start", "change-start without matching change-end"
                )
                appendChanged(
                    changes,
                    output,
                    revisionNode(unclosed.id, unclosed.nodes, unclosed.definition)
                )
            }
        }
        return output
    }

    /** Reads either spelling of the marker id (`text:change-id` or `text:id`). */
    internal fun changeId(element: Element): String? =
        element.attrNs(Ns.TEXT, "change-id") ?: element.attrNs(Ns.TEXT, "id")

    /** Resolves a marker's id against the tracked-changes registry. */
    internal fun resolveChange(element: Element): OdfChangeDefinition? {
        val id = changeId(element) ?: return null
        val definition = context.changes[id]
        if (definition == null) {
            context.diagnostics.warning(
                "text:change", "change id '$id' has no tracked-changes definition; treated as insertion"
            )
        }
        return definition
    }

    /** Builds a revision node from registry metadata (WF-M2). */
    internal fun revisionNode(
        id: String?,
        children: List<InlineNode>,
        definition: OdfChangeDefinition?,
        anchorPath: String = "text:change"
    ): InlineNode.Revision {
        val kind = definition?.kind ?: RevisionKind.INSERTION
        val author = definition?.author
        val date = definition?.date
        return InlineNode.Revision(
            kind = kind,
            author = author,
            date = date,
            children = children,
            details = RevisionDetails(
                changeId = id,
                kind = kind,
                author = author,
                date = date,
                oldValue = definition?.oldValue
            ),
            anchor = SourceAnchor(context.part, anchorPath, nativeId = id)
        )
    }

    private fun appendChanged(
        changes: MutableList<OpenChange>,
        output: MutableList<InlineNode>,
        node: InlineNode
    ) {
        (changes.lastOrNull()?.nodes ?: output).add(node)
    }
}
