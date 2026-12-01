package com.tosin.docprocessor.domain.theme

import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle

data class ThemePalette(
    val dark1: String = "#000000",
    val light1: String = "#FFFFFF",
    val dark2: String = "#1F497D",
    val light2: String = "#EEECE1",
    val accent1: String = "#4F81BD",
    val accent2: String = "#C0504D",
    val accent3: String = "#9BBB59",
    val accent4: String = "#8064A2",
    val accent5: String = "#4BACC6",
    val accent6: String = "#F79646",
    val hyperlink: String = "#0000FF",
    val followedHyperlink: String = "#800080"
) {
    fun colorForToken(token: String?): String? = when (token?.lowercase()) {
        "dark1" -> dark1
        "light1" -> light1
        "dark2" -> dark2
        "light2" -> light2
        "accent1" -> accent1
        "accent2" -> accent2
        "accent3" -> accent3
        "accent4" -> accent4
        "accent5" -> accent5
        "accent6" -> accent6
        "hyperlink", "hlink" -> hyperlink
        "folhlink", "followedhyperlink" -> followedHyperlink
        else -> null
    }
}

data class DocumentTheme(
    val id: String,
    val name: String,
    val majorFont: String, // Headings
    val minorFont: String, // Body
    val palette: ThemePalette
)

data class StyleSet(
    val id: String,
    val name: String,
    val paragraphStyleOverrides: Map<String, ParagraphStyle> = emptyMap(),
    val textStyleOverrides: Map<String, TextStyle> = emptyMap()
)
