package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.style.BorderStyle
import com.tosin.docprocessor.domain.document.model.style.Correction
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.PictureStyle
import com.tosin.docprocessor.domain.document.model.style.PictureWrapKind
import com.tosin.docprocessor.domain.document.model.style.ShapeEffects
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Final, materialised picture properties saved by the format sheet (WF-I10–I14).
 *
 * Nullable geometry means “no authored value” rather than “leave unchanged”:
 * the sheet always submits the whole picture, so clearing a field is explicit
 * and one save is exactly one document mutation / undo step.
 */
data class PictureFormat(
    val altText: String? = null,
    val caption: String? = null,
    val wrapKind: PictureWrapKind = PictureWrapKind.INLINE,
    val anchor: FrameAnchor = FrameAnchor.INLINE,
    val widthPoints: Double? = null,
    val heightPoints: Double? = null,
    val positionXPoints: Double? = null,
    val positionYPoints: Double? = null,
    val rotationDegrees: Double? = null,
    val cropLeft: Double? = null,
    val cropTop: Double? = null,
    val cropRight: Double? = null,
    val cropBottom: Double? = null,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val zOrder: Int? = null,
    val fillColor: String? = null,
    val strokeColor: String? = null,
    val border: BorderStyle? = null,
    val effects: ShapeEffects? = null,
    val corrections: Correction? = null
) {

    /** Converts this final sheet value into the persisted frame style. */
    fun toFrameStyle(): FrameStyle {
        val wrap = if (wrapKind == PictureWrapKind.INLINE) {
            PictureWrapKind.INLINE
        } else {
            wrapKind
        }
        val effectiveAnchor = if (wrap == PictureWrapKind.INLINE) FrameAnchor.INLINE else FrameAnchor.ANCHORED
        val style = if (border == null && effects == null && corrections == null) {
            null
        } else {
            PictureStyle(border = border, effects = effects, corrections = corrections)
        }
        var left = cropLeft?.coerceIn(0.0, 0.95) ?: 0.0
        var right = cropRight?.coerceIn(0.0, 0.95) ?: 0.0
        var top = cropTop?.coerceIn(0.0, 0.95) ?: 0.0
        var bottom = cropBottom?.coerceIn(0.0, 0.95) ?: 0.0
        if (left + right >= 0.95) {
            val scale = 0.95 / (left + right)
            left *= scale
            right *= scale
        }
        if (top + bottom >= 0.95) {
            val scale = 0.95 / (top + bottom)
            top *= scale
            bottom *= scale
        }
        return FrameStyle(
            anchor = effectiveAnchor,
            widthPoints = widthPoints?.takeIf { it.isFinite() && it > 0.0 },
            heightPoints = heightPoints?.takeIf { it.isFinite() && it > 0.0 },
            positionXPoints = positionXPoints?.takeIf { it.isFinite() },
            positionYPoints = positionYPoints?.takeIf { it.isFinite() },
            rotationDegrees = rotationDegrees?.takeIf { it.isFinite() },
            cropLeft = left.takeIf { it > 0.0 },
            cropTop = top.takeIf { it > 0.0 },
            cropRight = right.takeIf { it > 0.0 },
            cropBottom = bottom.takeIf { it > 0.0 },
            flipHorizontal = flipHorizontal,
            flipVertical = flipVertical,
            wrapStyle = wrap.asString(),
            zOrder = zOrder,
            fillColor = fillColor?.trim()?.ifEmpty { null },
            strokeColor = strokeColor?.trim()?.ifEmpty { null },
            pictureStyle = style
        )
    }

    companion object {
        fun from(frameStyle: FrameStyle, altText: String?, caption: String?): PictureFormat = PictureFormat(
            altText = altText,
            caption = caption,
            wrapKind = frameStyle.wrapKind,
            anchor = frameStyle.anchor,
            widthPoints = frameStyle.widthPoints,
            heightPoints = frameStyle.heightPoints,
            positionXPoints = frameStyle.positionXPoints,
            positionYPoints = frameStyle.positionYPoints,
            rotationDegrees = frameStyle.rotationDegrees,
            cropLeft = frameStyle.cropLeft,
            cropTop = frameStyle.cropTop,
            cropRight = frameStyle.cropRight,
            cropBottom = frameStyle.cropBottom,
            flipHorizontal = frameStyle.flipHorizontal,
            flipVertical = frameStyle.flipVertical,
            zOrder = frameStyle.zOrder,
            fillColor = frameStyle.fillColor,
            strokeColor = frameStyle.strokeColor,
            border = frameStyle.border,
            effects = frameStyle.effects,
            corrections = frameStyle.corrections
        )
    }
}

