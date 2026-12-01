package com.tosin.docprocessor.data.writer.odt

/** Emits a `text:list-style` element from a derived [ListStyleDef]. Pure JVM logic. */
internal object OdtListStyleSerializer {

    fun xml(style: ListStyleDef, support: OdtXmlSupport): String = buildString {
        append("<text:list-style style:name=\"${support.attr(style.name)}\">")
        style.levels.forEach { level ->
            val listProperties =
                """<style:list-level-properties text:space-before="${support.decimal(0.25 * level.level)}in" text:min-label-width="0.25in"/>"""
            val textProperties = buildString {
                if (level.bulletFont != null || level.bulletSizePoints != null) {
                    append("<style:text-properties")
                    level.bulletFont?.let { append(""" fo:font-family="${support.attr(it)}"""") }
                    level.bulletSizePoints?.let { append(""" fo:font-size="${support.decimal(it.toDouble())}pt"""") }
                    append("/>")
                }
            }
            if (level.ordered) {
                append("<text:list-level-style-number text:level=\"${level.level}\" style:num-format=\"${level.numFormat}\" text:start-value=\"${level.start}\"")
                if (level.prefix.isNotEmpty()) append(""" style:num-prefix="${support.attr(level.prefix)}"""")
                if (level.suffix.isNotEmpty()) append(""" style:num-suffix="${support.attr(level.suffix)}"""")
                append(">$listProperties$textProperties</text:list-level-style-number>")
            } else {
                append("<text:list-level-style-bullet text:level=\"${level.level}\" text:bullet-char=\"${support.attr(level.bulletChar ?: "•")}\">")
                append("$listProperties$textProperties</text:list-level-style-bullet>")
            }
        }
        append("</text:list-style>")
    }
}
