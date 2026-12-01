package com.tosin.docprocessor.data.writer.common

internal object XmlSerializerSupport {
    /** Throws if [xml] is not well-formed. */
    fun validate(xml: String) {
        PackageXmlParser.parse(xml.toByteArray(Charsets.UTF_8))
    }
}
