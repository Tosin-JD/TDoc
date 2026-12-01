package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant

/** A `w:headerReference`/`w:footerReference` resolved to a package rId. */
internal data class DocxHeaderFooterRef(
    val kind: HeaderFooterKind,
    val variant: HeaderFooterVariant,
    val relationshipId: String
)
