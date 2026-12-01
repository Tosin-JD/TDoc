package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.style.TextAlignment

/** `\stylesheet` entries: `{\sN ... name;}` and `{\csN ... name;}`. */
internal class StylesheetSink(
    private val styleDefs: MutableList<RtfStyleDef>
) : RtfSink {
    private var index: Int = 0
    private var isCharacter: Boolean = false
    private var basedOn: Int? = null
    private var next: Int? = null
    private val name = StringBuilder()
    private var paraProps = RtfParaProps()
    private var charProps = RtfCharProps()

    override fun controlWord(name: String, arg: Int?): Boolean {
        when (name) {
            "s" -> {
                if (arg != null) {
                    index = arg
                    isCharacter = false
                }
                return true
            }

            "cs" -> {
                if (arg != null) {
                    index = arg
                    isCharacter = true
                }
                return true
            }

            "basedon" -> {
                basedOn = arg
                return true
            }

            "next" -> {
                next = arg
                return true
            }

            "b" -> {
                charProps = charProps.copy(bold = arg != 0); return true
            }

            "i" -> {
                charProps = charProps.copy(italic = arg != 0); return true
            }

            "fs" -> {
                charProps = charProps.copy(fontSizeHalfPoints = arg); return true
            }

            "f" -> {
                charProps = charProps.copy(fontIndex = arg); return true
            }

            "cf" -> {
                charProps = charProps.copy(colorIndex = arg); return true
            }

            "qc" -> {
                paraProps =
                    paraProps.copy(alignment = com.tosin.docprocessor.domain.document.model.style.TextAlignment.CENTER); return true
            }

            "qr" -> {
                paraProps =
                    paraProps.copy(alignment = com.tosin.docprocessor.domain.document.model.style.TextAlignment.END); return true
            }

            "qj" -> {
                paraProps =
                    paraProps.copy(alignment = com.tosin.docprocessor.domain.document.model.style.TextAlignment.JUSTIFIED); return true
            }

            "ql" -> {
                paraProps =
                    paraProps.copy(alignment = com.tosin.docprocessor.domain.document.model.style.TextAlignment.START); return true
            }

            "sb" -> {
                paraProps = paraProps.copy(spaceBeforeTwips = arg); return true
            }

            "sa" -> {
                paraProps = paraProps.copy(spaceAfterTwips = arg); return true
            }

            "li" -> {
                paraProps = paraProps.copy(indentLeftTwips = arg); return true
            }

            "ri" -> {
                paraProps = paraProps.copy(indentRightTwips = arg); return true
            }

            "fi" -> {
                paraProps = paraProps.copy(firstLineTwips = arg); return true
            }

            else -> return false
        }
    }

    override fun text(str: String, props: RtfCharProps) {
        str.forEach { ch ->
            if (ch == ';') {
                finishEntry()
            } else {
                name.append(ch)
            }
        }
    }

    fun finishEntry() {
        val clean = name.toString().trim().removeSuffix(";").trim()
        if (clean.isNotEmpty() || index != 0 || isCharacter) {
            styleDefs.add(
                RtfStyleDef(
                    index = index,
                    isCharacter = isCharacter,
                    name = clean,
                    basedOn = basedOn,
                    next = next,
                    charProps = charProps,
                    paraProps = paraProps
                )
            )
        }
        index = 0
        isCharacter = false
        basedOn = null
        next = null
        name.setLength(0)
        paraProps = RtfParaProps()
        charProps = RtfCharProps()
    }
}
