package com.tosin.docprocessor.domain.rendering

import com.tosin.docprocessor.domain.model.layout.PageModel

/**
 * Pure render-phase contract.
 *
 * The target is generic so the domain stays free of Android/Compose types;
 * concrete renderers supply a canvas or draw scope. Render consumes only the
 * [PageModel] snapshot produced by the layout phase and never mutates document
 * content.
 */
interface PageRenderer<in T> {
    fun render(page: PageModel, target: T, isDarkMode: Boolean = false)
}
