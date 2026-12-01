package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.ParsedDocument

/** Emits `settings.xml`, or null when every setting is at its default. */
internal object OdtSettingsSerializer {

    fun serialize(document: ParsedDocument, support: OdtXmlSupport): String? {
        val settings = document.settings
        val items = buildString {
            settings.protectionMode?.let {
                append("""<config:config-item config:name="ProtectionMode">${support.text(it)}</config:config-item>""")
            }
            if (settings.isProtected) {
                append("""<config:config-item config:name="Protected">true</config:config-item>""")
            }
            if (settings.trackChanges) {
                append("""<config:config-item config:name="TrackChanges">true</config:config-item>""")
            }
            if (settings.evenAndOddHeaders) {
                append("""<config:config-item config:name="EvenAndOddHeaders">true</config:config-item>""")
            }
            settings.defaultTabStopPoints?.let {
                append("""<config:config-item config:name="DefaultTabStop">${support.decimal(it)}</config:config-item>""")
            }
            settings.view.entries.sortedBy { it.key }.forEach { (key, value) ->
                append("""<config:config-item config:name="View.${support.attr(key)}">${support.text(value)}</config:config-item>""")
            }
        }
        if (items.isEmpty()) return null
        return """<?xml version="1.0" encoding="UTF-8"?>
            <office:document-settings xmlns:office="${OdtPackageConstants.OFFICE_NS}"
              xmlns:config="urn:oasis:names:tc:opendocument:xmlns:config:1.0"
              office:version="1.2"><office:settings>
              <config:config-item-set config:name="com.tosin.docprocessor">$items</config:config-item-set>
            </office:settings></office:document-settings>""".trimIndent()
    }
}
