package com.tosin.docprocessor.core.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.tosin.docprocessor.domain.document.DiagnosticCode
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Semaphore

/**
 * Memory-bounded document image decoder with a byte-sized LRU cache.
 *
 * Bounds are read with `inJustDecodeBounds`, decode happens on [Dispatchers.IO]
 * with a power-of-two `inSampleSize` from [ImageDecodePolicy], and at most
 * [maxConcurrentDecodes] bitmaps are ever decoded at once. All Android sources
 * (plain paths, `file://`, `content://`, and package resource URIs) go through
 * `BitmapFactory`/`ContentResolver` without reading the whole source into memory.
 */
class DocumentImageLoader(
    context: Context,
    private val maxDecodedPixels: Int = ImageDecodePolicy.DEFAULT_MAX_DECODED_PIXELS,
    maxCacheBytes: Int = DEFAULT_MAX_CACHE_BYTES,
    maxConcurrentDecodes: Int = DEFAULT_MAX_CONCURRENT_DECODES,
    private val onDiagnostic: ((ParseDiagnostic) -> Unit)? = null
) {
    private val appContext = runCatching { context.applicationContext }.getOrNull() ?: context
    private val decodePermits = Semaphore(maxConcurrentDecodes.coerceAtLeast(1))
    private val inFlight = ConcurrentHashMap<CacheKey, CompletableDeferred<ImageDecodeResult>>()
    private val diagnosticSinks = CopyOnWriteArrayList<(ParseDiagnostic) -> Unit>()
    private val cache = ByteBoundedBitmapCache(maxCacheBytes.coerceAtLeast(1))

    /** Convenience constructor using the shared budgets; DI supplies this via AppModule. */
    constructor(context: Context) : this(
        context = context,
        maxDecodedPixels = ImageDecodePolicy.DEFAULT_MAX_DECODED_PIXELS,
        maxCacheBytes = DEFAULT_MAX_CACHE_BYTES,
        maxConcurrentDecodes = DEFAULT_MAX_CONCURRENT_DECODES,
        onDiagnostic = null
    )

    init {
        onDiagnostic?.let(::addDiagnosticSink)
    }

    /** Adds a long-lived diagnostic consumer (for example the active editor). */
    fun addDiagnosticSink(sink: (ParseDiagnostic) -> Unit) {
        if (sink !in diagnosticSinks) diagnosticSinks.add(sink)
    }

    /** Removes a previously registered diagnostic consumer. */
    fun removeDiagnosticSink(sink: (ParseDiagnostic) -> Unit) {
        diagnosticSinks.remove(sink)
    }

    /** Decodes (or returns the cached) image for the requested target size. */
    suspend fun load(
        sourceUri: String?,
        targetWidth: Int = 0,
        targetHeight: Int = 0
    ): ImageDecodeResult {
        val source = ImageSources.normalize(sourceUri)
            ?: return failureResult(null, "empty image source")
        val key = CacheKey(source, targetWidth.coerceAtLeast(0), targetHeight.coerceAtLeast(0))

        cache.get(key)?.let { return ImageDecodeResult(it, null, fromCache = true) }

        // Coalesce simultaneous requests for the same source/target so a page
        // with repeated icons cannot allocate the same bitmap several times.
        val pending = CompletableDeferred<ImageDecodeResult>()
        val existing = inFlight.putIfAbsent(key, pending)
        if (existing != null) {
            val shared = existing.await()
            return if (shared.bitmap != null) shared.copy(fromCache = true) else shared
        }

        return try {
            val result = withContext(Dispatchers.IO) {
                acquirePermit() ?: return@withContext failureResult(source, "decode interrupted")
                try {
                    decode(key)
                } finally {
                    decodePermits.release()
                }
            }
            result.bitmap?.let { cache.put(key, it) }
            pending.complete(result)
            result
        } catch (cancellation: kotlinx.coroutines.CancellationException) {
            pending.completeExceptionally(cancellation)
            throw cancellation
        } catch (throwable: Throwable) {
            val failure = failureResult(source, throwable.message ?: throwable::class.java.simpleName)
            pending.complete(failure)
            failure
        } finally {
            inFlight.remove(key, pending)
        }
    }

    /** Bounds for layout/measurement; does not allocate pixels. */
    suspend fun dimensions(sourceUri: String?): ImageSourceDimensions? =
        withContext(Dispatchers.IO) { dimensionsBlocking(sourceUri) }

    /** Synchronous bounds read for existing renderer call sites. */
    fun dimensionsBlocking(sourceUri: String?): ImageSourceDimensions? =
        ImageBoundsReader.read(appContext, sourceUri)

    /**
     * Synchronous decode for existing renderer call sites. Callers must already
     * be off the main thread; suspend consumers should prefer [load].
     */
    fun decodeBlocking(
        sourceUri: String?,
        targetWidth: Int = 0,
        targetHeight: Int = 0
    ): ImageDecodeResult {
        val source = ImageSources.normalize(sourceUri)
            ?: return failureResult(null, "empty image source")
        val key = CacheKey(source, targetWidth.coerceAtLeast(0), targetHeight.coerceAtLeast(0))

        cache.get(key)?.let { return ImageDecodeResult(it, null, fromCache = true) }

        if (acquirePermit() == null) return failureResult(source, "decode interrupted")
        return try {
            val result = decode(key)
            result.bitmap?.let { cache.put(key, it) }
            result
        } finally {
            decodePermits.release()
        }
    }

    /** Suspending alias for [evictNow]. */
    suspend fun evict(sourceUri: String?) = evictNow(sourceUri)

    /** Drops every cached decode of [sourceUri]. */
    fun evictNow(sourceUri: String?) {
        val source = ImageSources.normalize(sourceUri) ?: return
        cache.snapshot().keys.filter { it.source == source }.forEach { cache.remove(it) }
    }

    /** Suspending alias for [clearNow]. */
    suspend fun clear() = clearNow()

    /** Drops all cached decodes. */
    fun clearNow() = cache.evictAll()

    /** Whether a decode for this source and target is currently cached. */
    fun isCached(sourceUri: String?, targetWidth: Int = 0, targetHeight: Int = 0): Boolean {
        val source = ImageSources.normalize(sourceUri) ?: return false
        return cache.get(CacheKey(source, targetWidth.coerceAtLeast(0), targetHeight.coerceAtLeast(0))) != null
    }

    /** Number of decoded bitmaps currently retained. */
    val cacheSize: Int get() = cache.entryCount()

    /** Total byte footprint of the retained bitmaps. */
    val cacheBytes: Int get() = cache.bytes()

    private fun acquirePermit(): Boolean? = try {
        decodePermits.acquire()
        true
    } catch (interrupted: InterruptedException) {
        Thread.currentThread().interrupt()
        null
    }

    private fun decode(key: CacheKey): ImageDecodeResult {
        val bounds = ImageBoundsReader.read(appContext, key.source)
            ?: return failureResult(key.source, "unreadable image bounds")
        val plan = ImageDecodePolicy.plan(
            sourceWidth = bounds.width,
            sourceHeight = bounds.height,
            targetWidth = key.targetWidth,
            targetHeight = key.targetHeight,
            maxDecodedPixels = maxDecodedPixels
        )
        val options = BitmapFactory.Options().apply {
            inSampleSize = plan.sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val source = ImageSources.resolve(appContext, key.source)
            ?: return failureResult(key.source, "unsupported image source")

        val bitmap = runCatching {
            when (source) {
                is ImageSourceRef.FileSource -> BitmapFactory.decodeFile(source.path, options)
                is ImageSourceRef.UriSource ->
                    ImageSources.openInputStream(appContext, source)?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    }
            }
        }.getOrNull()

        val diagnostic = when {
            bitmap == null -> failureDiagnostic(key.source, "bitmap decode failed")
            plan.downscaled -> downscaleDiagnostic(key.source, plan)
            else -> null
        }
        diagnostic?.let(::emitDiagnostic)
        return ImageDecodeResult(bitmap, bounds, false, diagnostic)
    }

    private fun failureResult(source: String?, reason: String): ImageDecodeResult {
        val diagnostic = failureDiagnostic(source, reason)
        emitDiagnostic(diagnostic)
        return ImageDecodeResult(null, null, false, diagnostic)
    }

    private fun failureDiagnostic(source: String?, reason: String): ParseDiagnostic = ParseDiagnostic(
        severity = ParseDiagnostic.Severity.ERROR,
        message = "Image could not be decoded: $reason",
        packagePart = source,
        construct = "image-decode-failure",
        recoverable = false,
        code = DiagnosticCode.OTHER
    )

    private fun downscaleDiagnostic(source: String?, plan: ImageDecodePlan): ParseDiagnostic =
        ParseDiagnostic(
            severity = ParseDiagnostic.Severity.INFO,
            message = "Image decoded at ${plan.decodedWidth}x${plan.decodedHeight} " +
                "(sample size ${plan.sampleSize}) to stay within the memory budget.",
            packagePart = source,
            construct = "image-decode-downscale",
            recoverable = true,
            code = DiagnosticCode.OTHER
        )

    private fun emitDiagnostic(diagnostic: ParseDiagnostic) {
        diagnosticSinks.forEach { sink ->
            runCatching { sink(diagnostic) }
        }
    }

    companion object {
        const val DEFAULT_MAX_CACHE_BYTES = 32 * 1024 * 1024
        const val DEFAULT_MAX_CONCURRENT_DECODES = 2
    }
}
