package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.writer.common.XmlTextSanitizer
import com.tosin.docprocessor.domain.document.model.ParsedDocument

/** Serializes OPC metadata parts: content types, relationships and document properties. */
internal object DocxPackageMetadata {

    /** Builds `[Content_Types].xml` for generated and preserved parts. */
    fun contentTypes(
        mediaPaths: List<String>,
        hasNumbering: Boolean,
        hasAppProperties: Boolean,
        hasCustomProperties: Boolean,
        opaqueOverrides: List<String>,
        opaqueDefaultExtensions: List<String>,
        headerFooterPaths: List<String>,
        hasSettings: Boolean,
        hasFootnotes: Boolean,
        hasEndnotes: Boolean
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>""")
        mediaPaths.map { it.substringAfterLast('.') }.distinct().forEach { extension ->
            val mime = DocxPackageResources.mimeType(extension)
            append("""<Default Extension="$extension" ContentType="$mime"/>""")
        }
        opaqueDefaultExtensions.distinct().forEach { extension ->
            append("""<Default Extension="$extension" ContentType="${DocxPackageResources.mimeTypeForExtension(extension)}"/>""")
        }
        append("""<Override PartName="/word/document.xml" ContentType="${DocxPackageConstants.MAIN_TYPE}"/><Override PartName="/word/styles.xml" ContentType="${DocxPackageConstants.STYLES_TYPE}"/>""")
        append("""<Override PartName="/word/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>""")
        append("""<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>""")
        if (hasNumbering) append("""<Override PartName="/word/numbering.xml" ContentType="${DocxPackageConstants.NUMBERING_TYPE}"/>""")
        if (hasAppProperties) append("""<Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>""")
        if (hasCustomProperties) append("""<Override PartName="/docProps/custom.xml" ContentType="application/vnd.openxmlformats-officedocument.custom-properties+xml"/>""")
        headerFooterPaths.forEach { path ->
            val contentType = if (path.contains("header")) {
                "application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"
            } else {
                "application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"
            }
            append("""<Override PartName="/$path" ContentType="$contentType"/>""")
        }
        if (hasSettings) append("""<Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/>""")
        if (hasFootnotes) append("""<Override PartName="/word/footnotes.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footnotes+xml"/>""")
        if (hasEndnotes) append("""<Override PartName="/word/endnotes.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.endnotes+xml"/>""")
        opaqueOverrides.forEach { append(it) }
        append("</Types>")
    }

    /** Builds package-level `_rels/.rels`. */
    fun rootRelationships(hasAppProperties: Boolean, hasCustomProperties: Boolean) = buildString {
        append(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
            <Relationship Id="rId1" Type="${DocxPackageConstants.DOCUMENT_REL}" Target="word/document.xml"/>
            <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>"""
        )
        var nextId = 3
        if (hasAppProperties) {
            append("""<Relationship Id="rId$nextId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>""")
            nextId++
        }
        if (hasCustomProperties) {
            append("""<Relationship Id="rId$nextId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/custom-properties" Target="docProps/custom.xml"/>""")
        }
        append(
            """
            </Relationships>"""
        )
    }.trimIndent()

    /** Builds `docProps/core.xml` from document metadata. */
    fun coreProperties(document: ParsedDocument): String {
        val metadata = document.metadata
        fun element(name: String, value: String?) =
            value?.let { "<dc:$name>${XmlTextSanitizer.escapeText(it)}</dc:$name>" }.orEmpty()

        fun cpElement(name: String, value: String?) =
            value?.let { "<cp:$name>${XmlTextSanitizer.escapeText(it)}</cp:$name>" }.orEmpty()

        fun dateElement(name: String, value: String?) =
            value?.let {
                "<dcterms:$name xsi:type=\"dcterms:W3CDTF\">${XmlTextSanitizer.escapeText(it)}</dcterms:$name>"
            }.orEmpty()
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties"
              xmlns:dc="http://purl.org/dc/elements/1.1/"
              xmlns:dcterms="http://purl.org/dc/terms/"
              xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
              ${element("title", metadata.title)}${element("subject", metadata.subject)}
              ${element("creator", metadata.creator)}${element("description", metadata.description)}
              ${element("language", metadata.language)}
              ${
            metadata.keywords.takeIf { it.isNotEmpty() }
                ?.let { "<cp:keywords>${XmlTextSanitizer.escapeText(it.joinToString(", "))}</cp:keywords>" }.orEmpty()
        }
              ${cpElement("lastModifiedBy", metadata.lastModifiedBy)}
              ${cpElement("category", metadata.category)}
              ${cpElement("contentStatus", metadata.contentStatus)}
              ${cpElement("revision", metadata.revision)}
              ${dateElement("created", metadata.created)}
              ${dateElement("modified", metadata.modified)}
            </cp:coreProperties>""".trimIndent()
    }

    /** Builds `docProps/app.xml` when extended application properties are present. */
    fun appProperties(document: ParsedDocument): String {
        val metadata = document.metadata
        fun element(name: String, value: String?) =
            value?.let { "<$name>${XmlTextSanitizer.escapeText(it)}</$name>" }.orEmpty()

        fun countElement(name: String, value: Int?) =
            value?.let { "<$name>$it</$name>" }.orEmpty()
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties"
              xmlns:vt="http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes">
              <Application>${
            XmlTextSanitizer.escapeText(
                "TDoc${
                    metadata.application?.let { " ($it)" }.orEmpty()
                }"
            )
        }</Application>
              ${element("Company", metadata.company)}
              ${element("Template", metadata.template)}
              ${countElement("Characters", metadata.characters)}
              ${countElement("Words", metadata.words)}
              ${countElement("Pages", metadata.pages)}
              ${countElement("Paragraphs", metadata.paragraphs)}
            </Properties>""".trimIndent()
    }

    /** Builds `docProps/custom.xml` with user-defined properties sorted by name. */
    fun customProperties(document: ParsedDocument): String {
        val properties = document.metadata.userDefined.entries
            .sortedBy { it.key }
            .mapIndexed { index, (name, value) ->
                """<property fmtid="{D5CDD505-2E9C-101B-9397-08002B2CF9AE}" pid="${index + 2}" name="${
                    XmlTextSanitizer.escapeAttribute(
                        name
                    )
                }"><vt:lpwstr>${XmlTextSanitizer.escapeText(value)}</vt:lpwstr></property>"""
            }
            .joinToString("")
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/custom-properties"
              xmlns:vt="http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes">
              $properties
            </Properties>""".trimIndent()
    }

    /** Builds `word/_rels/document.xml.rels` for styles, numbering, media and extra parts. */
    fun documentRelationships(
        media: Map<String, Pair<String, ByteArray>>,
        imageRelationshipIds: Map<String, String>,
        hasNumbering: Boolean,
        headerFooterParts: List<HfPart>,
        hasSettings: Boolean,
        hasFootnotes: Boolean,
        hasEndnotes: Boolean
    ) = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        append("""<Relationship Id="rId1" Type="${DocxPackageConstants.STYLES_REL}" Target="styles.xml"/>""")
        append("""<Relationship Id="rIdTheme" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>""")
        if (hasNumbering) append("""<Relationship Id="rId2" Type="${DocxPackageConstants.NUMBERING_REL}" Target="numbering.xml"/>""")
        media.forEach { (id, pair) ->
            val relationshipId = imageRelationshipIds[id] ?: return@forEach
            append(
                """<Relationship Id="$relationshipId" Type="${DocxPackageConstants.IMAGE_REL}" Target="${
                    pair.first.removePrefix(
                        "word/"
                    )
                }"/>"""
            )
        }
        headerFooterParts.forEach { part ->
            val type = if (part.isHeader) {
                DocxPackageConstants.HEADER_REL
            } else {
                DocxPackageConstants.FOOTER_REL
            }
            append("""<Relationship Id="${part.rId}" Type="$type" Target="${part.path.removePrefix("word/")}"/>""")
        }
        if (hasSettings) append("""<Relationship Id="rIdSettings" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/>""")
        if (hasFootnotes) append("""<Relationship Id="rIdFootnotes" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footnotes" Target="footnotes.xml"/>""")
        if (hasEndnotes) append("""<Relationship Id="rIdEndnotes" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/endnotes" Target="endnotes.xml"/>""")
        append("</Relationships>")
    }
}
