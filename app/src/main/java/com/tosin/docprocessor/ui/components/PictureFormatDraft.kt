package com.tosin.docprocessor.ui.components

import com.tosin.docprocessor.domain.document.model.style.BorderLineStyle
import com.tosin.docprocessor.domain.document.model.style.BorderStyle
import com.tosin.docprocessor.domain.document.model.style.Correction
import com.tosin.docprocessor.domain.document.model.style.EffectLevel
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.PictureWrapKind
import com.tosin.docprocessor.domain.document.model.style.ShapeEffects
import com.tosin.docprocessor.domain.editor.PictureFormat

/**
 * Transient, testable form state for [PictureFormatSheet].
 *
 * Numeric fields stay as strings so partially typed values survive recomposition.
 * [copy] acts as the reducer; [toPictureFormat] materialises the final value that
 * is handed to `EditorViewModel.updatePictureFormat` in a single mutation.
 */
internal data class PictureFormatDraft(
    val altText: String = "",
    val caption: String = "",
    val wrapKind: PictureWrapKind = PictureWrapKind.INLINE,
    val anchor: FrameAnchor = FrameAnchor.INLINE,
    val width: String = "",
    val height: String = "",
    val positionX: String = "",
    val positionY: String = "",
    val rotation: String = "",
    val cropLeft: String = "",
    val cropTop: String = "",
    val cropRight: String = "",
    val cropBottom: String = "",
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val zOrder: String = "",
    val fillColor: String = "",
    val strokeColor: String = "",
    val borderEnabled: Boolean = false,
    val borderWidth: String = "1.0",
    val borderColor: String = "",
    val borderLineStyle: BorderLineStyle = BorderLineStyle.SINGLE,
    val shadow: Boolean = false,
    val glow: Boolean = false,
    val reflection: Boolean = false,
    val softEdges: Boolean = false,
    val bevel: Boolean = false,
    val threeD: Boolean = false,
    val brightness: String = "0",
    val contrast: String = "0",
    val saturation: String = "0",
    val hue: String = "0"
) {

    /** Converts the current draft into the final document format. */
    fun toPictureFormat(): PictureFormat = PictureFormat(
        altText = altText.trim().ifEmpty { null },
        caption = caption.trim().ifEmpty { null },
        wrapKind = wrapKind,
        anchor = anchor,
        widthPoints = width.toDoubleOrNull(),
        heightPoints = height.toDoubleOrNull(),
        positionXPoints = positionX.toDoubleOrNull(),
        positionYPoints = positionY.toDoubleOrNull(),
        rotationDegrees = rotation.toDoubleOrNull(),
        cropLeft = cropLeft.toDoubleOrNull()?.div(100.0),
        cropTop = cropTop.toDoubleOrNull()?.div(100.0),
        cropRight = cropRight.toDoubleOrNull()?.div(100.0),
        cropBottom = cropBottom.toDoubleOrNull()?.div(100.0),
        flipHorizontal = flipHorizontal,
        flipVertical = flipVertical,
        zOrder = zOrder.toIntOrNull(),
        fillColor = fillColor.trim().ifEmpty { null },
        strokeColor = strokeColor.trim().ifEmpty { null },
        border = if (borderEnabled) {
            BorderStyle(
                widthPoints = borderWidth.toDoubleOrNull() ?: 1.0,
                color = borderColor.trim().ifEmpty { null },
                style = borderLineStyle
            )
        } else null,
        effects = ShapeEffects(
            shadow = EffectLevel(enabled = shadow),
            glow = EffectLevel(enabled = glow),
            reflection = EffectLevel(enabled = reflection),
            softEdges = EffectLevel(enabled = softEdges),
            bevel = EffectLevel(enabled = bevel),
            threeD = EffectLevel(enabled = threeD)
        ),
        corrections = Correction.coerce(
            brightness = brightness.toIntOrNull() ?: 0,
            contrast = contrast.toIntOrNull() ?: 0,
            saturation = saturation.toIntOrNull() ?: 0,
            hue = hue.toIntOrNull() ?: 0
        )
    )

    companion object {

        /** Builds a draft from an existing saved picture format. */
        fun from(format: PictureFormat): PictureFormatDraft {
            val border = format.border
            val effects = format.effects
            val corrections = format.corrections ?: Correction.NEUTRAL
            return PictureFormatDraft(
                altText = format.altText.orEmpty(),
                caption = format.caption.orEmpty(),
                wrapKind = format.wrapKind,
                anchor = format.anchor,
                width = format.widthPoints?.toString().orEmpty(),
                height = format.heightPoints?.toString().orEmpty(),
                positionX = format.positionXPoints?.toString().orEmpty(),
                positionY = format.positionYPoints?.toString().orEmpty(),
                rotation = format.rotationDegrees?.toString().orEmpty(),
                cropLeft = format.cropLeft?.times(100.0)?.toString().orEmpty(),
                cropTop = format.cropTop?.times(100.0)?.toString().orEmpty(),
                cropRight = format.cropRight?.times(100.0)?.toString().orEmpty(),
                cropBottom = format.cropBottom?.times(100.0)?.toString().orEmpty(),
                flipHorizontal = format.flipHorizontal,
                flipVertical = format.flipVertical,
                zOrder = format.zOrder?.toString().orEmpty(),
                fillColor = format.fillColor.orEmpty(),
                strokeColor = format.strokeColor.orEmpty(),
                borderEnabled = border != null,
                borderWidth = (border?.widthPoints ?: 1.0).toString(),
                borderColor = border?.color.orEmpty(),
                borderLineStyle = border?.style ?: BorderLineStyle.SINGLE,
                shadow = effects?.shadow?.enabled == true,
                glow = effects?.glow?.enabled == true,
                reflection = effects?.reflection?.enabled == true,
                softEdges = effects?.softEdges?.enabled == true,
                bevel = effects?.bevel?.enabled == true,
                threeD = effects?.threeD?.enabled == true,
                brightness = corrections.brightness.toString(),
                contrast = corrections.contrast.toString(),
                saturation = corrections.saturation.toString(),
                hue = corrections.hue.toString()
            )
        }
    }
}
