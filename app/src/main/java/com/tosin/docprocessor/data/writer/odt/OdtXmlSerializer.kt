package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.writer.common.PackageIssue
import com.tosin.docprocessor.domain.document.model.ParsedDocument

/**
 * Thin ODT serialization orchestrator.
 *
 * Shared registries live in [OdtSerializationContext]; every emission rule
 * lives in a focused collaborator. `OdtPackageBuilder` still calls
 * `content()` → `issues` snapshot → `styles()` → `metadata()` → `settings()`,
 * so the observable stateful contract is unchanged.
 */
internal class OdtXmlSerializer(
    private val context: OdtSerializationContext = OdtSerializationContext(),
    private val support: OdtXmlSupport = OdtXmlSupport,
    private val listPlanBuilder: OdtListPlanBuilder = OdtListPlanBuilder(),
    private val noteNumberAssigner: OdtNoteNumberAssigner = OdtNoteNumberAssigner
) {
    private val graphic = OdtGraphicSerializer(context, support)
    private val inline = OdtInlineSerializer(context, graphic, support)
    private val paragraph = OdtParagraphSerializer(context, inline, support)
    private val table = OdtTableSerializer(context, OdtStyleAttributes, support)
    private val body = OdtBodySerializer(context, paragraph, table, graphic, inline, listPlanBuilder, support)
    private val styleSerializer = OdtStyleSerializer(context, support)
    private val pages = OdtPageSerializer(support)

    val issues: List<PackageIssue> get() = context.issues

    fun content(document: ParsedDocument, imagePaths: Map<String, String>): String {
        context.reset(document)
        context.noteNumbers = noteNumberAssigner.assign(document.blocks)
        val plan = listPlanBuilder.build(document)
        val bodyXml = body.emit(document.blocks, imagePaths, plan)
        val listStyleDefinitions = plan.styles.values.joinToString("") {
            OdtListStyleSerializer.xml(it, support)
        }
        val automaticStyles = listStyleDefinitions + context.automaticStyleDefs.joinToString("")
        return """<?xml version="1.0" encoding="UTF-8"?>
            <office:document-content xmlns:office="${OdtPackageConstants.OFFICE_NS}"
              xmlns:text="${OdtPackageConstants.TEXT_NS}"
              xmlns:style="${OdtPackageConstants.STYLE_NS}"
              xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0"
              xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
              xmlns:svg="urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0"
              xmlns:xlink="http://www.w3.org/1999/xlink"
              xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"
              office:version="1.2"><office:automatic-styles>$automaticStyles</office:automatic-styles>
              <office:body><office:text>$bodyXml</office:text></office:body>
            </office:document-content>""".trimIndent()
    }

    fun styles(document: ParsedDocument, imagePaths: Map<String, String> = emptyMap()): String {
        val listPlan = listPlanBuilder.build(document)
        val definitions = styleSerializer.definitions(document)

        // Evaluation order is load-bearing: master-page emission can append
        // automatic styles, which are therefore absent from this snapshot.
        val pageLayouts = pages.layouts(document)
        val automaticStyles = context.automaticStyleDefs.joinToString("")
        val masterPages = pages.masters(document, body, imagePaths, listPlan)

        return """<?xml version="1.0" encoding="UTF-8"?>
            <office:document-styles xmlns:office="${OdtPackageConstants.OFFICE_NS}"
              xmlns:style="${OdtPackageConstants.STYLE_NS}" xmlns:text="${OdtPackageConstants.TEXT_NS}"
              xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0"
              xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
              xmlns:svg="urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0"
              xmlns:xlink="http://www.w3.org/1999/xlink"
              xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0" office:version="1.2">
              <office:styles>$definitions
                <style:style style:name="TDocPageBreak" style:family="paragraph"><style:paragraph-properties fo:break-before="page"/></style:style>
              </office:styles><office:automatic-styles>$pageLayouts$automaticStyles</office:automatic-styles>
              <office:master-styles>$masterPages</office:master-styles>
            </office:document-styles>""".trimIndent()
    }

    fun metadata(document: ParsedDocument): String = OdtMetaSerializer.serialize(document, support)

    fun settings(document: ParsedDocument): String? = OdtSettingsSerializer.serialize(document, support)
}
