package com.tosin.docprocessor.domain.formatting

/**
 * Text-effect policy (WF-D19).
 *
 * The flat [com.tosin.docprocessor.data.parser.internal.models.TextSpan]
 * carries boolean markers for shadow/outline/emboss/engrave; the rich
 * [com.tosin.docprocessor.domain.document.model.style.TextStyle] does not yet
 * model effect parameters, so imports preserve what the source exposes and
 * the booleans survive codec/export round-trips.
 *
 * Rendering is deliberately approximate and deterministic:
 * - SHADOW → Android `TextPaint.setShadowLayer` (print) — the only effect the
 *   platform text stack draws natively;
 * - OUTLINE, EMBOSS, ENGRAVE → metadata-only approximations (no reliable
 *   platform span); exporters may still emit source properties;
 * - glow has no span field yet and degrades to plain text.
 *
 * Effects never mutate metrics: they attach as character styles/spans and do
 * not change measured advance widths.
 */
object TextEffectPolicy {

    enum class Effect { SHADOW, OUTLINE, EMBOSS, ENGRAVE }

    data class SpanEffects(
        val hasShadow: Boolean = false,
        val hasOutline: Boolean = false,
        val isEmbossed: Boolean = false,
        val isEngraved: Boolean = false
    ) {
        val any: Boolean get() = hasShadow || hasOutline || isEmbossed || isEngraved

        /** Effects a renderer can draw natively on Android. */
        val androidRenderable: Set<Effect>
            get() = buildSet {
                if (hasShadow) add(Effect.SHADOW)
            }

        /** Effects preserved as metadata only (no visual approximation). */
        val metadataOnly: Set<Effect>
            get() = buildSet {
                if (hasOutline) add(Effect.OUTLINE)
                if (isEmbossed) add(Effect.EMBOSS)
                if (isEngraved) add(Effect.ENGRAVE)
            }
    }

    fun of(
        hasShadow: Boolean,
        hasOutline: Boolean,
        isEmbossed: Boolean,
        isEngraved: Boolean
    ): SpanEffects = SpanEffects(hasShadow, hasOutline, isEmbossed, isEngraved)

    /** Shadow layer parameters for [android.graphics.Paint.setShadowLayer]. */
    fun shadowLayer(
        blurRadiusPx: Float,
        offsetXpx: Float = 0f,
        offsetYpx: Float = 0f
    ): Triple<Float, Float, Float> = Triple(blurRadiusPx, offsetXpx, offsetYpx)
}
