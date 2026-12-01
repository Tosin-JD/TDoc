package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.domain.document.FieldInstructionParser
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode

/**
 * WF-L1 field state for the DOC character stream: 0x13 begin / 0x14 separate /
 * 0x15 end chars marked with sprmCFSpec. Instruction text sits between begin
 * and separate (or end); the cached result sits between separate and end.
 *
 * The special-character recognition stays in [DocAssembler]'s loop so that the
 * sprmCFSpec gate is applied before any field state changes.
 */
internal class DocFieldAssembler(
    private val appendText: (ParaAcc, String, Int, Int) -> Unit
) {
    private var instruction: StringBuilder? = null
    private var result = ParaAcc()
    private var hasResult = false
    private var inResult = false

    /** True while a field is open; body characters then feed [append]. */
    val isActive: Boolean get() = instruction != null

    /** Applies a 0x13/0x14/0x15 character that passed the sprmCFSpec check. */
    fun onFieldChar(c: Char, para: ParaAcc) {
        when {
            // Field begin: only outside an open field (nested begins
            // are absorbed into the instruction text).
            c == '\u0013' && instruction == null -> {
                instruction = StringBuilder()
                result = ParaAcc()
                hasResult = false
                inResult = false
            }

            c == '\u0014' && instruction != null && !inResult -> {
                inResult = true
                hasResult = true
            }

            c == '\u0015' && instruction != null -> close(para)
        }
    }

    /** Feeds a body character to the open field; false when no field is open. */
    fun append(c: Char, fc: Int, charIndex: Int, para: ParaAcc): Boolean {
        if (instruction == null) return false
        if (!inResult) {
            // Instruction region: keep printable text only.
            if (c >= ' ') instruction?.append(c)
        } else {
            // Cached-result region: same inline handling as body
            // text; paragraph marks cannot appear inside a field
            // result so they are dropped.
            when (c) {
                '\t' -> result.inlines += InlineNode.Tab()
                '\u000B' -> result.inlines += InlineNode.Break(BreakKind.LINE)
                '\u001E' -> appendText(result, "-", fc, charIndex)
                '\r', '\u0007', '\n', '\u000C', '\u0001' -> Unit
                else -> if (c >= ' ') appendText(result, c.toString(), fc, charIndex)
            }
        }
        return true
    }

    private fun close(para: ParaAcc) {
        val instr = instruction?.toString()?.trim().orEmpty()
        val resultInlines = result.take()
        val hadResult = hasResult
        instruction = null
        result = ParaAcc()
        hasResult = false
        inResult = false
        if (instr.isEmpty()) {
            para.inlines += resultInlines
            return
        }
        val parsed = FieldInstructionParser.parse(instr)
        para.inlines += InlineNode.Field(
            kind = parsed.kind,
            instruction = instr,
            result = resultInlines,
            isSimple = !hadResult,
            arguments = parsed.arguments
        )
    }
}
