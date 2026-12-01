package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.domain.formatting.ListFormatKind
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.formatting.ListTemplate
import com.tosin.docprocessor.domain.model.DocumentElement

/** Effective list formatting for the active selection/caret (WF-F6–F17). */
data class ListFormatState(
    val isList: Boolean = false,
    val kind: ListFormatKind? = null,
    val level: Int? = null,
    val numberFormat: ListNumberFormat? = null,
    val bulletChar: String? = null,
    val bulletFont: String? = null,
    val bulletSizePoints: Float? = null,
    val startValue: Int? = null,
    val isLegal: Boolean = false,
    val isCheckbox: Boolean = false,
    val isChecked: Boolean = false,
    val templateId: String? = null,
    /** True when the selection covers list and non-list paragraphs or mixed values. */
    val isMixed: Boolean = false,
    val hasSelection: Boolean = false
)

/** Pure projection from document paragraphs to UI state; mirrors CharacterFormatStatePolicy. */
object ListFormatStatePolicy {

    fun effective(
        elements: List<DocumentElement>,
        indices: Set<Int>
    ): ListFormatState {
        if (indices.isEmpty()) return ListFormatState()
        val paragraphs = indices.mapNotNull { elements.getOrNull(it) as? DocumentElement.Paragraph }
        if (paragraphs.isEmpty()) return ListFormatState()
        val infos = paragraphs.mapNotNull { it.listInfo }
        if (infos.isEmpty()) return ListFormatState(hasSelection = paragraphs.isNotEmpty())

        fun <T> uniform(get: (ListInfo) -> T): T? {
            val values = infos.map(get).distinct()
            return values.singleOrNull()
        }

        val kinds = infos.map(ListNumberingPolicy::kindOf).distinct()
        val templateId = uniform { it.templateId }
        val template = templateId?.let(ListTemplate::builtIn)
        return ListFormatState(
            isList = true,
            kind = kinds.singleOrNull(),
            level = uniform { it.level },
            numberFormat = infos.map { ListNumberFormat.fromName(it.format) }.distinct().singleOrNull(),
            bulletChar = template?.level(infos.first().level)?.bulletChar
                ?: uniform { it.levelText },
            bulletFont = uniform { it.bulletFont },
            bulletSizePoints = uniform { it.bulletSizePoints },
            startValue = uniform { it.startOverride },
            isLegal = infos.all { it.isLegal },
            isCheckbox = infos.all { it.isCheckbox },
            isChecked = infos.all { it.isChecked },
            templateId = templateId,
            isMixed = kinds.size > 1 || infos.size != paragraphs.size ||
                infos.map { it.level }.distinct().size > 1,
            hasSelection = paragraphs.size > 1
        )
    }
}
