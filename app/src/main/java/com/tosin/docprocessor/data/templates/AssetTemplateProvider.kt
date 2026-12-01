package com.tosin.docprocessor.data.templates

import android.content.Context
import com.tosin.docprocessor.domain.model.DocumentTemplate
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [TemplateProvider] backed by `assets/templates/manifest.json`. A missing or
 * corrupt manifest yields an empty catalog — the Home screen simply shows no
 * template section rather than crashing.
 */
@Singleton
class AssetTemplateProvider @Inject constructor(
    @ApplicationContext private val context: Context
) : TemplateProvider {

    private val loader = TemplateCatalogLoader(
        readManifest = {
            runCatching {
                context.assets.open(MANIFEST_ASSET_PATH).bufferedReader().use { it.readText() }
            }.getOrNull()
        },
        assetExists = { path ->
            runCatching {
                context.assets.open(path).close()
            }.isSuccess
        }
    )

    private val templates: List<DocumentTemplate> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        loader.load()
    }

    override fun listTemplates(): List<DocumentTemplate> = templates

    private companion object {
        const val MANIFEST_ASSET_PATH = "templates/manifest.json"
    }
}
