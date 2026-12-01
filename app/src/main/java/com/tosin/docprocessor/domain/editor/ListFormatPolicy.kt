package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.domain.formatting.ListFormatKind
import com.tosin.docprocessor.domain.formatting.ListFormatPatch
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.formatting.ListTemplate
import com.tosin.docprocessor.domain.model.DocumentElement
import java.util.UUID

/**
 * Pure list-structure commands (WF-F6–F17). Every function returns a NEW
 * element list and never touches `TextSpan.text`: markers live in
 * `Paragraph.listLabel`, formatting lives in `Paragraph.listInfo`/`style`.
 *
 * Read-only / preview guards and history recording belong to `EditorViewModel`.
 */
object ListFormatPolicy {

    private const val TWIPS_PER_POINT = 20

    /** Converts an existing paragraph (or several) into a list. */
    fun createList(
        elements: List<DocumentElement>,
        index: Int,
        kind: ListFormatKind,
        template: ListTemplate? = null
    ): List<DocumentElement> {
        val patch = when (kind) {
            ListFormatKind.BULLET -> ListFormatPatch(kind = kind, template = template ?: ListTemplate.BULLETS)
            ListFormatKind.NUMBERED -> ListFormatPatch(kind = kind, template = template ?: ListTemplate.NUMBERS)
            ListFormatKind.LEGAL -> ListFormatPatch(kind = kind, template = template ?: ListTemplate.LEGAL)
            ListFormatKind.CHECKBOX -> ListFormatPatch(kind = kind, template = template ?: ListTemplate.CHECKBOXES)
            ListFormatKind.NONE -> ListFormatPatch(
                kind = ListFormatKind.BULLET,
                template = template ?: ListTemplate.BULLETS
            )
        }
        return apply(elements, setOf(index), patch)
    }

    /** Inserts a new empty list paragraph after [afterIndex] (WF-F6). */
    fun insertListParagraph(
        elements: List<DocumentElement>,
        afterIndex: Int,
        kind: ListFormatKind,
        template: ListTemplate? = null,
        text: String = ""
    ): List<DocumentElement> {
        val newParagraph = DocumentElement.Paragraph(
            id = UUID.randomUUID().toString(),
            spans = listOf(com.tosin.docprocessor.data.parser.internal.models.TextSpan(text))
        )
        val position = (afterIndex + 1).coerceIn(0, elements.size)
        // Enter/insert after an existing item must continue that list instead
        // of starting a new identity. This keeps the marker sequence stable.
        val previousInfo = (elements.getOrNull(afterIndex) as? DocumentElement.Paragraph)?.listInfo
        val previousTemplate = previousInfo?.templateId?.let(ListTemplate::builtIn)
        val inheritedTemplate = if (
            previousInfo != null &&
            previousTemplate != null &&
            ListNumberingPolicy.kindOf(previousInfo) == kind
        ) previousTemplate else template
        val patch = listOfCreationPatch(kind, inheritedTemplate).copy(
            listId = previousInfo?.listId,
            level = previousInfo?.level
        )
        val withParagraph = elements.toMutableList().also { it.add(position, newParagraph) }
        return apply(withParagraph, setOf(position), patch)
    }

    private fun listOfCreationPatch(kind: ListFormatKind, template: ListTemplate?): ListFormatPatch =
        when (kind) {
            ListFormatKind.BULLET -> ListFormatPatch(kind = kind, template = template ?: ListTemplate.BULLETS)
            ListFormatKind.NUMBERED -> ListFormatPatch(kind = kind, template = template ?: ListTemplate.NUMBERS)
            ListFormatKind.LEGAL -> ListFormatPatch(kind = kind, template = template ?: ListTemplate.LEGAL)
            ListFormatKind.CHECKBOX -> ListFormatPatch(kind = kind, template = template ?: ListTemplate.CHECKBOXES)
            ListFormatKind.NONE -> ListFormatPatch(
                kind = ListFormatKind.BULLET,
                template = template ?: ListTemplate.BULLETS
            )
        }

