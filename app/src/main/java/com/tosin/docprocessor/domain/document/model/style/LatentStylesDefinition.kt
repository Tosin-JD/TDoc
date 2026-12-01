package com.tosin.docprocessor.domain.document.model.style

data class LatentStyleException(
    val name: String,
    val uiPriority: Int? = null,
    val semiHidden: Boolean = false,
    val unhideWhenUsed: Boolean = false,
    val qFormat: Boolean = false,
    val locked: Boolean = false
)

data class LatentStylesDefinition(
    val defLockedState: Boolean = false,
    val defUIPriority: Int = 99,
    val defSemiHidden: Boolean = true,
    val defUnhideWhenUsed: Boolean = true,
    val defQFormat: Boolean = false,
    val count: Int = 0,
    val exceptions: Map<String, LatentStyleException> = emptyMap()
)
