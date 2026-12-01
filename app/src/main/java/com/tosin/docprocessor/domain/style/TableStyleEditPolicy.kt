package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TableBandFlags
import com.tosin.docprocessor.domain.document.model.style.TableRegion
import com.tosin.docprocessor.domain.document.model.style.TableRegionStyle
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle

object TableStyleEditPolicy {

    val PRESET_PLAIN = "TablePlain"
    val PRESET_GRID = "TableGrid"
    val PRESET_LIGHT_SHADING = "TableLightShading"
    val PRESET_DARK_HEADER = "TableDarkHeader"

    fun standardPresets(): List<TableStyle> {
        val thinBorder = Border(style = "single", widthPoints = 0.5, color = "#D1D5DB")
        val gridBorders = CellBorders(top = thinBorder, right = thinBorder, bottom = thinBorder, left = thinBorder)

        return listOf(
            TableStyle(
                styleId = PRESET_PLAIN,
                styleName = "Plain Table",
                borders = CellBorders()
            ),
            TableStyle(
                styleId = PRESET_GRID,
                styleName = "Grid Table",
                borders = gridBorders,
                insideBorders = gridBorders
            ),
            TableStyle(
                styleId = PRESET_LIGHT_SHADING,
                styleName = "Light Shading",
                borders = gridBorders,
                insideBorders = gridBorders,
                banding = TableBandFlags(firstRow = true, band1 = true),
                regions = mapOf(
                    TableRegion.FIRST_ROW to TableRegionStyle(
                        shading = Shading(fill = "#F3F4F6"),
                        runStyle = TextStyle(bold = true)
                    ),
                    TableRegion.BAND1_HORIZONTAL to TableRegionStyle(
                        shading = Shading(fill = "#F9FAFB")
                    )
                )
            ),
            TableStyle(
                styleId = PRESET_DARK_HEADER,
                styleName = "Dark Header",
                borders = gridBorders,
                insideBorders = gridBorders,
                banding = TableBandFlags(firstRow = true, band1 = true),
                regions = mapOf(
                    TableRegion.FIRST_ROW to TableRegionStyle(
                        shading = Shading(fill = "#1F2937"),
                        runStyle = TextStyle(bold = true, color = "#FFFFFF")
                    ),
                    TableRegion.BAND1_HORIZONTAL to TableRegionStyle(
                        shading = Shading(fill = "#F3F4F6")
                    )
                )
            )
        )
    }

    fun createTableStyle(
        name: String,
        baseStyleId: String? = null,
        headerShading: String? = "#3B82F6",
        alternateRowShading: String? = "#F3F4F6",
        borderColor: String? = "#D1D5DB",
        catalogue: StyleCatalogue
    ): Pair<StyleCatalogue, TableStyle> {
        val trimmed = name.trim().ifEmpty { "CustomTable" }
        val styleId = ParagraphStyleEditPolicy.generateStyleId(trimmed, catalogue.tableStyles.keys)

        val border = Border(style = "single", widthPoints = 0.5, color = borderColor)
        val outer = CellBorders(top = border, right = border, bottom = border, left = border)
        val inside = CellBorders(top = border, right = border, bottom = border, left = border)

        val regions = mutableMapOf<TableRegion, TableRegionStyle>()
        if (headerShading != null) {
            regions[TableRegion.FIRST_ROW] = TableRegionStyle(
                shading = Shading(fill = headerShading),
                runStyle = TextStyle(bold = true, color = "#FFFFFF")
            )
        }
        if (alternateRowShading != null) {
            regions[TableRegion.BAND1_HORIZONTAL] = TableRegionStyle(
                shading = Shading(fill = alternateRowShading)
            )
        }

        val tableStyle = TableStyle(
            styleId = styleId,
            styleName = trimmed,
            basedOn = baseStyleId,
            borders = outer,
            insideBorders = inside,
            banding = TableBandFlags(
                firstRow = headerShading != null,
                band1 = alternateRowShading != null
            ),
            regions = regions
        )

        val updated = catalogue.copy(
            tableStyles = catalogue.tableStyles + (styleId to tableStyle)
        )
        return updated to tableStyle
    }
}
