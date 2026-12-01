package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign

/**
 * Character-formatting control words (`\b`, `\fs`, `\cf`, …). Each entry in
 * [WORDS] is handled here; the dispatcher only forwards known names.
 */
internal class RtfCharFormatWords {

    fun apply(name: String, arg: Int?, frame: Frame, state: RtfDocumentState): Boolean =
        when (name) {
            "b" -> {
                frame.charProps = frame.charProps.copy(bold = arg != 0); true
            }

            "i" -> {
                frame.charProps = frame.charProps.copy(italic = arg != 0); true
            }

            "ul" -> {
                frame.charProps = frame.charProps.copy(underline = UnderlineKind.SINGLE); true
            }

            "ulnone" -> {
                frame.charProps = frame.charProps.copy(underline = UnderlineKind.NONE); true
            }

            "ulc" -> {
                frame.charProps = frame.charProps.copy(underlineColorIndex = arg); true
            }

            "uldash", "uldashd" -> {
                frame.charProps = frame.charProps.copy(underline = UnderlineKind.DASHED); true
            }

            "uldot" -> {
                frame.charProps = frame.charProps.copy(underline = UnderlineKind.DOTTED); true
            }

            "ulwave" -> {
                frame.charProps = frame.charProps.copy(underline = UnderlineKind.WAVE); true
            }

            "uldb", "ulth", "ulw" -> {
                frame.charProps = frame.charProps.copy(underline = UnderlineKind.SINGLE); true
            }

            "strike" -> {
                frame.charProps = frame.charProps.copy(strike = arg != 0); true
            }

            "super" -> {
                frame.charProps = frame.charProps.copy(
                    verticalAlign = VerticalAlign.SUPERSCRIPT
                ); true
            }

            "sub" -> {
                frame.charProps = frame.charProps.copy(
                    verticalAlign = VerticalAlign.SUBSCRIPT
                ); true
            }

            "nosupersub" -> {
                frame.charProps = frame.charProps.copy(verticalAlign = null); true
            }

            "fs" -> {
                if (arg != null) {
                    frame.charProps = frame.charProps.copy(fontSizeHalfPoints = arg)
                }
                true
            }

            "f" -> {
                if (arg != null) {
                    if (state.fonts.isNotEmpty() && arg !in state.fonts) {
                        state.warnOnce(
                            "font$arg",
                            "Font index \\f$arg not in \\fonttbl; ignored."
                        )
                    } else if (state.fonts.isEmpty()) {
                        state.warnOnce(
                            "nofonttbl",
                            "No \\fonttbl found; font selections ignored."
                        )
                    }
                    frame.charProps = frame.charProps.copy(fontIndex = arg)
                }
                true
            }

            "cf" -> {
                if (arg != null && state.colors.isNotEmpty() && arg >= state.colors.size) {
                    state.warnOnce(
                        "cf$arg",
                        "Colour index \\cf$arg out of \\colortbl range; ignored."
                    )
                }
                frame.charProps = frame.charProps.copy(colorIndex = arg)
                true
            }

            "cb" -> {
                frame.charProps = frame.charProps.copy(shadingColorIndex = arg); true
            }

            "highlight" -> {
                if ((arg ?: 0) > 16) {
                    state.warnOnce(
                        "hl$arg",
                        "\\highlight$arg outside the 16-colour palette; ignored."
                    )
                }
                frame.charProps = frame.charProps.copy(highlightIndex = arg); true
            }

            "rtlch" -> {
                frame.charProps = frame.charProps.copy(rightToLeft = true); true
            }

            "ltrch" -> {
                frame.charProps = frame.charProps.copy(rightToLeft = false); true
            }

            "caps" -> {
                frame.charProps = frame.charProps.copy(caps = arg != 0); true
            }

            "scaps" -> {
                frame.charProps = frame.charProps.copy(smallCaps = arg != 0); true
            }

            "v" -> {
                frame.charProps = frame.charProps.copy(hidden = arg != 0); true
            }

            "expnd" -> {
                frame.charProps = frame.charProps.copy(
                    letterSpacingPoints = arg?.let { it / 20.0 }
                ); true
            }

            else -> false
        }

    companion object {
        val WORDS: Set<String> = setOf(
            "b", "i", "ul", "ulnone", "ulc", "uldash", "uldashd", "uldot", "ulwave",
            "uldb", "ulth", "ulw", "strike", "super", "sub", "nosupersub", "fs", "f",
            "cf", "cb", "highlight", "rtlch", "ltrch", "caps", "scaps", "v", "expnd"
        )
    }
}