/**
 * Immutable picture edits shared by images and drawings (WF-I10–I14).
 *
 * Unknown ids and no-op changes return the original list instance so callers
 * can cheaply avoid an undo entry / autosave tick.
 */
object PictureEditPolicy {

    fun update(
        elements: List<DocumentElement>,
        targetId: String,
        format: PictureFormat
    ): List<DocumentElement> {
        val frameStyle = format.toFrameStyle()
        val normalizedAlt = ImageMetadataPolicy.normalize(format.altText)
        val normalizedCaption = ImageMetadataPolicy.normalize(format.caption)
        var changed = false
        val updated = elements.map { element ->
            when (element) {
                is DocumentElement.Image -> if (element.id != targetId) {
                    element
                } else {
                    changed = true
                    element.copy(
                        altText = normalizedAlt,
                        caption = normalizedCaption,
                        frameStyle = frameStyle,
                        wrapKind = frameStyle.wrapKind
                    )
                }

                is DocumentElement.Drawing -> if (element.id != targetId) {
                    element
                } else {
                    changed = true
                    element.copy(
                        info = element.info.copy(
                            altText = normalizedAlt,
                            title = normalizedCaption,
                            isInline = frameStyle.anchor == FrameAnchor.INLINE,
                            widthEmu = frameStyle.widthPoints?.emu(),
                            heightEmu = frameStyle.heightPoints?.emu(),
                            wrapStyle = frameStyle.wrapStyle,
                            rotation = frameStyle.rotationDegrees?.toInt(),
                            fillColor = frameStyle.fillColor,
                            strokeColor = frameStyle.strokeColor,
                            frameStyle = frameStyle
                        )
                    )
                }

                else -> element
            }
        }
        return if (changed) updated else elements
    }

    /** Applies only a wrap change while leaving all other frame data intact. */
    fun updateWrap(
        elements: List<DocumentElement>,
        targetId: String,
        wrapKind: PictureWrapKind
    ): List<DocumentElement> = updateFrame(elements, targetId) { frame ->
        frame.withWrap(wrapKind).copy(
            anchor = if (wrapKind == PictureWrapKind.INLINE) FrameAnchor.INLINE else FrameAnchor.ANCHORED
        )
    }

    /** Applies a frame transformation to one image/drawing. */
    fun updateFrame(
        elements: List<DocumentElement>,
        targetId: String,
        transform: (FrameStyle) -> FrameStyle
    ): List<DocumentElement> {
        var changed = false
        val updated = elements.map { element ->
            val oldFrame = when (element) {
                is DocumentElement.Image -> element.frameStyle
                is DocumentElement.Drawing -> element.info.frameStyle
                else -> return@map element
            }
            if (element.id != targetId) return@map element
            val newFrame = transform(oldFrame)
            if (newFrame == oldFrame) return@map element
            changed = true
            when (element) {
                is DocumentElement.Image -> element.copy(
                    frameStyle = newFrame,
                    wrapKind = newFrame.wrapKind
                )

                is DocumentElement.Drawing -> element.copy(
                    info = element.info.copy(
                        frameStyle = newFrame,
                        isInline = newFrame.anchor == FrameAnchor.INLINE,
                        widthEmu = newFrame.widthPoints?.emu(),
                        heightEmu = newFrame.heightPoints?.emu(),
                        wrapStyle = newFrame.wrapStyle,
                        rotation = newFrame.rotationDegrees?.toInt(),
                        fillColor = newFrame.fillColor,
                        strokeColor = newFrame.strokeColor
                    )
                )

                else -> element
            }
        }
        return if (changed) updated else elements
    }

    private fun Double.emu(): Long = (this * 914_400.0 / 72.0).toLong()
}
