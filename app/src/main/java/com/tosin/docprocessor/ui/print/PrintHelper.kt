package com.tosin.docprocessor.ui.print

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.print.MarginMode
import com.tosin.docprocessor.domain.print.PrintOrientation
import com.tosin.docprocessor.domain.print.PrintSettings
import com.tosin.docprocessor.domain.print.PrintSettingsResolver

class PrintHelper(private val context: Context) {

    fun printDocument(
        jobName: String,
        pages: List<PageModel>,
        attributes: PrintAttributes? = null,
        printScalePercent: Int? = null,
        isDarkMode: Boolean = false,
        settings: PrintSettings? = null,
        pageIndices: List<Int>? = null
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = DocumentPrintAdapter(
            context,
            pages,
            printScalePercent = printScalePercent ?: settings?.scalePercent,
            isDarkMode = isDarkMode,
            pageIndices = pageIndices
        )
        val attrs = attributes ?: attributesFor(settings)
        printManager.print(jobName, adapter, attrs)
    }

    /**
     * Builds [PrintAttributes] from user settings (WF-S10): media size and
     * orientation come from the chosen paper size; margins are reported as the
     * printer's minimum printable area — [MarginMode.NONE] maps to zero,
     * custom/document margins are already baked into the paginated pages, so
     * the system minimum stays NO_MARGINS to avoid double-inset.
     */
    private fun attributesFor(settings: PrintSettings?): PrintAttributes {
        val builder = PrintAttributes.Builder()
            .setResolution(PrintAttributes.Resolution("pdf", "PDF", 300, 300))
        if (settings != null) {
            val size = settings.paperSize
            var w = ptToMils(size.widthPt)
            var h = ptToMils(size.heightPt)
            if (settings.orientation == PrintOrientation.LANDSCAPE && h > w) {
                val tmp = w
                w = h
                h = tmp
            } else if (settings.orientation == PrintOrientation.PORTRAIT && w > h) {
                val tmp = w
                w = h
                h = tmp
            }
            builder.setMediaSize(
                PrintAttributes.MediaSize(size.id, size.label, w, h)
            )
        } else {
            builder.setMediaSize(PrintAttributes.MediaSize.ISO_A4)
        }
        builder.setMinMargins(PrintAttributes.Margins.NO_MARGINS)
        return builder.build()
    }

    /** Points → mils (1/1000 inch), the unit [PrintAttributes] uses. */
    private fun ptToMils(pt: Float): Int = (pt / 72f * 1000f).toInt()
}
