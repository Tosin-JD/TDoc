package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import java.util.ArrayDeque

/**
 * One RTF parse run: owns the group/frame stack and drives the token loop.
 * All property, destination and section behaviour lives in the collaborators.
 */
internal class RtfParser(
    private val bytes: ByteArray,
    diagnostics: DiagnosticsCollector
) {
    private val state = RtfDocumentState(diagnostics)
    private val sections = RtfSectionTracker()
    private val words = RtfControlWordHandler(
        state = state,
        sections = sections,
        installer = RtfSinkInstaller(state)
    )

    private val stack = ArrayDeque<Frame>().apply {
        addLast(
            Frame(
                parent = null,
                sink = state.bodyFlow,
                charProps = RtfCharProps(),
                paraProps = RtfParaProps(),
                dest = Dest.NORMAL
            )
        )
    }

    fun parse(): RtfModel {
        val stream = RtfTokenizer.tokenize(bytes)
        stream.warnings.forEach { state.diagnostics.warning("Rtf", it) }

        for (token in stream.tokens) {
            val frame = stack.last()
            when (token) {
                RtfToken.GroupStart -> pushFrame(frame)
                RtfToken.GroupEnd -> {
                    if (stack.size > 1) {
                        stack.removeLast().onPop?.invoke()
                    } else {
                        state.strayGroupEnds++
                    }
                }

                is RtfToken.ControlWord -> words.onControlWord(token, frame)
                is RtfToken.ControlSymbol -> words.onControlSymbol(token, frame)
                is RtfToken.TextChunk -> words.onText(token, frame)
                is RtfToken.HexByte -> frame.sink?.byte(token.value, frame.charProps)
                is RtfToken.BinaryData -> {
                    if (frame.sink is ImageSink) {
                        frame.sink?.binary(token.bytes)
                    } else {
                        state.skippedBinary++
                    }
                }
            }
        }

        // Truncated document: unwind remaining frames so partial content survives.
        val unclosedGroups = stack.size - 1
        while (stack.size > 1) {
            stack.removeLast().onPop?.invoke()
        }
        return RtfParseReport(
            state = state,
            unclosedGroups = unclosedGroups,
            trailingProps = stack.last().paraProps
        ).finish()
    }

    private fun pushFrame(parent: Frame) {
        stack.addLast(
            Frame(
                parent = parent,
                sink = parent.sink,
                charProps = parent.charProps,
                paraProps = parent.paraProps,
                dest = Dest.PENDING
            )
        )
    }
}