    /**
     * Applies [patch] to every paragraph at [indices]. Non-paragraph blocks
     * are ignored. The whole operation shares one new list identity when the
     * selected paragraphs are not already part of the same list.
     */
    fun apply(
        elements: List<DocumentElement>,
        indices: Set<Int>,
        patch: ListFormatPatch
    ): List<DocumentElement> {
        if (patch.isEmpty || indices.isEmpty()) return elements
        val targets = indices.filter { it in elements.indices && elements[it] is DocumentElement.Paragraph }
        if (targets.isEmpty()) return elements
        if (patch.kind == ListFormatKind.NONE) return removeListFormatting(elements, targets.toSet(), patch)

        val existingIds = elements.mapNotNull { (it as? DocumentElement.Paragraph)?.listInfo?.listId }.toSet()
        // A new identity is only needed when plain paragraphs are converted to
        // a list. Formatting an existing list must not merge sibling lists that
        // happen to be selected together.
        val createsList = patch.kind != null && targets.any {
            (elements[it] as DocumentElement.Paragraph).listInfo == null
        }
        val sharedId = patch.listId
            ?: if (createsList) ListNumberingPolicy.nextListId(existingIds) else null

        val result = elements.toMutableList()
        targets.forEach { index ->
            val paragraph = elements[index] as DocumentElement.Paragraph
            val info = paragraph.listInfo ?: ListInfo()
            val level = when {
                patch.level != null -> patch.level!!.coerceIn(0, ListNumberingPolicy.MAX_LEVELS - 1)
                patch.levelDelta != null ->
                    (info.level + patch.levelDelta!!).coerceIn(0, ListNumberingPolicy.MAX_LEVELS - 1)

                else -> info.level.coerceIn(0, ListNumberingPolicy.MAX_LEVELS - 1)
            }
            val currentKind = ListNumberingPolicy.kindOf(info)
            val kind = patch.kind ?: currentKind
            val kindChanged = patch.kind != null && patch.kind != currentKind
            val existingTemplate = info.templateId?.let(ListTemplate::builtIn)
            // A format change must not keep a built-in template whose level
            // definition still describes the old format (e.g. switching a
            // bullet list to lowerLetter would otherwise render "•a").
            val template = patch.template ?: when {
                patch.numberFormat != null &&
                        existingTemplate?.level(level)?.format != patch.numberFormat -> null

                kindChanged -> defaultTemplate(kind)
                else -> existingTemplate
            }
            val levelTemplate = template?.level(level)

            val format = patch.numberFormat
                ?: levelTemplate?.format
                ?: info.format?.let(ListNumberFormat::fromName)
                ?: defaultFormat(kind)
            val isLegal = patch.isLegal ?: when (patch.kind) {
                ListFormatKind.LEGAL -> true
                ListFormatKind.BULLET, ListFormatKind.NUMBERED, ListFormatKind.CHECKBOX -> false
                else -> info.isLegal
            }
            val isCheckbox = when (patch.kind) {
                ListFormatKind.CHECKBOX -> true
                ListFormatKind.BULLET, ListFormatKind.NUMBERED, ListFormatKind.LEGAL -> false
                else -> info.isCheckbox
            }
            val levelText = patch.bulletChar
                ?: levelTemplate?.levelText
                ?: info.levelText.takeUnless {
                    patch.numberFormat != null || patch.template != null || kindChanged
                }
            val bulletChar = patch.bulletChar
                ?: levelTemplate?.bulletChar
                ?: info.levelText?.takeIf { it.length <= 2 }
            val bulletFont = patch.bulletFont ?: levelTemplate?.bulletFont ?: info.bulletFont
            val bulletSize = patch.bulletSizePoints ?: levelTemplate?.bulletSizePoints ?: info.bulletSizePoints
            val startValue = patch.startValue ?: info.startOverride ?: levelTemplate?.start
            val indentPoints = patch.indentPoints
                ?: patch.indentDeltaPoints?.let { currentIndentPoints(paragraph) + it }
                ?: levelTemplate?.indentPoints

            val newInfo = info.copy(
                level = level,
                format = if (isCheckbox) ListNumberFormat.BULLET.storageName else format.storageName,
                levelText = if (isCheckbox) "☐" else levelText,
                startOverride = startValue,
                bulletFont = bulletFont,
                bulletSizePoints = bulletSize,
                listId = sharedId ?: info.listId,
                templateId = patch.template?.id ?: template?.id,
                isLegal = isLegal,
                isCheckbox = isCheckbox,
                isChecked = patch.checked ?: info.isChecked,
                restart = patch.restart ?: false,
                continueFromListId = patch.continueFromListId ?: info.continueFromListId,
                suffix = levelTemplate?.suffix ?: info.suffix
            )
            val newStyle = if (indentPoints != null) {
                paragraph.style.copy(
                    indentation = ParagraphIndentation(
                        left = (indentPoints * TWIPS_PER_POINT).toInt(),
                        hanging = 360,
                        right = paragraph.style.indentation.right,
                        firstLine = null
                    )
                )
            } else {
                paragraph.style
            }
            result[index] = paragraph.copy(
                listLabel = paragraph.listLabel ?: "",
                listInfo = newInfo,
                style = newStyle
            )
        }
        // Markers are derived state: recompute the whole document so sibling
        // items after a restart/level change get correct values too.
        return ListNumberingPolicy.renderLabels(result)
    }

