package com.tosin.docprocessor.testing

/** Categories of information that a format round trip can lose (WF-U9/U10). */
enum class LossKind {
    TEXT_LOSS,
    FORMAT_LOSS,
    STRUCTURE_LOSS,
    PART_LOSS,
    DIAGNOSTIC_ONLY,
    LAYOUT_LOSS
}

/** One classified difference between two semantic document projections. */
data class Loss(val kind: LossKind, val key: String, val detail: String) {
    /** Stable registry key: reason tables are keyed by this, never by message text. */
    val id: String get() = "$kind|$key"

    override fun toString(): String = "$id: $detail"
}
