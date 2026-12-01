package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.ParsedDocument

internal class DocxNumberingPlanBuilder(
    private val levels: DocxNumberingLevelFactory = DocxNumberingLevelFactory()
) {

    fun build(document: ParsedDocument): DocxNumberingPlan {
        val plan = DocxNumberingPlan()
        val raw = mutableListOf<DocxRawMarker>()
        var syntheticCounter = 0

        fun add(marker: ListMarker, fallback: String) {
            // Preserve the authored identity verbatim. Checked state is carried
            // by the level glyph, not by a decorated `w:numId`.
            val identity = marker.numId?.takeIf { it.isNotBlank() } ?: fallback
            raw += DocxRawMarker(marker, identity)
        }

        lateinit var visitInline: (InlineNode) -> Unit
        lateinit var visitBlock: (BlockNode) -> Unit

        visitInline = { node ->
            when (node) {
                is InlineNode.TextBox -> node.blocks.forEach(visitBlock)
                is InlineNode.Span -> node.children.forEach(visitInline)
                is InlineNode.Hyperlink -> node.children.forEach(visitInline)
                is InlineNode.Revision -> node.children.forEach(visitInline)
                is InlineNode.ContentControl -> node.children.forEach(visitInline)
                is InlineNode.Field -> node.result.forEach(visitInline)
                is InlineNode.Ruby -> (node.base + node.rubyText).forEach(visitInline)
                else -> Unit
            }
        }

        visitBlock = { node ->
            when (node) {
                is BlockNode.Paragraph -> {
                    node.listMarker?.let { add(it, "auto:paragraph:${syntheticCounter++}") }
                    node.inlines.forEach(visitInline)
                }

                is BlockNode.ListBlock -> {
                    val group = "auto:list:${syntheticCounter++}"
                    node.items.forEach { item ->
                        val marker = item.marker ?: levels.synthesizedMarker(node).also {
                            plan.synthesized[item] = it
                        }
                        add(marker, group)
                        item.blocks.forEach(visitBlock)
                    }
                }

                is BlockNode.ListItem -> {
                    node.marker?.let { add(it, "auto:item:${syntheticCounter++}") }
                    node.blocks.forEach(visitBlock)
                }

                is BlockNode.Table -> node.rows.forEach { row ->
                    row.cells.forEach { cell -> cell.blocks.forEach(visitBlock) }
                }

                is BlockNode.TextBox -> node.blocks.forEach(visitBlock)
                is BlockNode.NoteBody -> node.blocks.forEach(visitBlock)
                is BlockNode.RevisionBlock -> node.blocks.forEach(visitBlock)
                else -> Unit
            }
        }

        document.blocks.forEach(visitBlock)
        document.headerFooters.forEach { story -> story.blocks.forEach(visitBlock) }

        val byIdentity = linkedMapOf<String, MutableList<DocxRawMarker>>()
        raw.forEach { byIdentity.getOrPut(it.identity) { mutableListOf() } += it }

        val templateByIdentity = linkedMapOf<String, ListMarker>()
        val signatureByIdentity = linkedMapOf<String, DocxListSignature>()
        byIdentity.forEach { (identity, occurrences) ->
            val template = occurrences.minByOrNull { it.marker.level.coerceIn(0, 8) }!!.marker
            templateByIdentity[identity] = template
            signatureByIdentity[identity] = levels.signatureOf(template)
        }

        // An authored continuation points at an earlier list identity. Sources
        // must be declared first so the importer can derive continueFromListId.
        val sourceByIdentity = linkedMapOf<String, String?>()
        byIdentity.keys.forEach { identity ->
            val wanted = templateByIdentity.getValue(identity).continueFromListId
            sourceByIdentity[identity] = wanted?.takeIf {
                it.isNotBlank() && it != identity && it in byIdentity
            }
        }
        val orderedIdentities = mutableListOf<String>()
        val visiting = linkedSetOf<String>()
        fun visitIdentity(identity: String) {
            if (identity in orderedIdentities || identity in visiting) return
            visiting += identity
            sourceByIdentity[identity]?.let(::visitIdentity)
            visiting -= identity
            orderedIdentities += identity
        }
        byIdentity.keys.forEach(::visitIdentity)

        // Base `w:start` values live on the shared abstract definition. A
        // restarting source overrides its own value with `w:startOverride`; a
        // continuation target inherits the base value without an override,
        // which is exactly how the importer reconstructs both fields.
        val baseStartsByIdentity = linkedMapOf<String, MutableMap<Int, Int>>()
        byIdentity.keys.forEach { identity ->
            val signature = signatureByIdentity.getValue(identity)
            val starts = linkedMapOf<Int, Int>()
            // Seed every level so a multilevel legal list reports the same
            // authored start at each depth; continuation targets replace only
            // the level they actually continue.
            repeat(DocxXmlSupport.ListTemplateLevels) { ilvl -> starts[ilvl] = signature.start }
            byIdentity.forEach { (candidate, occurrences) ->
                if (sourceByIdentity[candidate] != identity) return@forEach
                occurrences.forEach { occurrence ->
                    val ilvl = occurrence.marker.level.coerceIn(0, 8)
                    starts[ilvl] = occurrence.marker.startOverride ?: 1
                }
            }
            baseStartsByIdentity[identity] = starts
        }

        val effectiveSignatureByIdentity = linkedMapOf<String, DocxListSignature>()
        orderedIdentities.forEach { identity ->
            val signature = signatureByIdentity.getValue(identity)
            effectiveSignatureByIdentity[identity] = if (sourceByIdentity[identity] == null) {
                signature.copy(start = baseStartsByIdentity.getValue(identity)[0] ?: signature.start)
            } else {
                signature
            }
        }

        val abstractBySignature = linkedMapOf<DocxListSignature, Int>()
        val abstractByIdentity = linkedMapOf<String, Int>()
        val markersByAbstract = linkedMapOf<Int, MutableList<ListMarker>>()
        val baseStartsByAbstract = linkedMapOf<Int, MutableMap<Int, Int>>()
        orderedIdentities.forEach { identity ->
            val source = sourceByIdentity[identity]
            val abstractId = if (source != null && abstractByIdentity.containsKey(source)) {
                abstractByIdentity.getValue(source)
            } else {
                val signature = effectiveSignatureByIdentity.getValue(identity)
                abstractBySignature.getOrPut(signature) { abstractBySignature.size + 1 }
            }
            abstractByIdentity[identity] = abstractId
            markersByAbstract.getOrPut(abstractId) { mutableListOf() } +=
                byIdentity.getValue(identity).map { it.marker }
            baseStartsByAbstract.getOrPut(abstractId) { mutableMapOf() }
                .putAll(baseStartsByIdentity.getValue(identity))
        }

        abstractBySignature.entries.sortedBy { it.value }.forEach { (signature, id) ->
            plan.abstracts += DocxAbstractNum(
                id,
                levels.levelsFor(
                    signature,
                    markersByAbstract.getValue(id),
                    baseStartsByAbstract[id].orEmpty()
                )
            )
        }

        orderedIdentities.forEach { identity ->
            val source = sourceByIdentity[identity]
            val overrides = linkedMapOf<Int, DocxLevelOverride>()
            if (source != null && abstractByIdentity[identity] == abstractByIdentity[source]) {
                val occurrences = byIdentity.getValue(identity)
                val levelDefs = levels.levelsFor(
                    signatureByIdentity.getValue(identity),
                    occurrences.map { it.marker }
                )
                occurrences.map { it.marker.level.coerceIn(0, 8) }.distinct().forEach { ilvl ->
                    // Keep the authored format/glyph/font but no start: a `<w:start>`
                    // inside the override would be read as an explicit restart and
                    // would erase `continueFromListId` on import.
                    overrides[ilvl] = DocxLevelOverride(ilvl, level = levelDefs[ilvl])
                }
            } else {
                val template = templateByIdentity.getValue(identity)
                val legalRestartStart = template.startOverride.takeIf { template.isLegal && it != null }
                byIdentity.getValue(identity).forEach { occurrence ->
                    val marker = occurrence.marker
                    val ilvl = marker.level.coerceIn(0, 8)
                    val start = legalRestartStart
                        ?: if (marker.startOverride != null || marker.restart) marker.startOverride ?: 1
                        else null
                    if (start != null) {
                        overrides.putIfAbsent(ilvl, DocxLevelOverride(ilvl, startOverride = start))
                    }
                }
            }
            plan.nums += DocxNum(identity, abstractByIdentity.getValue(identity), overrides.values.toList())
        }

        raw.forEach { plan.numIdsByMarker[it.marker] = it.identity }
        return plan
    }
}
