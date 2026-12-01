package com.tosin.docprocessor.domain.document.model.style

/**
 * Image corrections (WF-I14): brightness/contrast/saturation/hue expressed as
 * percentages. Values are clamped to a safe range by [coerce].
 */
data class Correction(
    val brightness: Int = 0,
    val contrast: Int = 0,
    val saturation: Int = 0,
    val hue: Int = 0
) {
    init {
        require(brightness in -100..100) { "Brightness must be in -100..100" }
        require(contrast in -100..100) { "Contrast must be in -100..100" }
        require(saturation in -100..100) { "Saturation must be in -100..100" }
        require(hue in -180..180) { "Hue must be in -180..180" }
    }

    val isNeutral: Boolean
        get() = brightness == 0 && contrast == 0 && saturation == 0 && hue == 0

    companion object {
        val NEUTRAL = Correction()

        /** Clamps every component into its legal range. */
        fun coerce(
            brightness: Int,
            contrast: Int,
            saturation: Int,
            hue: Int
        ): Correction = Correction(
            brightness = brightness.coerceIn(-100, 100),
            contrast = contrast.coerceIn(-100, 100),
            saturation = saturation.coerceIn(-100, 100),
            hue = hue.coerceIn(-180, 180)
        )
    }
}
