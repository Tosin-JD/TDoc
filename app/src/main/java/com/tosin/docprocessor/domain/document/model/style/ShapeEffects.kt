package com.tosin.docprocessor.domain.document.model.style

/**
 * One visual effect applied to a picture or shape (WF-I14/WF-I16).
 *
 * [intensity] is a percentage in `0..100`; [color] is an optional authored
 * colour (hex/`rgb()`/named). Effects are inert data only — no drawing code
 * lives in the domain layer.
 */
data class EffectLevel(
    val enabled: Boolean = false,
    val intensity: Int = 50,
    val color: String? = null
) {
    init {
        require(intensity in 0..100) { "Effect intensity must be in 0..100" }
    }

    companion object {
        val OFF = EffectLevel()
    }
}

/** Effects that can be applied to a picture or shape (WF-I14). */
data class ShapeEffects(
    val shadow: EffectLevel = EffectLevel.OFF,
    val glow: EffectLevel = EffectLevel.OFF,
    val reflection: EffectLevel = EffectLevel.OFF,
    val softEdges: EffectLevel = EffectLevel.OFF,
    val bevel: EffectLevel = EffectLevel.OFF,
    val threeD: EffectLevel = EffectLevel.OFF
) {
    val hasAnyEnabled: Boolean
        get() = shadow.enabled || glow.enabled || reflection.enabled ||
            softEdges.enabled || bevel.enabled || threeD.enabled

    companion object {
        val NONE = ShapeEffects()
    }
}
