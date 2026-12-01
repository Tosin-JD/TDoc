package com.tosin.docprocessor.data.parser.docx.opc

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.docx.DocxPackage
import org.w3c.dom.Document

/**
 * Reader for an Open Packaging Conventions (OPC) container: content types,
 * relationship graph and part access. Main-document discovery uses the root
 * relationships rather than a hard-coded path.
 */
class OpcPackage private constructor(
    val entries: Map<String, ByteArray>,
    val contentTypes: ContentTypes,
    val rootRelationships: Map<String, DocxPackage.Relationship>
) {

    private val docxPackage = DocxPackage.from(entries)

    fun part(path: String): ByteArray? = entries[path]

    fun document(path: String): Document? = runCatching { docxPackage.xml(path)!! }.getOrNull()

    fun relationshipsFor(part: String): Map<String, DocxPackage.Relationship> =
        docxPackage.relationshipDetailsFor(part)

    fun mainDocumentPart(): String? {
        val candidate = rootRelationships.values.firstOrNull {
            it.type?.substringAfterLast('/')?.equals("officeDocument", ignoreCase = true) == true
        }?.target
        if (candidate != null && entries.containsKey(candidate)) return candidate
        return entries.keys.firstOrNull { contentTypes.isMainDocument(it) }
            ?: entries.keys.firstOrNull { it.equals("word/document.xml", ignoreCase = true) }
    }

    fun partByRelationshipType(part: String, typeSuffix: String): String? =
        relationshipsFor(part).values.firstOrNull {
            it.type?.substringAfterLast('/')?.equals(typeSuffix, ignoreCase = true) == true && !it.isExternal
        }?.target

    fun partsByRelationshipType(part: String, typeSuffix: String): List<String> =
        relationshipsFor(part).values.filter {
            it.type?.substringAfterLast('/')?.equals(typeSuffix, ignoreCase = true) == true && !it.isExternal
        }.map { it.target }

    companion object {
        fun parse(entries: Map<String, ByteArray>, diagnostics: DiagnosticsCollector): OpcPackage {
            val contentTypes = ContentTypes.parse(entries["[Content_Types].xml"])
            if (entries["[Content_Types].xml"] == null) {
                diagnostics.warning("package", "Missing [Content_Types].xml", "[Content_Types].xml")
            }
            val docxPackage = DocxPackage.from(entries)
            val rootRelationships = if (entries.containsKey("_rels/.rels")) {
                docxPackage.relationshipDetailsFor("")
            } else {
                diagnostics.warning("package", "Missing root relationships (_rels/.rels)", "_rels/.rels")
                emptyMap()
            }
            return OpcPackage(entries, contentTypes, rootRelationships)
        }

        /**
         * E-03: Lazy-loads OPC parts on demand from a backing [loader] (e.g. a
         * [java.util.zip.ZipFile]) instead of eagerly holding all raw
         * [ByteArray] entries in memory simultaneously.
         */
        fun parseLazy(
            entryNames: Set<String>,
            loader: (String) -> ByteArray?,
            diagnostics: DiagnosticsCollector
        ): OpcPackage {
            val lazyMap = object : AbstractMap<String, ByteArray>() {
                private val cache = mutableMapOf<String, ByteArray>()
                override val entries: Set<Map.Entry<String, ByteArray>>
                    get() = entryNames.mapNotNull { name ->
                        get(name)?.let { java.util.AbstractMap.SimpleImmutableEntry(name, it) }
                    }.toSet()

                override fun containsKey(key: String): Boolean = key in entryNames

                override fun get(key: String): ByteArray? {
                    if (key !in entryNames) return null
                    return cache[key] ?: loader(key)?.also { cache[key] = it }
                }
            }
            return parse(lazyMap, diagnostics)
        }
    }
}
