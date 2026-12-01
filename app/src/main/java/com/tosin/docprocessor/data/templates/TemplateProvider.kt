package com.tosin.docprocessor.data.templates

import com.tosin.docprocessor.domain.model.DocumentTemplate

/**
 * Catalog of bundled document templates. Implementations read shipped assets;
 * lookups are synchronous because asset reads are small and fast.
 */
interface TemplateProvider {
    fun listTemplates(): List<DocumentTemplate>

    fun findTemplate(id: String): DocumentTemplate? =
        listTemplates().firstOrNull { it.id == id }
}
