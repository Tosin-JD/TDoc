package com.tosin.docprocessor.data.parser.rtf

// ---------------------------------------------------------------------------------------------
// Specialised sinks
// ---------------------------------------------------------------------------------------------

/** `\fonttbl` entries: `{\fN …name…;}`. */
internal class FontTableSink(
    private val fonts: MutableMap<Int, String>,
    private val decodeByte: (Int) -> String
) : RtfSink {
    private var currentIndex: Int? = null
    private val name = StringBuilder()

    override fun controlWord(name: String, arg: Int?): Boolean {
        if (name == "f" && arg != null) {
            finishEntry()
            currentIndex = arg
            return true
        }
        return false
    }

    override fun text(str: String, props: RtfCharProps) {
        name.append(str)
    }

    override fun byte(value: Int, props: RtfCharProps) {
        name.append(decodeByte(value))
    }

    override fun symbol(char: String, props: RtfCharProps) {
        name.append(char)
    }

    fun finishEntry() {
        val index = currentIndex
        val clean = name.toString().trim().removeSuffix(";").trim()
        if (index != null && clean.isNotEmpty()) {
            fonts[index] = clean
        }
        name.setLength(0)
        currentIndex = null
    }
}

/** `\colortbl` entries: `;`-separated `\redN\greenN\blueN` triples. */
internal class ColorTableSink(
    private val colors: MutableList<Int?>
) : RtfSink {
    private var red = 0
    private var green = 0
    private var blue = 0
    private var hasColor = false

    override fun controlWord(name: String, arg: Int?): Boolean = when (name) {
        "red" -> {
            red = arg ?: 0; hasColor = true; true
        }

        "green" -> {
            green = arg ?: 0; hasColor = true; true
        }

        "blue" -> {
            blue = arg ?: 0; hasColor = true; true
        }

        "ctint" -> true
        else -> false
    }

    override fun text(str: String, props: RtfCharProps) {
        str.forEach { ch ->
            if (ch == ';') finishEntry()
        }
    }

    fun finishEntry() {
        colors += if (hasColor) {
            ((red.coerceIn(0, 255) shl 16) or (green.coerceIn(0, 255) shl 8) or
                    blue.coerceIn(0, 255))
        } else {
            null
        }
        red = 0; green = 0; blue = 0; hasColor = false
    }
}

/** `\info` metadata: `\title`, `\author`, … followed by plain text. */
internal class InfoSink(
    private val onPair: (String, String) -> Unit
) : RtfSink {
    private var pendingKey: String? = null
    private val buf = StringBuilder()

    override fun controlWord(name: String, arg: Int?): Boolean {
        val key = INFO_KEYS[name] ?: return false
        commit()
        pendingKey = key
        buf.setLength(0)
        return true
    }

    override fun text(str: String, props: RtfCharProps) {
        if (pendingKey != null) buf.append(str)
    }

    override fun symbol(char: String, props: RtfCharProps) {
        if (pendingKey != null) buf.append(char)
    }

    fun commit() {
        val key = pendingKey ?: return
        val value = buf.toString().trim()
        if (value.isNotEmpty()) onPair(key, value)
        pendingKey = null
        buf.setLength(0)
    }

    private companion object {
        val INFO_KEYS = mapOf(
            "title" to "title",
            "subject" to "subject",
            "author" to "author",
            "operator" to "operator",
            "keywords" to "keywords",
            "comment" to "comment",
            "creatim" to "creatim",
            "revtim" to "revtim"
        )
    }
}
