package com.tosin.docprocessor.domain.document.model.style

/** Horizontal alignment of a rule inside the content width. */
enum class RuleAnchor { LEFT, CENTER, RIGHT }

/** Presentation of a [com.tosin.docprocessor.domain.document.model.BlockNode.HorizontalRule]. */
data class HorizontalRuleStyle(
    /** Line thickness in points. */
    val thicknessPoints: Double = 0.75,
    /** Fraction of the content width the rule spans (0..1]. */
    val widthFraction: Double = 1.0,
    /** Authored colour (hex/CSS name); null = theme text colour. */
    val color: String? = null,
    val anchor: RuleAnchor = RuleAnchor.LEFT
)
