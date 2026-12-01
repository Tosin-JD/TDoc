// path/to/File.kt
package com.tosin.docprocessor.core.text

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import androidx.annotation.WorkerThread

/** Stable reasons why a requested typeface was not used verbatim. */
enum class TypefaceFallbackReason {
    REQUESTED_FAMILY_UNAVAILABLE,
    CJK_FALLBACK
}

data class ResolvedTypeface(
    val typeface: Typeface,
    val fallbackReason: TypefaceFallbackReason? = null
)

/**
 * Resolves typefaces with CJK fallback support.
 * Ensures consistent font resolution across measurement and rendering.
 */
class TypefaceResolver(
    private val context: Context,
    maxEntries: Int = DEFAULT_MAX_ENTRIES
) {
    private val cache = BoundedLruCache<TypefaceKey, ResolvedTypeface>(maxEntries)

    data class TypefaceKey(
        val familyName: String?,
        val style: Int
    )

    /**
     * Resolve typeface for given family name and style.
     * Falls back to CJK-complete font if needed.
     */
    @WorkerThread
    fun resolve(familyName: String?, style: Int): Typeface =
        resolveDetailed(familyName, style).typeface

    /** Resolution result including a stable fallback reason for diagnostics. */
    @WorkerThread
    fun resolveDetailed(familyName: String?, style: Int): ResolvedTypeface {
        val key = TypefaceKey(familyName, style)
        return cache.getOrPut(key) { resolveInternal(familyName, style) }
    }

    private fun resolveInternal(familyName: String?, style: Int): ResolvedTypeface {
        if (!familyName.isNullOrBlank()) {
            val requested = try {
                Typeface.create(familyName, style)
            } catch (_: RuntimeException) {
                Typeface.DEFAULT
            }
            val reason = if (requested === Typeface.DEFAULT ||
                requested.style != style
            ) {
                TypefaceFallbackReason.REQUESTED_FAMILY_UNAVAILABLE
            } else {
                null
            }
            return ResolvedTypeface(requested, reason)
        }

        return ResolvedTypeface(Typeface.create(Typeface.DEFAULT, style))
    }

    /**
     * Get CJK fallback typeface (system fallback)
     */
    @WorkerThread
    fun getCjkFallback(): Typeface = getCjkFallbackDetailed().typeface

    @WorkerThread
    fun getCjkFallbackDetailed(): ResolvedTypeface {
        val key = TypefaceKey(CJK_FALLBACK_FAMILY, Typeface.NORMAL)
        return cache.getOrPut(key) {
            val typeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                Typeface.create("sans-serif", Typeface.NORMAL)
            } else {
                Typeface.DEFAULT
            }
            ResolvedTypeface(typeface, TypefaceFallbackReason.CJK_FALLBACK)
        }
    }

    /** Fallback events retained in the bounded cache, for renderer diagnostics. */
    fun fallbackEvents(): List<Pair<TypefaceKey, TypefaceFallbackReason>> =
        cache.entries().mapNotNull { (key, result) ->
            result.fallbackReason?.let { key to it }
        }

    /**
     * Clear cache
     */
    fun clearCache() = cache.clear()

    companion object {
        const val STYLE_NORMAL = Typeface.NORMAL
        const val STYLE_BOLD = Typeface.BOLD
        const val STYLE_ITALIC = Typeface.ITALIC
        const val STYLE_BOLD_ITALIC = Typeface.BOLD_ITALIC
        const val DEFAULT_MAX_ENTRIES = 32
        private const val CJK_FALLBACK_FAMILY = "cjk_fallback"
    }
}
