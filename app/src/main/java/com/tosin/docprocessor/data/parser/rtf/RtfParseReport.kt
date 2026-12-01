package com.tosin.docprocessor.data.parser.rtf

/**
 * Finishes a parse run: emits end-of-stream diagnostics in their original order
 * and assembles the format-neutral [RtfModel].
 */
internal class RtfParseReport(
    private val state: RtfDocumentState,
    private val unclosedGroups: Int,
    private val trailingProps: RtfParaProps
) {

    fun finish(): RtfModel {
        val diagnostics = state.diagnostics
        if (state.strayGroupEnds > 0) {
            diagnostics.warning(
                "Rtf",
                "${state.strayGroupEnds} unmatched '}' ignored; document may be malformed."
            )
        }
        if (unclosedGroups > 0) {
            diagnostics.warning(
                "Rtf",
                "Document ended with $unclosedGroups unclosed group(s); " +
                    "content was recovered where possible."
            )
        }
        if (state.ignoredDestCount > 0) {
            diagnostics.info(
                "Rtf",
                "Skipped ${state.ignoredDestCount} unsupported RTF destination(s)."
            )
        }
        if (state.warnedWords.isNotEmpty()) {
            diagnostics.info(
                "Rtf",
                "Some RTF formatting (${state.warnedWords.sorted().joinToString(", ")}) is not " +
                    "supported and was simplified."
            )
        }
        if (state.skippedBinary > 0) {
            diagnostics.info("Rtf", "${state.skippedBinary} embedded binary blob(s) skipped.")
        }

        return RtfModel(
            blocks = state.bodyFlow.finish(trailingProps),
            metadata = RtfMetadataBuilder.build(state.infoFields),
            resources = state.resources.resources(),
            sections = state.sections,
            headerFooters = state.headerFooterStories,
            comments = state.comments,
            notes = state.notes,
            styles = state.resolver().catalogue(state.styleDefs)
        )
    }
}
