package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.writer.odt.OdtSerializationConstants.DEFAULT_BULLETS
import com.tosin.docprocessor.data.writer.odt.OdtSerializationConstants.MAX_LEVELS
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.formatting.ListNumberFormat

/** Derives ODT list styles from `ListMarker` metadata (WF-F1–F17). Pure JVM logic. */
internal class OdtListPlanBuilder {

    fun build(document: ParsedDocument): OdtListPlan {
        val plan = OdtListPlan()
        val raw = mutableListOf<RawMarker>()
        var syntheticCounter = 0

        fun add(marker: ListMarker, fallback: String) {
            val base = marker.numId?.takeIf { it.isNotBlank() } ?: fallback
            val identity = if (marker.isCheckbox && marker.isChecked) "$base#checked" else base
            raw += RawMarker(marker, identity)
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
                        val marker = item.marker ?: synthesizedMarker(node).also {
                            plan.synthesized[item] = it
                        }
                        add(marker, marker.numId?.takeIf { it.isNotBlank() } ?: group)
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

        val byIdentity = linkedMapOf<String, MutableList<RawMarker>>()
        raw.forEach { byIdentity.getOrPut(it.identity) { mutableListOf() } += it }

        val signatureByIdentity = linkedMapOf<String, ListSignature>()
        val markersBySignature = linkedMapOf<ListSignature, MutableList<ListMarker>>()
        byIdentity.forEach { (identity, occurrences) ->
            val template = occurrences.minByOrNull { it.marker.level.coerceIn(0, 8) }!!.marker
            val signature = signatureOf(template)
            signatureByIdentity[identity] = signature
            markersBySignature.getOrPut(signature) { mutableListOf() } += occurrences.map { it.marker }
        }
        markersBySignature.forEach { (signature, markers) ->
            plan.styles[signature] = ListStyleDef(
                name = "TDocList${plan.styles.size + 1}",
                levels = levelsFor(signature, markers)
            )
        }
        byIdentity.keys.forEach { identity ->
            plan.identityStyle[identity] = plan.styles.getValue(signatureByIdentity.getValue(identity)).name
        }
        raw.forEach { plan.identityByMarker[it.marker] = it.identity }
        return plan
    }

    fun synthesizedMarker(list: BlockNode.ListBlock): ListMarker {
        val ordered = list.kind != ListKind.UNORDERED
        val first = list.style.levels[0]
        val format =
            first?.format ?: if (ordered) ListNumberFormat.DECIMAL.storageName else ListNumberFormat.BULLET.storageName
        val levelText = first?.levelText
            ?: if (ListNumberFormat.fromName(format).isOrdered) "%1." else first?.bulletChar ?: DEFAULT_BULLETS.first()
        return ListMarker(
            text = null,
            level = 0,
            ordered = ordered,
            numId = list.style.styleId,
            format = format,
            levelText = levelText,
            startOverride = first?.start,
            bulletFont = first?.bulletFont,
            bulletSizePoints = null,
            templateId = null,
            isLegal = first?.isLegal == true,
            isCheckbox = false,
            isChecked = false,
            restart = false,
            continueFromListId = null,
            suffix = "."
        )
    }

    private fun signatureOf(marker: ListMarker): ListSignature = ListSignature(
        format = if (marker.isCheckbox) ListNumberFormat.BULLET.storageName
        else ListNumberFormat.fromName(marker.format).storageName,
        levelText = if (marker.isCheckbox) checkboxGlyph(marker) else marker.levelText,
        start = marker.startOverride ?: 1,
        bulletFont = marker.bulletFont,
        bulletSizePoints = marker.bulletSizePoints,
        isLegal = marker.isLegal,
        suffix = marker.suffix
    )

    private fun levelsFor(signature: ListSignature, markers: List<ListMarker>): List<ListLevelDef> =
        (0 until MAX_LEVELS).map { ilvl ->
            val marker = markers.firstOrNull { it.level.coerceIn(0, MAX_LEVELS - 1) == ilvl }
            val numberFormat = ListNumberFormat.fromName(marker?.format ?: signature.format)
            val ordered = marker?.isCheckbox != true && numberFormat.isOrdered
            val numFormat = when (numberFormat) {
                ListNumberFormat.LOWER_LETTER -> "a"
                ListNumberFormat.UPPER_LETTER -> "A"
                ListNumberFormat.LOWER_ROMAN -> "i"
                ListNumberFormat.UPPER_ROMAN -> "I"
                ListNumberFormat.ORDINAL_TEXT -> "1"
                else -> "1"
            }
            val suffix = marker?.suffix ?: signature.suffix
            val authoredLevelText = marker?.levelText
            // ODF has no explicit "legal" flag; the importer detects it from a
            // level text containing every ancestor placeholder. Synthesise that
            // form when authored metadata marked the marker legal.
            val effectiveLevelText = when {
                marker?.isCheckbox == true -> checkboxGlyph(marker!!)
                (marker?.isLegal ?: signature.isLegal) && authoredLevelText != null &&
                        Regex("%[1-9]").findAll(authoredLevelText).count() < 2 ->
                    (1..maxOf(2, ilvl + 1)).joinToString(".") { "%$it" } + suffix

                else -> authoredLevelText
            }
            val bulletChar = when {
                marker?.isCheckbox == true -> checkboxGlyph(marker!!)
                !ordered -> effectiveLevelText?.takeIf { it.length <= 2 }
                    ?: DEFAULT_BULLETS[ilvl % DEFAULT_BULLETS.size]

                else -> null
            }
            val (literalPrefix, literalSuffix) = prefixSuffix(effectiveLevelText, ilvl, suffix)
            val prefix =
                if (numberFormat == ListNumberFormat.DECIMAL_ZERO && literalPrefix.isEmpty()) "0" else literalPrefix
            ListLevelDef(
                level = ilvl + 1,
                ordered = ordered,
                numFormat = numFormat,
                bulletChar = bulletChar,
                prefix = prefix,
                suffix = literalSuffix,
                start = marker?.startOverride ?: if (ilvl == 0) signature.start else 1,
                bulletFont = marker?.bulletFont ?: signature.bulletFont,
                bulletSizePoints = marker?.bulletSizePoints ?: signature.bulletSizePoints
            )
        }

    private fun prefixSuffix(levelText: String?, ilvl: Int, fallbackSuffix: String): Pair<String, String> {
        val value = levelText ?: return "" to fallbackSuffix
        val token = "%${ilvl + 1}"
        val index = value.indexOf(token)
        if (index < 0) return "" to fallbackSuffix
        // Legal text spells out %1..%n. Keep it intact in the prefix so the
        // ODF importer can reconstruct the exact authored level text.
        if (Regex("%[1-9]").findAll(value).count() >= 2) return value to ""
        fun clean(part: String) = part.replace(Regex("%[0-9]"), "")
        val prefix = clean(value.substring(0, index))
        val suffix = clean(value.substring(index + token.length)).ifEmpty { fallbackSuffix }
        return prefix to suffix
    }

    private fun checkboxGlyph(marker: ListMarker): String = if (marker.isChecked) "☑" else "☐"
}
