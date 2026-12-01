package com.tosin.docprocessor.domain.equation

/** Basic conversion orchestration (WF-P5 subset). */
object EquationConversionService {

    /** Conversion targets exposed to the equation editor (WF-P5). */
    enum class Target { LINEAR, PROFESSIONAL }

    /** Re-derives missing representations from the best available source. */
    fun normalize(content: EquationContent): EquationContent {
        val linear = LinearEquationValidator.normalize(content.linear)
            .ifEmpty { content.preferredDisplay().takeIf { it != "Equation" }.orEmpty() }
        val ast = content.ast ?: LinearEquationParser.parse(linear)
        val latex = content.latex?.trim()?.ifEmpty { null } ?: if (linear.isNotEmpty()) linear else null
        val omml = content.omml?.trim()?.ifEmpty { null }
        return content.copy(
            linear = linear.ifEmpty { null },
            latex = latex,
            omml = omml,
            ast = ast
        )
    }

    /**
     * Converts [content] toward [target], returning the updated content plus
     * diagnostics. Lossy/unsupported input keeps the original source fields —
     * conversion never silently drops authored representations (WF-P5).
     */
    fun convert(
        content: EquationContent,
        target: Target
    ): Pair<EquationContent, EquationConversionDiagnostics> {
        val normalized = normalize(content)
        val warnings = mutableListOf<String>()
        var lossy = false
        val result = when (target) {
            Target.LINEAR -> {
                val ast = normalized.ast
                val linear = if (ast != null) {
                    LinearEquationParser.toLinear(ast)
                } else {
                    LinearEquationValidator.normalize(normalized.linear)
                }
                if (normalized.omml != null && ast == null) {
                    lossy = true
                    warnings += "OMML source could not be fully parsed; linear form is a projection"
                }
                normalized.copy(
                    linear = linear.ifEmpty { normalized.linear },
                    latex = linear.ifEmpty { normalized.latex })
            }

            Target.PROFESSIONAL -> {
                // "Professional" here means the AST-backed canonical form:
                // parse linear into the AST and keep representations in sync.
                if (normalized.ast == null && normalized.linear.isNullOrBlank()) {
                    lossy = true
                    warnings += "No parseable equation source; nothing to typeset"
                }
                normalized
            }
        }
        return result.copy(ast = result.ast ?: LinearEquationParser.parse(result.linear)) to
                EquationConversionDiagnostics(warnings, lossy)
    }

    /** Re-derives linear/AST/latex from the best available source (WF-P5 sync). */
    fun sync(content: EquationContent): Pair<EquationContent, EquationConversionDiagnostics> {
        val warnings = mutableListOf<String>()
        var lossy = false
        val linear = LinearEquationValidator.normalize(content.linear)
            .ifEmpty { content.latex?.trim().orEmpty() }
        val ast = LinearEquationParser.parse(linear) ?: content.ast
        if (ast == null && linear.isNotEmpty()) {
            lossy = true
            warnings += "Equation source is not fully parseable; kept as plain text"
        }
        return EquationContent(
            linear = linear.ifEmpty { null },
            latex = content.latex?.trim()?.ifEmpty { null } ?: linear.ifEmpty { null },
            omml = content.omml?.trim()?.ifEmpty { null },
            sourceUri = content.sourceUri,
            ast = ast
        ) to EquationConversionDiagnostics(warnings, lossy)
    }
}
