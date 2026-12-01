package com.tosin.docprocessor.domain.formatting

/**
 * Visual policy for `allCaps` / `smallCaps` run formatting (WF-D12/WF-D13).
 *
 * The model text is NEVER transformed: `TextSpan.text` always stores the
 * authored case. Caps are a display concern:
 *
 * - ALL CAPS has no OpenType equivalent, so renderers apply a reversible,
 *   length-preserving display transform ([displayText]) confined to the
 *   visual layer (print `StaticLayout`, non-editing Compose preview).
 *   Editable surfaces keep authored case so edits can never corrupt the model.
 * - SMALL CAPS maps to the OpenType `smcp` font feature via
 *   [fontFeatureSettings]; fonts without the feature render the authored
 *   (lowercase) text, which is the documented deterministic fallback.
 *
 * Casing uses per-character `uppercaseChar()` so the transform never changes
 * string length (no `ß`→`SS` expansion) and is locale-independent — Turkish
 * dotless-i rules do not apply because caps transforms are typographic, not
 * linguistic.
 */
object CharacterCapsPolicy {

    /** OpenType feature settings string for small caps, or null. */
    fun fontFeatureSettings(isSmallCaps: Boolean): String? =
        if (isSmallCaps) "smcp" else null

    /**
     * Length-preserving uppercase display text for ALL CAPS runs.
     * Returns [text] unchanged for small caps (handled by `smcp`) and for
     * non-caps runs.
     */
    fun displayText(text: String, isAllCaps: Boolean, isSmallCaps: Boolean = false): String {
        if (!isAllCaps) return text
        if (text.none { it.isLowerCase() }) return text
        return buildString(text.length) {
            text.forEach { append(it.uppercaseChar()) }
        }
    }

    /** Whether a render target may safely apply the visual caps transform. */
    fun canTransformVisually(editing: Boolean): Boolean = !editing

    /** OOXML `w:caps` / `w:smallCaps` on/off value for export. */
    fun toDocxOnOff(enabled: Boolean): String = if (enabled) "1" else "0"

    /** CSS equivalents used by the HTML clipboard serializer. */
    fun toCss(isAllCaps: Boolean, isSmallCaps: Boolean): List<String> = buildList {
        if (isSmallCaps) add("font-variant:small-caps")
        if (isAllCaps) add("text-transform:uppercase")
    }
}
