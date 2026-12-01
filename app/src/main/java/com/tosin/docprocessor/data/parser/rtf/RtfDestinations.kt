package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant

/** One RTF group frame: property snapshot plus the sink its content routes to. */
internal class Frame(
    val parent: Frame?,
    var sink: RtfSink?,
    var charProps: RtfCharProps,
    var paraProps: RtfParaProps,
    var dest: Dest,
    var pendingStar: Boolean = false,
    var onPop: (() -> Unit)? = null
)

internal sealed interface Dest {
    data object PENDING : Dest
    data object NORMAL : Dest
    data object FONTBL : Dest
    data object COLORTBL : Dest
    data object STYLESHEET : Dest
    data object INFO : Dest
    data object FIELD : Dest
    data object FLDINST : Dest
    data object FLDRSLT : Dest
    data object ANNOTATION : Dest
    data object ANNOTATION_AUTHOR : Dest
    data object ANNOTATION_ID : Dest
    data class HEADER(val kind: HeaderFooterKind, val variant: HeaderFooterVariant) : Dest
    data class FOOTER(val kind: HeaderFooterKind, val variant: HeaderFooterVariant) : Dest
    data class FOOTNOTE(val noteKind: NoteKind) : Dest
    data object PICT : Dest
    data object SHPPICT : Dest
    data object OBJECT : Dest
    data object SHP : Dest
    data object SHPTXT : Dest
    data object NONSHPPICT : Dest
    data object IGNORABLE : Dest
    data object QUIET : Dest
}

/**
 * Pure name → [Dest] mapping. Star-destination (`\*`) fallback is applied by
 * the caller because it depends on the frame's pending state.
 */
internal fun classifyDest(name: String): Dest? = when (name) {
    "fonttbl" -> Dest.FONTBL
    "colortbl" -> Dest.COLORTBL
    "info" -> Dest.INFO
    "header" -> Dest.HEADER(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT)
    "headerf" -> Dest.HEADER(HeaderFooterKind.HEADER, HeaderFooterVariant.FIRST)
    "headerl" -> Dest.HEADER(HeaderFooterKind.HEADER, HeaderFooterVariant.EVEN)
    "headerr" -> Dest.HEADER(HeaderFooterKind.HEADER, HeaderFooterVariant.DEFAULT)
    "footer" -> Dest.FOOTER(HeaderFooterKind.FOOTER, HeaderFooterVariant.DEFAULT)
    "footerf" -> Dest.FOOTER(HeaderFooterKind.FOOTER, HeaderFooterVariant.FIRST)
    "footerl" -> Dest.FOOTER(HeaderFooterKind.FOOTER, HeaderFooterVariant.EVEN)
    "footerr" -> Dest.FOOTER(HeaderFooterKind.FOOTER, HeaderFooterVariant.DEFAULT)
    "footnote" -> Dest.FOOTNOTE(NoteKind.FOOTNOTE)
    "endnote" -> Dest.FOOTNOTE(NoteKind.ENDNOTE)
    "annotation" -> Dest.ANNOTATION
    "field" -> Dest.FIELD
    "fldinst" -> Dest.FLDINST
    "fldrslt" -> Dest.FLDRSLT
    "atnauthor" -> Dest.ANNOTATION_AUTHOR
    "atnid" -> Dest.ANNOTATION_ID
    "pict" -> Dest.PICT
    "shppict" -> Dest.SHPPICT
    "object" -> Dest.OBJECT
    "shp" -> Dest.SHP
    "shptxt" -> Dest.SHPTXT
    "nonshppict" -> Dest.NONSHPPICT
    "stylesheet" -> Dest.STYLESHEET
    "listtable", "listoverridetable", "pnseclvl", "latentstyles",
    "colorschememapping", "themedata", "datastorage", "filetbl", "keycode",
    "userprops", "xmlnstbl", "generator", "private", "mmath", "revtbl",
    "rsidtbl"
        -> Dest.QUIET

    else -> null
}
