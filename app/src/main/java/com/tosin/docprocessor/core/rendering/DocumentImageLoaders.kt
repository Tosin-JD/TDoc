package com.tosin.docprocessor.core.rendering

import android.content.Context

/**
 * Process-wide access to the bounded document-image loader.
 *
 * Compose call sites and non-DI renderers share one cache so the same bitmap
 * is not decoded separately for the editor, print preview and PDF export. DI
 * installs the configured singleton at startup via [install].
 */
object DocumentImageLoaders {
    @Volatile
    private var shared: DocumentImageLoader? = null

    fun forContext(context: Context): DocumentImageLoader = shared ?: synchronized(this) {
        val applicationContext = runCatching { context.applicationContext }.getOrNull() ?: context
        shared ?: DocumentImageLoader(applicationContext).also { shared = it }
    }

    /** Installs a configured loader and returns it for DI provider convenience. */
    fun install(loader: DocumentImageLoader): DocumentImageLoader = synchronized(this) {
        shared = loader
        loader
    }

    fun sharedOrNull(): DocumentImageLoader? = shared

    /** Test/lifecycle seam: drops the shared instance without touching its cache. */
    fun reset() = synchronized(this) { shared = null }
}
