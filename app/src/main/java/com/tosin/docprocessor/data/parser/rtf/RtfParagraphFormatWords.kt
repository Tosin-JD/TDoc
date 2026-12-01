package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.style.TextAlignment

/**
 * Paragraph-formatting and list control words. Ignored-but-recognised words
 * (`\tx`, table padding, …) are members of [WORDS] and return true so the
 * dispatcher does not fall through to the generic warning path.
 */
internal class RtfParagraphFormatWords(
    private val listMarkers: RtfListMarkerFactory
) {

    fun apply(name: String, arg: Int?, frame: Frame): Boolean = when (name) {
        "ql" -> {
            frame.paraProps = frame.paraProps.copy(alignment = TextAlignment.START); true
        }

        "qc" -> {
            frame.paraProps = frame.paraProps.copy(alignment = TextAlignment.CENTER); true
        }

        "qr" -> {
            frame.paraProps = frame.paraProps.copy(alignment = TextAlignment.END); true
        }

        "qj" -> {
            frame.paraProps = frame.paraProps.copy(alignment = TextAlignment.JUSTIFIED); true
        }

        "qd" -> {
            frame.paraProps = frame.paraProps.copy(alignment = TextAlignment.DISTRIBUTED); true
        }

        "li" -> {
            frame.paraProps = frame.paraProps.copy(indentLeftTwips = arg); true
        }

        "ri" -> {
            frame.paraProps = frame.paraProps.copy(indentRightTwips = arg); true
        }

        "fi" -> {
            frame.paraProps = frame.paraProps.copy(firstLineTwips = arg); true
        }

        "sa" -> {
            frame.paraProps = frame.paraProps.copy(spaceAfterTwips = arg); true
        }

        "sb" -> {
            frame.paraProps = frame.paraProps.copy(spaceBeforeTwips = arg); true
        }

        "sl" -> {
            frame.paraProps = frame.paraProps.copy(lineSpacingTwips = arg); true
        }

        "slmult" -> {
            frame.paraProps = frame.paraProps.copy(lineSpacingMult = arg); true
        }

        "keepn" -> {
            frame.paraProps = frame.paraProps.copy(keepNext = arg != 0); true
        }

        "keep" -> {
            frame.paraProps = frame.paraProps.copy(keepLines = arg != 0); true
        }

        "pagebb" -> {
            frame.paraProps = frame.paraProps.copy(pageBreakBefore = arg != 0); true
        }

        "widowctl" -> {
            frame.paraProps = frame.paraProps.copy(widowControl = arg != 0); true
        }

        "ilvl" -> {
            frame.paraProps = frame.paraProps.copy(listLevel = arg); true
        }

        "pn" -> {
            frame.paraProps = frame.paraProps.copy(
                listLevel = frame.paraProps.listLevel ?: 0,
                listBullet = false
            ); true
        }

        "pnlvlblt" -> {
            frame.paraProps = frame.paraProps.copy(
                listLevel = arg ?: (frame.paraProps.listLevel ?: 0),
                listBullet = true
            ); true
        }

        "pnf" -> {
            frame.paraProps = frame.paraProps.copy(listFormat = arg); true
        }

        "pnstart" -> {
            listMarkers.onStartPending(frame.paraProps.listLevel ?: 0, arg); true
        }

        "tx", "sbasedon", "pncard", "pndec", "pnglide", "pnindent",
        "pntxta", "pntxtb", "itap", "trpaddl", "trpaddd", "trgaph" -> true

        else -> false
    }

    companion object {
        val WORDS: Set<String> = setOf(
            "ql", "qc", "qr", "qj", "qd", "li", "ri", "fi", "sa", "sb", "sl",
            "slmult", "keepn", "keep", "pagebb", "widowctl", "ilvl", "pn",
            "pnlvlblt", "pnf", "pnstart", "tx", "sbasedon", "pncard", "pndec",
            "pnglide", "pnindent", "pntxta", "pntxtb", "itap", "trpaddl",
            "trpaddd", "trgaph"
        )
    }
}
