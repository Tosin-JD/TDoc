package com.tosin.docprocessor.domain.document.model.style

enum class FrameAnchor { INLINE, ANCHORED }

/**
 * Geometry, wrap, anchor and paint for a framed object (image, drawing, chart,
 * shape, equation). Pure JVM model: no Android/Compose types.
 *
 * `wrapStyle` stays a string because it is the direct projection of DOCX/ODF
 * attributes; [wrapKind] is the typed view used by the editor and policies.
 * Composed picture-style fields are delegated to [pictureStyle] so there is a
 * single source of truth for border/effects/corrections (WF-I14, R01).
 */
data class FrameStyle(
    val anchor: FrameAnchor = FrameAnchor.INLINE,
    val widthPoints: Double? = null,
    val heightPoints: Double? = null,
    val positionXPoints: Double? = null,
    val positionYPoints: Double? = null,
    val rotationDegrees: Double? = null,
    val wrapStyle: String? = null,
    val zOrder: Int? = null,
    /** `wp:anchor@behindDoc` — anchored behind the text layer (WF-D2). */
    val behindDoc: Boolean? = null,
    /** `wp:anchor@allowOverlap` — may overlap other floating objects. */
    val allowOverlap: Boolean? = null,
    /** Wrap distances `distT/distB/distL/distR` in points (EMU-sourced). */
    val wrapDistanceTopPoints: Double? = null,
    val wrapDistanceBottomPoints: Double? = null,
    val wrapDistanceLeftPoints: Double? = null,
    val wrapDistanceRightPoints: Double? = null,
    /** Authored shape fill colour (hex/`rgb()`/named) when declared. */
    val fillColor: String? = null,
    /** Authored shape outline colour when declared. */
    val strokeColor: String? = null,
    /** Fractional crop insets (0..1) applied to the source image (WF-I8). */
    val cropLeft: Double? = null,
    val cropTop: Double? = null,
    val cropRight: Double? = null,
    val cropBottom: Double? = null,
    /** Mirror flags applied after rotation (WF-I9). */
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    /** Full picture style (border, effects, corrections). */
    val pictureStyle: PictureStyle? = null
) {
    /** Typed view of the parser's raw [wrapStyle]. */
    val wrapKind: PictureWrapKind get() = PictureWrapKind.fromString(wrapStyle)

    val border: BorderStyle? get() = pictureStyle?.border
    val effects: ShapeEffects? get() = pictureStyle?.effects
    val corrections: Correction? get() = pictureStyle?.corrections

    /** Returns a copy whose raw wrap string matches [kind]. */
    fun withWrap(kind: PictureWrapKind): FrameStyle =
        if (wrapKind == kind && wrapStyle == kind.asString()) this
        else copy(wrapStyle = kind.asString())

    companion object {
        val DEFAULT = FrameStyle()
    }
}
