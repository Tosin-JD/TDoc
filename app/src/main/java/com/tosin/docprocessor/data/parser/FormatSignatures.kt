package com.tosin.docprocessor.data.parser

import com.tosin.docprocessor.data.parser.rtf.RtfDocumentParser

/**
 * Byte-level and payload-level sniff predicates used by [DocumentFormatResolver].
 *
 * These look only at bounded prefixes of untrusted input; authoritative
 * decisions (MIME entries inside packages) are made by the resolver.
 */
internal object FormatSignatures {

    /**
     * True when [bytes] contains the `%PDF-` header within the first
     * [FormatMimeTable.PDF_SCAN_LENGTH] bytes. Tolerates a leading BOM/whitespace/junk prefix,
     * mirroring Acrobat's detection.
     */
    fun isPdfPackage(bytes: ByteArray): Boolean {
        val needle = FormatMimeTable.PDF_MAGIC.toByteArray(Charsets.US_ASCII)
        val limit = minOf(bytes.size, FormatMimeTable.PDF_SCAN_LENGTH)
        if (limit < needle.size) return false
        outer@ for (start in 0..limit - needle.size) {
            for (j in needle.indices) {
                if (bytes[start + j] != needle[j]) continue@outer
            }
            return true
        }
        return false
    }

    /**
     * True when [bytes] begins (after optional BOM/whitespace) with the RTF
     * signature `{"\rtf`. Only the leading bytes are inspected.
     */
    fun isRtfPackage(bytes: ByteArray): Boolean =
        RtfDocumentParser.hasRtfSignature(bytes)

    /**
     * True when [bytes] begins (after optional BOM/whitespace, `<?xml …?>`
     * processing instructions, and comments) with an HTML document prolog:
     * `<!doctype html`, `<html`, `<head`, or `<body` (case-insensitive).
     * Only the leading bytes are inspected; charset detection is left to the
     * parser, so UTF-16 documents simply won't match here and rely on
     * extension/MIME claims instead.
     */
    fun isHtmlPackage(bytes: ByteArray): Boolean {
        val head = String(
            bytes.copyOfRange(0, minOf(bytes.size, FormatMimeTable.HTML_SNIFF_LENGTH)),
            Charsets.UTF_8
        )
        var s = head.trimStart { it <= ' ' || it == '\uFEFF' }
        // Skip leading processing instructions and comments.
        while (true) {
            when {
                s.startsWith("<?") -> {
                    val end = s.indexOf("?>")
                    if (end < 0) return false
                    s = s.substring(end + 2).trimStart { it <= ' ' }
                }
                s.startsWith("<!--") -> {
                    val end = s.indexOf("-->")
                    if (end < 0) return false
                    s = s.substring(end + 3).trimStart { it <= ' ' }
                }
                else -> break
            }
        }
        val lower = s.lowercase()
        return FormatMimeTable.HTML_SIGNATURE_PREFIXES.any { prefix ->
            lower.startsWith(prefix) &&
                (lower.length == prefix.length ||
                    lower[prefix.length].isWhitespace() ||
                    lower[prefix.length] == '>' || lower[prefix.length] == '/')
        }
    }

    /** True when [magic] is a ZIP local-header (or empty/archive) signature. */
    fun isZipPackage(magic: ByteArray): Boolean =
        magic.size >= 4 &&
            magic[0] == 'P'.code.toByte() &&
            magic[1] == 'K'.code.toByte() &&
            ((magic[2] == 3.toByte() && magic[3] == 4.toByte()) ||
                (magic[2] == 5.toByte() && magic[3] == 6.toByte()) ||
                (magic[2] == 7.toByte() && magic[3] == 8.toByte()))

    /**
     * ODF layout heuristic for packages whose `mimetype` entry is missing or
     * unreadable: `content.xml` together with any other ODF part (`styles.xml`,
     * the manifest, or the `mimetype` entry itself) is distinctive enough to
     * classify as an ODT candidate.
     */
    fun hasOdfStructure(entries: Set<String>): Boolean {
        val names = entries.map { it.lowercase() }.toSet()
        return names.contains(FormatMimeTable.ODF_CONTENT_PART) &&
            (names.contains(FormatMimeTable.ODF_STYLES_PART) ||
                names.contains(FormatMimeTable.ODF_MANIFEST_PART) ||
                names.contains(FormatMimeTable.ODF_MIMETYPE_ENTRY))
    }
}
