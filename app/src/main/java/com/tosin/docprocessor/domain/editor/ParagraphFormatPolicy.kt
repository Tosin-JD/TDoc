package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.data.parser.internal.models.ParagraphSpacing
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.domain.formatting.CharacterValue
import com.tosin.docprocessor.domain.formatting.ParagraphFormat

/** Applies a [ParagraphFormat] patch to a paragraph style (WF-E14). */
object ParagraphFormatPolicy {

    private fun <T> CharacterValue<T>.resolve(keep: T, reset: T): T = when (this) {
        CharacterValue.Keep -> keep
        CharacterValue.Reset -> reset
        else -> (this as CharacterValue.Set<T>).value
    }

    fun apply(style: ParagraphStyle, patch: ParagraphFormat): ParagraphStyle {
        if (patch.isEmpty) return style
        val defaults = ParagraphStyle()
        val tabs = patch.tabs.resolve(style.tabs, emptyList())
        val borders = patch.borders.resolve(style.borders, emptyList())
        return style.copy(
            alignment = patch.alignment.resolve(style.alignment, defaults.alignment),
            indentation = ParagraphIndentation(
                left = patch.indentLeft.resolve(style.indentation.left, null),
                right = patch.indentRight.resolve(style.indentation.right, null),
                firstLine = patch.indentFirstLine.resolve(style.indentation.firstLine, null),
                hanging = patch.indentHanging.resolve(style.indentation.hanging, null)
            ),
            spacing = ParagraphSpacing(
                before = patch.spaceBefore.resolve(style.spacing.before, null),
                after = patch.spaceAfter.resolve(style.spacing.after, null),
                line = patch.lineSpacing.resolve(style.spacing.line, null),
                lineRule = patch.lineSpacingRule.resolve(style.spacing.lineRule, null),
                contextualSpacing = patch.contextualSpacing.resolve(style.spacing.contextualSpacing, null),
                beforeAutospacing = style.spacing.beforeAutospacing,
                afterAutospacing = style.spacing.afterAutospacing
            ),
            keepWithNext = patch.keepNext.resolve(style.keepWithNext, false),
            keepLinesTogether = patch.keepLines.resolve(style.keepLinesTogether, false),
            pageBreakBefore = patch.pageBreakBefore.resolve(style.pageBreakBefore, false),
            widowControl = patch.widowControl.resolve(style.widowControl, true),
            contextualSpacing = patch.contextualSpacing.resolve(style.contextualSpacing, false),
            tabs = tabs,
            borders = borders,
            shading = patch.shading.resolve(style.shading, null),
            direction = patch.direction.resolve(style.direction, null),
            outlineLevel = patch.outlineLevel.resolve(style.outlineLevel, null),
            isHeading = style.isHeading || patch.outlineLevel.let {
                (it as? CharacterValue.Set)?.value?.let { level -> level >= 0 } == true
            },
            headingLevel = style.headingLevel ?: (patch.outlineLevel as? CharacterValue.Set)?.value?.plus(1),
            styleId = patch.styleId.resolve(style.styleId, null),
            styleName = patch.styleName.resolve(style.styleName, null),
            autoHyphenate = patch.autoHyphenate.resolve(style.autoHyphenate, false),
            hyphenationZone = patch.hyphenationZone.resolve(style.hyphenationZone, null)
        )
    }
}
