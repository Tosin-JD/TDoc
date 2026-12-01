package com.tosin.docprocessor.domain.theme

object BuiltInThemes {
    val OFFICE = DocumentTheme(
        id = "office",
        name = "Office",
        majorFont = "Calibri Light",
        minorFont = "Calibri",
        palette = ThemePalette(
            dark1 = "#000000",
            light1 = "#FFFFFF",
            dark2 = "#1F497D",
            light2 = "#EEECE1",
            accent1 = "#4F81BD",
            accent2 = "#C0504D",
            accent3 = "#9BBB59",
            accent4 = "#8064A2",
            accent5 = "#4BACC6",
            accent6 = "#F79646",
            hyperlink = "#0000FF",
            followedHyperlink = "#800080"
        )
    )

    val APTOS = DocumentTheme(
        id = "aptos",
        name = "Office (Aptos)",
        majorFont = "Aptos Display",
        minorFont = "Aptos",
        palette = ThemePalette(
            dark1 = "#000000",
            light1 = "#FFFFFF",
            dark2 = "#101010",
            light2 = "#F5F5F5",
            accent1 = "#466BE1",
            accent2 = "#D64527",
            accent3 = "#107C41",
            accent4 = "#77397B",
            accent5 = "#0078D4",
            accent6 = "#EA6100",
            hyperlink = "#0066CC",
            followedHyperlink = "#6B2D8C"
        )
    )

    val MODERN = DocumentTheme(
        id = "modern",
        name = "Modern",
        majorFont = "Arial Black",
        minorFont = "Arial",
        palette = ThemePalette(
            dark1 = "#1A1A1A",
            light1 = "#FAFAFA",
            dark2 = "#2C3E50",
            light2 = "#ECF0F1",
            accent1 = "#3498DB",
            accent2 = "#E74C3C",
            accent3 = "#2ECC71",
            accent4 = "#9B59B6",
            accent5 = "#1ABC9C",
            accent6 = "#E67E22",
            hyperlink = "#2980B9",
            followedHyperlink = "#8E44AD"
        )
    )

    val EDITORIAL = DocumentTheme(
        id = "editorial",
        name = "Editorial",
        majorFont = "Georgia",
        minorFont = "Garamond",
        palette = ThemePalette(
            dark1 = "#2C2C2C",
            light1 = "#FDFCFA",
            dark2 = "#4A3B32",
            light2 = "#F5EFE6",
            accent1 = "#8B4513",
            accent2 = "#A0522D",
            accent3 = "#6B8E23",
            accent4 = "#483D8B",
            accent5 = "#2F4F4F",
            accent6 = "#CD853F",
            hyperlink = "#8B0000",
            followedHyperlink = "#4B0082"
        )
    )

    val TECHNICAL = DocumentTheme(
        id = "technical",
        name = "Technical",
        majorFont = "Segoe UI Semibold",
        minorFont = "Consolas",
        palette = ThemePalette(
            dark1 = "#1E1E1E",
            light1 = "#FFFFFF",
            dark2 = "#2D3748",
            light2 = "#EDF2F7",
            accent1 = "#007ACC",
            accent2 = "#D83B01",
            accent3 = "#107C41",
            accent4 = "#5C2D91",
            accent5 = "#008272",
            accent6 = "#FF8C00",
            hyperlink = "#005A9E",
            followedHyperlink = "#512BD4"
        )
    )

    val WARM = DocumentTheme(
        id = "warm",
        name = "Warm",
        majorFont = "Bookman Old Style",
        minorFont = "Century Gothic",
        palette = ThemePalette(
            dark1 = "#3D2E24",
            light1 = "#FFFDF9",
            dark2 = "#5C4033",
            light2 = "#F5EBE1",
            accent1 = "#D9531E",
            accent2 = "#C93B2B",
            accent3 = "#E59866",
            accent4 = "#9C640C",
            accent5 = "#B87333",
            accent6 = "#D35400",
            hyperlink = "#C0392B",
            followedHyperlink = "#7D3C98"
        )
    )

    val VIBRANT = DocumentTheme(
        id = "vibrant",
        name = "Vibrant",
        majorFont = "Trebuchet MS",
        minorFont = "Corbel",
        palette = ThemePalette(
            dark1 = "#111827",
            light1 = "#FFFFFF",
            dark2 = "#1F2937",
            light2 = "#F3F4F6",
            accent1 = "#6366F1",
            accent2 = "#EC4899",
            accent3 = "#10B981",
            accent4 = "#8B5CF6",
            accent5 = "#06B6D4",
            accent6 = "#F59E0B",
            hyperlink = "#4F46E5",
            followedHyperlink = "#9333EA"
        )
    )

    val ALL_THEMES: List<DocumentTheme> = listOf(
        OFFICE,
        APTOS,
        MODERN,
        EDITORIAL,
        TECHNICAL,
        WARM,
        VIBRANT
    )

    fun findById(id: String?): DocumentTheme =
        ALL_THEMES.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OFFICE
}
