package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.StrikeKind
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON codec for the TDoc-native clipboard payload (WF-C16).
 *
 * Serializes [SelectionSerializer.ClipboardPayload] so copy→paste inside
 * TDoc round-trips every [TextSpan] field losslessly — properties the HTML
 * clipboard representation cannot express (shading, characterSpacing,
 * language, effects, hidden) survive. `org.json` is provided by Android at
 * runtime and by the `org.json:json` test dependency on the JVM.
 */
object SpanCodec {

    private const val MIME = "application/x-tdoc-selection"
    const val CLIP_MIME: String = MIME

    fun encode(payload: SelectionSerializer.ClipboardPayload): String =
        JSONObject()
            .put("v", 1)
            .put("plain", payload.plainText)
            .put("blocks", JSONArray().also { arr ->
                payload.blocks.forEach { block ->
                    arr.put(
                        JSONObject()
                            .put("elementId", block.elementId)
                            .put("kind", block.kind.name)
                            .put("text", block.text)
                            .put("headingLevel", block.headingLevel)
                            .put("spans", spansToJson(block.spans))
                            .putOpt("tableRows", tableRowsToJson(block.tableRows))
                    )
                }
            })
            .toString()

    /** Returns null on malformed input or unsupported schema version. */
    fun decode(json: String?): SelectionSerializer.ClipboardPayload? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(json)
            if (obj.optInt("v", -1) != 1) return null
            val blocks = mutableListOf<SelectionSerializer.Block>()
            val arr = obj.optJSONArray("blocks") ?: return null
            for (i in 0 until arr.length()) {
                val b = arr.getJSONObject(i)
                blocks += SelectionSerializer.Block(
                    elementId = b.optString("elementId"),
                    kind = runCatching {
                        DocumentSelection.Kind.valueOf(b.optString("kind"))
                    }.getOrDefault(DocumentSelection.Kind.PARAGRAPH_TEXT),
                    spans = jsonToSpans(b.optJSONArray("spans")),
                    text = b.optString("text"),
                    headingLevel = b.optInt("headingLevel", 0),
                    tableRows = jsonToTableRows(b.optJSONArray("tableRows"))
                )
            }
            if (blocks.isEmpty()) return null
            SelectionSerializer.ClipboardPayload(
                plainText = obj.optString("plain"),
                html = "",
                blocks = blocks
            )
        }.getOrNull()
    }

    private fun tableRowsToJson(rows: List<List<SelectionSerializer.TableCell>>?): JSONArray? {
        rows ?: return null
        return JSONArray().also { rowArr ->
            rows.forEach { row ->
                rowArr.put(
                    JSONArray().also { cellArr ->
                        row.forEach { cell ->
                            cellArr.put(
                                JSONObject()
                                    .put("text", cell.text)
                                    .put(
                                        "paragraphs",
                                        JSONArray().also { paraArr ->
                                            cell.paragraphs.forEach { spans ->
                                                paraArr.put(spansToJson(spans) ?: JSONArray())
                                            }
                                        }
                                    )
                            )
                        }
                    }
                )
            }
        }
    }

    private fun jsonToTableRows(arr: JSONArray?): List<List<SelectionSerializer.TableCell>>? {
        arr ?: return null
        val rows = mutableListOf<List<SelectionSerializer.TableCell>>()
        for (r in 0 until arr.length()) {
            val rowArr = arr.optJSONArray(r) ?: continue
            val cells = mutableListOf<SelectionSerializer.TableCell>()
            for (c in 0 until rowArr.length()) {
                val cellObj = rowArr.optJSONObject(c) ?: continue
                val paraArr = cellObj.optJSONArray("paragraphs")
                val paragraphs = mutableListOf<List<TextSpan>>()
                if (paraArr != null) {
                    for (p in 0 until paraArr.length()) {
                        paragraphs += jsonToSpans(paraArr.optJSONArray(p)).orEmpty()
                    }
                }
                cells += SelectionSerializer.TableCell(
                    paragraphs = paragraphs,
                    text = cellObj.optString("text")
                )
            }
            rows += cells
        }
        return rows
    }

    private fun spansToJson(spans: List<TextSpan>?): JSONArray? {
        spans ?: return null
        return JSONArray().also { arr ->
            spans.forEach { span ->
                arr.put(
                    JSONObject()
                        .put("text", span.text)
                        .put("isBold", span.isBold)
                        .put("isItalic", span.isItalic)
                        .put("isUnderline", span.isUnderline)
                        .putOpt("underlineKind", span.underlineKind?.name)
                        .putOpt("underlineColor", span.underlineColor)
                        .put("isStrikethrough", span.isStrikethrough)
                        .putOpt("strikeKind", span.strikeKind?.name)
                        .putOpt("strikeColor", span.strikeColor)
                        .put("isSuperscript", span.isSuperscript)
                        .put("isSubscript", span.isSubscript)
                        .put("isHidden", span.isHidden)
                        .putOpt("fontFamily", span.fontFamily)
                        .putOpt("fontHAnsi", span.fontHAnsi)
                        .putOpt("fontEastAsia", span.fontEastAsia)
                        .putOpt("fontComplexScript", span.fontComplexScript)
                        .putOpt("fontSize", span.fontSize)
                        .putOpt("color", span.color)
                        .putOpt("colorTheme", span.colorTheme)
                        .putOpt("colorThemeTint", span.colorThemeTint)
                        .putOpt("colorThemeShade", span.colorThemeShade)
                        .putOpt("highlightColor", span.highlightColor)
                        .putOpt("characterSpacing", span.characterSpacing)
                        .putOpt("kerningPoints", span.kerningPoints)
                        .putOpt("positionPoints", span.positionPoints)
                        .put("isRtl", span.isRtl)
                        .putOpt("language", span.language)
                        .put("hasShadow", span.hasShadow)
                        .put("hasOutline", span.hasOutline)
                        .put("isEmbossed", span.isEmbossed)
                        .put("isEngraved", span.isEngraved)
                        .put("isSmallCaps", span.isSmallCaps)
                        .put("isAllCaps", span.isAllCaps)
                        .putOpt("shading", span.shading?.let(::shadingToJson))
                        .putOpt("hyperlink", span.hyperlink?.let(::hyperlinkToJson))
                        .putOpt("characterStyleId", span.characterStyleId)
                        .putOpt("characterStyleName", span.characterStyleName)
                )
            }
        }
    }

    private fun jsonToSpans(arr: JSONArray?): List<TextSpan>? {
        arr ?: return null
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            TextSpan(
                text = o.optString("text"),
                isBold = o.optBoolean("isBold"),
                isItalic = o.optBoolean("isItalic"),
                isUnderline = o.optBoolean("isUnderline"),
                underlineKind = o.optString("underlineKind").takeIf { it.isNotEmpty() }
                    ?.let { runCatching { UnderlineKind.valueOf(it) }.getOrNull() },
                underlineColor = o.optString("underlineColor").takeIf { it.isNotEmpty() },
                isStrikethrough = o.optBoolean("isStrikethrough"),
                strikeKind = o.optString("strikeKind").takeIf { it.isNotEmpty() }
                    ?.let { runCatching { StrikeKind.valueOf(it) }.getOrNull() },
                strikeColor = o.optString("strikeColor").takeIf { it.isNotEmpty() },
                isSuperscript = o.optBoolean("isSuperscript"),
                isSubscript = o.optBoolean("isSubscript"),
                isHidden = o.optBoolean("isHidden"),
                fontFamily = o.optString("fontFamily").takeIf { it.isNotEmpty() },
                fontHAnsi = o.optString("fontHAnsi").takeIf { it.isNotEmpty() },
                fontEastAsia = o.optString("fontEastAsia").takeIf { it.isNotEmpty() },
                fontComplexScript = o.optString("fontComplexScript").takeIf { it.isNotEmpty() },
                fontSize = o.optDouble("fontSize", Double.NaN).takeIf { !it.isNaN() }?.toFloat(),
                color = o.optString("color").takeIf { it.isNotEmpty() },
                colorTheme = o.optString("colorTheme").takeIf { it.isNotEmpty() },
                colorThemeTint = o.optString("colorThemeTint").takeIf { it.isNotEmpty() },
                colorThemeShade = o.optString("colorThemeShade").takeIf { it.isNotEmpty() },
                highlightColor = o.optString("highlightColor").takeIf { it.isNotEmpty() },
                characterSpacing = if (o.has("characterSpacing")) o.optInt("characterSpacing") else null,
                kerningPoints = if (o.has("kerningPoints")) o.optDouble("kerningPoints").toFloat() else null,
                positionPoints = if (o.has("positionPoints")) o.optDouble("positionPoints").toFloat() else null,
                isRtl = o.optBoolean("isRtl"),
                language = o.optString("language").takeIf { it.isNotEmpty() },
                hasShadow = o.optBoolean("hasShadow"),
                hasOutline = o.optBoolean("hasOutline"),
                isEmbossed = o.optBoolean("isEmbossed"),
                isEngraved = o.optBoolean("isEngraved"),
                isSmallCaps = o.optBoolean("isSmallCaps"),
                isAllCaps = o.optBoolean("isAllCaps"),
                shading = o.optJSONObject("shading")?.let(::jsonToShading),
                hyperlink = o.optJSONObject("hyperlink")?.let(::jsonToHyperlink),
                characterStyleId = o.optString("characterStyleId").takeIf { it.isNotEmpty() },
                characterStyleName = o.optString("characterStyleName").takeIf { it.isNotEmpty() }
            )
        }
    }

    private fun shadingToJson(shading: Shading): JSONObject = JSONObject()
        .putOpt("fill", shading.fill)
        .putOpt("color", shading.color)
        .putOpt("pattern", shading.pattern)

    private fun jsonToShading(o: JSONObject): Shading = Shading(
        fill = o.optString("fill").takeIf { it.isNotEmpty() },
        color = o.optString("color").takeIf { it.isNotEmpty() },
        pattern = o.optString("pattern").takeIf { it.isNotEmpty() }
    )

    private fun hyperlinkToJson(link: HyperlinkInfo): JSONObject = JSONObject()
        .putOpt("address", link.address)
        .putOpt("anchor", link.anchor)
        .putOpt("tooltip", link.tooltip)
        .putOpt("docLocation", link.docLocation)

    private fun jsonToHyperlink(o: JSONObject): HyperlinkInfo = HyperlinkInfo(
        address = o.optString("address").takeIf { it.isNotEmpty() },
        anchor = o.optString("anchor").takeIf { it.isNotEmpty() },
        tooltip = o.optString("tooltip").takeIf { it.isNotEmpty() },
        docLocation = o.optString("docLocation").takeIf { it.isNotEmpty() }
    )
}