    /** Clears list metadata while preserving every text span and character style. */
    fun removeListFormatting(
        elements: List<DocumentElement>,
        indices: Set<Int>,
        patch: ListFormatPatch = ListFormatPatch.remove()
    ): List<DocumentElement> {
        val targets = indices.filter { it in elements.indices && elements[it] is DocumentElement.Paragraph }
        if (targets.isEmpty()) return elements
        val result = elements.toMutableList()
        targets.forEach { index ->
            val paragraph = elements[index] as DocumentElement.Paragraph
            val resetIndent = patch.indentPoints == 0f
            val style = if (resetIndent) {
                paragraph.style.copy(
                    indentation = ParagraphIndentation(
                        left = null,
                        hanging = null,
                        right = paragraph.style.indentation.right,
                        firstLine = null
                    )
                )
            } else {
                paragraph.style
            }
            result[index] = paragraph.copy(listLabel = null, listInfo = null, style = style)
        }
        return result
    }

    /** Promote (negative) or demote (positive) list levels by one step. */
    fun shiftLevel(
        elements: List<DocumentElement>,
        indices: Set<Int>,
        delta: Int
    ): List<DocumentElement> = apply(elements, indices, ListFormatPatch(levelDelta = delta))

    /** Toggles checkbox state for the selected checkbox items. */
    fun setChecked(
        elements: List<DocumentElement>,
        indices: Set<Int>,
        checked: Boolean
    ): List<DocumentElement> = apply(elements, indices, ListFormatPatch(checked = checked))

    /** Current left indent in points (0 when unspecified). */
    fun currentIndentPoints(paragraph: DocumentElement.Paragraph): Float =
        (paragraph.style.indentation.left ?: 0).toFloat() / TWIPS_PER_POINT

    private fun defaultFormat(kind: ListFormatKind): ListNumberFormat = when (kind) {
        ListFormatKind.BULLET, ListFormatKind.CHECKBOX -> ListNumberFormat.BULLET
        else -> ListNumberFormat.DECIMAL
    }

    private fun defaultTemplate(kind: ListFormatKind): ListTemplate? = when (kind) {
        ListFormatKind.BULLET -> ListTemplate.BULLETS
        ListFormatKind.NUMBERED -> ListTemplate.NUMBERS
        ListFormatKind.LEGAL -> ListTemplate.LEGAL
        ListFormatKind.CHECKBOX -> ListTemplate.CHECKBOXES
        ListFormatKind.NONE -> null
    }
}
