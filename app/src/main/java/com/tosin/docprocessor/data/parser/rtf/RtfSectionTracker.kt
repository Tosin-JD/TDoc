package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.Units
import com.tosin.docprocessor.domain.document.model.style.PageMargins
import com.tosin.docprocessor.domain.document.model.style.PageOrientation
import com.tosin.docprocessor.domain.document.model.style.PageStyle
import com.tosin.docprocessor.domain.document.model.style.SectionStyle

/**
 * Tracks the section properties declared between `\sect` boundaries (values are
 * RTF native twips) and converts them into a [SectionStyle] on `\sect`.
 */
internal class RtfSectionTracker {

    private var widthTwips: Int? = null
    private var heightTwips: Int? = null
    private var landscape = false
    private var marginLeft: Int? = null
    private var marginRight: Int? = null
    private var marginTop: Int? = null
    private var marginBottom: Int? = null
    private var marginHeader: Int? = null
    private var marginFooter: Int? = null
    private var gutter: Int? = null
    private var columns: Int? = null

    /** Section geometry control words; `\sect` itself is dispatched separately. */
    val words: Set<String> = setOf(
        "pgwsxn", "paperw", "pghsxn", "paperh", "landscape", "portrait",
        "margl", "marglsxn", "margr", "margrsxn", "margt", "margtsxn",
        "margb", "margbsxn", "headery", "headerysxn", "headerrsxn",
        "footery", "footerysxn", "footerrsxn", "gutter", "cols", "sectd",
        "sbkpage", "sbkcol", "sbkeven", "sbkodd"
    )

    fun onWord(name: String, arg: Int?) {
        when (name) {
            "pgwsxn", "paperw" -> widthTwips = arg
            "pghsxn", "paperh" -> heightTwips = arg
            "landscape" -> landscape = true
            "portrait" -> landscape = false
            "margl", "marglsxn" -> marginLeft = arg
            "margr", "margrsxn" -> marginRight = arg
            "margt", "margtsxn" -> marginTop = arg
            "margb", "margbsxn" -> marginBottom = arg
            "headery", "headerysxn", "headerrsxn" -> marginHeader = arg
            "footery", "footerysxn", "footerrsxn" -> marginFooter = arg
            "gutter" -> gutter = arg
            "cols" -> columns = arg
            "sectd" -> reset()
            else -> Unit // \sbkpage/\sbkcol/\sbkeven/\sbkodd: recognised, not modelled
        }
    }

    /**
     * Emits a section break for the body flow only; header/footer and note
     * stories ignore `\sect`.
     */
    fun emitSectionBreak(frame: Frame, state: RtfDocumentState, bodyFlow: RtfFlowBuilder) {
        if (frame.sink !== bodyFlow) return
        val style = SectionStyle(
            index = state.sections.size,
            page = PageStyle(
                widthPoints = Units.twipsToPoints(widthTwips),
                heightPoints = Units.twipsToPoints(heightTwips),
                orientation = if (landscape) PageOrientation.LANDSCAPE else null,
                margins = PageMargins(
                    topPoints = Units.twipsToPoints(marginTop),
                    rightPoints = Units.twipsToPoints(marginRight),
                    bottomPoints = Units.twipsToPoints(marginBottom),
                    leftPoints = Units.twipsToPoints(marginLeft),
                    headerPoints = Units.twipsToPoints(marginHeader),
                    footerPoints = Units.twipsToPoints(marginFooter),
                    gutterPoints = Units.twipsToPoints(gutter)
                ),
                columns = columns
            )
        )
        state.sections += style
        bodyFlow.sectionBreak(style)
        reset()
    }

    private fun reset() {
        widthTwips = null; heightTwips = null; landscape = false
        marginLeft = null; marginRight = null; marginTop = null
        marginBottom = null; marginHeader = null; marginFooter = null
        gutter = null; columns = null
    }
}
