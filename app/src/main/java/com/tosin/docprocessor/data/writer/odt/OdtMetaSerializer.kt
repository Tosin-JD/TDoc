package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.ParsedDocument

/** Emits `meta.xml`. Pure JVM logic. */
internal object OdtMetaSerializer {

    fun serialize(document: ParsedDocument, support: OdtXmlSupport): String {
        val meta = document.metadata
        return """<?xml version="1.0" encoding="UTF-8"?>
            <office:document-meta xmlns:office="${OdtPackageConstants.OFFICE_NS}"
              xmlns:meta="urn:oasis:names:tc:opendocument:xmlns:meta:1.0"
              xmlns:dc="http://purl.org/dc/elements/1.1/"
              xmlns:dcterms="http://purl.org/dc/terms/"
              office:version="1.2"><office:meta>
              <meta:generator>TDoc</meta:generator>
              ${meta.title?.let { "<dc:title>${support.text(it)}</dc:title>" }.orEmpty()}
              ${meta.subject?.let { "<dc:subject>${support.text(it)}</dc:subject>" }.orEmpty()}
              ${meta.description?.let { "<dc:description>${support.text(it)}</dc:description>" }.orEmpty()}
              ${meta.creator?.let { "<dc:creator>${support.text(it)}</dc:creator>" }.orEmpty()}
              ${meta.language?.let { "<dc:language>${support.text(it)}</dc:language>" }.orEmpty()}
              ${meta.keywords.joinToString("") { "<meta:keyword>${support.text(it)}</meta:keyword>" }}
              ${meta.created?.let { "<meta:creation-date>${support.text(it)}</meta:creation-date>" }.orEmpty()}
              ${meta.modified?.let { "<dc:date>${support.text(it)}</dc:date>" }.orEmpty()}
              ${meta.revision?.let { "<meta:editing-cycles>${support.text(it)}</meta:editing-cycles>" }.orEmpty()}
              ${userDefinedProperty("category", meta.category, support)}
              ${userDefinedProperty("contentStatus", meta.contentStatus, support)}
              ${userDefinedProperty("company", meta.company, support)}
              ${userDefinedProperty("template", meta.template, support)}
              ${userDefinedProperty("lastModifiedBy", meta.lastModifiedBy, support)}
              ${
            meta.userDefined.entries.sortedBy { it.key }.joinToString("") { (name, value) ->
                "<meta:user-defined meta:name=\"${support.attr(name)}\">${support.text(value)}</meta:user-defined>"
            }
        }
            </office:meta></office:document-meta>""".trimIndent()
    }

    private fun userDefinedProperty(name: String, value: String?, support: OdtXmlSupport): String =
        value?.let {
            "<meta:user-defined meta:name=\"${support.attr(name)}\">${support.text(it)}</meta:user-defined>"
        }.orEmpty()
}
