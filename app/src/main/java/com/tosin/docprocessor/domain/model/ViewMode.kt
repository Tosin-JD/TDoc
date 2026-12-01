package com.tosin.docprocessor.domain.model


/**
 * Document workspace presentations supported by the mobile editor.
 *
 * MOBILE is a reflowing reading/editing surface and PRINT is a paginated
 * page canvas. Both share the same `documentElements` source of truth.
 */
enum class ViewMode {
    MOBILE, PRINT
}
