package com.tosin.docprocessor.data.parser.odt

import org.w3c.dom.Element

class OdtStyleParser {

    private val textNs = "urn:oasis:names:tc:opendocument:xmlns:text:1.0"
    private val styleNs = "urn:oasis:names:tc:opendocument:xmlns:style:1.0"
    private val foNs = "urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"

    /**
     * Maps style names to their formatting properties.
     */
    fun parseStyles(documents: List<Element>): Map<String, StyleProperties> {
        val styles = mutableMapOf<String, StyleProperties>()

        // Common styles live in styles.xml; automatic styles in content.xml
        // are document-local and deliberately win when names overlap.
        documents.forEach { doc ->
            val styleNodes = doc.getElementsByTagNameNS(styleNs, "style")
            for (i in 0 until styleNodes.length) {
                val styleElement = styleNodes.item(i) as? Element ?: continue
                val name = styleElement.getAttributeNS(styleNs, "name")
                if (name.isNotEmpty()) {
                    styles[name] = parseStyleProperties(styleElement)
                }
            }
        }
        return styles
    }

    private fun parseStyleProperties(styleElement: Element): StyleProperties {
        var isBold = false
        var isItalic = false
        var isUnderline = false
        var color: String? = null
        var fontSize: Float? = null

        val textPropNodes = styleElement.getElementsByTagNameNS(styleNs, "text-properties")
        if (textPropNodes.length > 0) {
            val props = textPropNodes.item(0) as Element
            isBold = props.getAttributeNS(foNs, "font-weight") == "bold"
            isItalic = props.getAttributeNS(foNs, "font-style") == "italic"
            isUnderline = props.hasAttributeNS(styleNs, "text-underline-style")
            // Keep the raw ODF colour token (`#hex`, `rgb()`, named colour);
            // `auto`/`transparent` mean "no authored colour". Downstream
            // DocumentTextColorResolver normalises every accepted form.
            color = props.getAttributeNS(foNs, "color").takeIf {
                it.isNotBlank() &&
                    !it.equals("auto", true) &&
                    !it.equals("transparent", true)
            }
            fontSize = props.getAttributeNS(foNs, "font-size").removeSuffix("pt").toFloatOrNull()
        }

        var alignment: String? = null
        var dropCap = false
        var dropCapLength: String? = null
        val paraPropNodes = styleElement.getElementsByTagNameNS(styleNs, "paragraph-properties")
        if (paraPropNodes.length > 0) {
            val props = paraPropNodes.item(0) as Element
            alignment = props.getAttributeNS(foNs, "text-align")
            dropCap = props.getAttributeNS(styleNs, "drop-cap").equals("true", ignoreCase = true)
            dropCapLength = props.getAttributeNS(styleNs, "drop-cap-length").takeIf { it.isNotBlank() }
        }

        return StyleProperties(isBold, isItalic, isUnderline, color, fontSize, alignment, dropCap, dropCapLength)
    }

    data class StyleProperties(
        val isBold: Boolean = false,
        val isItalic: Boolean = false,
        val isUnderline: Boolean = false,
        val color: String? = null,
        val fontSize: Float? = null,
        val alignment: String? = null,
        val dropCap: Boolean = false,
        val dropCapLength: String? = null
    )
}
