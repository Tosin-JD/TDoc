package com.tosin.docprocessor.data.writer

import com.tosin.docprocessor.data.writer.docx.DocxDocumentWriter
import com.tosin.docprocessor.data.writer.html.HtmlDocumentWriter
import com.tosin.docprocessor.data.writer.odt.OdtDocumentWriter
import com.tosin.docprocessor.data.writer.rtf.RtfDocumentWriter
import com.tosin.docprocessor.data.writer.txt.TxtDocumentWriter
import com.tosin.docprocessor.domain.model.MimeTypes
import javax.inject.Inject

class WriterFactory @Inject constructor(
    private val docxWriter: DocxDocumentWriter,
    private val odtWriter: OdtDocumentWriter,
    private val rtfWriter: RtfDocumentWriter,
    private val htmlWriter: HtmlDocumentWriter,
    private val txtWriter: TxtDocumentWriter
) {
    fun createWriter(mimeType: String): DocumentWriter? = when (mimeType.lowercase()) {
        MimeTypes.DOCX -> docxWriter
        MimeTypes.ODT -> odtWriter
        MimeTypes.RTF, "text/rtf", "application/x-rtf" -> rtfWriter
        MimeTypes.HTML, "application/xhtml+xml" -> htmlWriter
        MimeTypes.PLAIN_TEXT, MimeTypes.MARKDOWN -> txtWriter
        else -> null
    }
}
