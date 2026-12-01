package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode

/**
 * Routes parsed tokens to the frame's sink. Structural and document-level words
 * are handled here; character/paragraph properties and section geometry are
 * delegated to their own focused modules.
 */
internal class RtfControlWordHandler(
    private val state: RtfDocumentState,
    private val sections: RtfSectionTracker,
    private val installer: RtfSinkInstaller
) {
    private val charWords = RtfCharFormatWords()
    private val paraWords = RtfParagraphFormatWords(state.listMarkers)

    fun onControlWord(token: RtfToken.ControlWord, frame: Frame) {
        if (frame.dest == Dest.PENDING) {
            classify(frame, token.name)
            if (frame.dest != Dest.NORMAL) return // destination marker consumed
        }
        val sink = frame.sink
        val name = token.name
        val arg = token.arg

        // Sink-specific words get first claim (e.g. \f inside \fonttbl, \red
        // inside \colortbl, metadata keys inside \info).
        if (sink?.controlWord(name, arg) == true) return

        when (name) {
            // ---- structural -----------------------------------------------------
            "par" -> sink?.endParagraph(frame.paraProps)
            "line" -> sink?.lineBreak()
            "page" -> sink?.inline(InlineNode.Break(BreakKind.PAGE))
            "column" -> sink?.inline(InlineNode.Break(BreakKind.COLUMN))
            "tab" -> sink?.tab()
            "cell" -> sink?.endCell()
            "row" -> sink?.endRow()
            "trowd" -> sink?.beginRow()
            "cellx" -> sink?.cellPosition(arg ?: 0)
            "sect" -> sections.emitSectionBreak(frame, state, state.bodyFlow)
            "pard" -> frame.paraProps = RtfParaProps(inTable = frame.paraProps.inTable)
            "plain" -> frame.charProps = RtfCharProps()
            "intbl" -> frame.paraProps = frame.paraProps.copy(inTable = arg != 0)

            // ---- document level -------------------------------------------------
            "uc" -> state.ucCount = (arg ?: 1).coerceAtLeast(0)
            "ansicpg" -> state.applyCodepage(arg ?: 1252)
            "ansi", "mac", "pc", "pca" ->
                state.charset = RtfTextDecoder.charsetForShorthand(name) ?: state.charset

            "deff" -> state.defaultFontIndex = arg ?: 0
            "deftab" -> Unit
            "u" -> handleUnicode(arg, frame)

            // ---- named character entities ---------------------------------------
            "emdash" -> sink?.text("\u2014", frame.charProps)
            "endash" -> sink?.text("\u2013", frame.charProps)
            "bullet" -> sink?.text("\u2022", frame.charProps)
            "lquote" -> sink?.text("\u2018", frame.charProps)
            "rquote" -> sink?.text("\u2019", frame.charProps)
            "ldblquote" -> sink?.text("\u201C", frame.charProps)
            "rdblquote" -> sink?.text("\u201D", frame.charProps)
            "emspace" -> sink?.text("\u2003", frame.charProps)
            "enspace" -> sink?.text("\u2002", frame.charProps)
            "qmspace" -> sink?.text("\u2005", frame.charProps)
            "emf" -> Unit

            in sections.words -> sections.onWord(name, arg)

            // ---- formatting ------------------------------------------------------
            in RtfCharFormatWords.WORDS -> charWords.apply(name, arg, frame, state)
            in RtfParagraphFormatWords.WORDS -> paraWords.apply(name, arg, frame)

            in RtfKnownWords.MERGE_WORDS -> state.warnOnce(
                "cellmerge",
                "Table cell merging is not supported; merged cells are shown separately."
            )

            in RtfKnownWords.WARN_WORDS -> state.warnedWords += name
            else -> Unit
        }
    }

    fun onControlSymbol(token: RtfToken.ControlSymbol, frame: Frame) {
        if (frame.dest == Dest.PENDING) {
            if (token.char == "*") {
                frame.pendingStar = true
                return
            }
            frame.dest = Dest.NORMAL
        }
        frame.sink?.symbol(token.char, frame.charProps)
    }

    fun onText(token: RtfToken.TextChunk, frame: Frame) {
        if (frame.dest == Dest.PENDING) frame.dest = Dest.NORMAL
        var text = RtfTextDecoder.decode(token.bytes, state.charset)
        if (state.pendingSkipChars > 0) {
            val drop = minOf(state.pendingSkipChars, text.length)
            text = text.drop(drop)
            state.pendingSkipChars -= drop
        }
        if (text.isNotEmpty()) {
            frame.sink?.text(text, frame.charProps)
        }
    }

    /** `\*` destination fallback: unknown star destinations are skippable. */
    private fun classify(frame: Frame, name: String) {
        val dest = classifyDest(name) ?: if (frame.pendingStar) Dest.IGNORABLE else null
        if (dest == null) {
            frame.dest = Dest.NORMAL
            return
        }
        frame.dest = dest
        frame.pendingStar = false
        installer.install(frame, dest)
    }

    private fun handleUnicode(arg: Int?, frame: Frame) {
        if (arg == null) return
        val cp = if (arg < 0) arg + 65536 else arg
        if (cp in 0..0x10FFFF) {
            frame.sink?.text(String(Character.toChars(cp)), frame.charProps)
        }
        state.pendingSkipChars = state.ucCount
    }
}
