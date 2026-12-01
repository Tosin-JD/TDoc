package com.tosin.docprocessor.data.draft

import android.content.Context
import com.tosin.docprocessor.data.parser.ParserFactory
import com.tosin.docprocessor.data.writer.DocumentOutputFormatResolver
import com.tosin.docprocessor.data.writer.WriterFactory
import com.tosin.docprocessor.domain.draft.DocumentDraft
import com.tosin.docprocessor.domain.draft.DraftRecoveryPolicy
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.MimeTypes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-private draft store (WF-A30/A31). Each draft is a payload file written by
 * the regular document writers plus a `<stem>.json` metadata sidecar, both in
 * `filesDir/drafts/`. Metadata carries the source URI, file name, format,
 * timestamp and schema version required for crash recovery.
 */
@Singleton
class DraftRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val writerFactory: WriterFactory,
    private val parserFactory: ParserFactory
) : DraftRepository {

    private val draftsDir: File
        get() = File(context.filesDir, "drafts").apply { mkdirs() }

    override suspend fun saveDraft(documentKey: String, document: ParsedDocument) {
        saveDraft(draftMetadata(documentKey, document), document)
    }

    override suspend fun saveDraft(draft: DocumentDraft, document: ParsedDocument) {
        withContext(Dispatchers.IO) {
            val mimeType = draft.mimeType.ifBlank { mimeTypeFor(document) }
            val extension = extensionFor(mimeType)
            val file = draftFile(draft.documentKey, extension)
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.outputStream().use { output ->
                val writer = writerFactory.createWriter(mimeType)
                if (writer != null) {
                    writer.write(document, output)
                } else {
                    // Text-ish fallback: writers only cover office formats.
                    output.writer(Charsets.UTF_8).use { it.write(plainText(document)) }
                }
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
            writeMeta(metaFile(draft.documentKey), draft.copy(mimeType = mimeType))
            // A re-save may change the container format; drop stale payloads.
            deletePayloadFiles(draft.documentKey, keep = file)
        }
    }

    override suspend fun loadDraft(documentKey: String): ParsedDocument? =
        loadDraftResult(documentKey)?.document

    override suspend fun loadDraftResult(documentKey: String): ParseResult? {
        return withContext(Dispatchers.IO) {
            val file = payloadFile(documentKey) ?: return@withContext null
            val mimeType = DocumentOutputFormatResolver.resolve(
                file.name,
                MimeTypes.fromExtension(file.extension)
            )
            val bytes = runCatching { file.readBytes() }.getOrNull()
                ?: return@withContext null
            if (bytes.size > DraftRecoveryPolicy.MAX_DRAFT_BYTES) return@withContext null
            val parser = parserFactory.createRichParser(bytes, mimeType)
                ?: return@withContext null
            runCatching {
                parser.parseWithReport(bytes.inputStream()).getOrNull()
            }.getOrNull()
        }
    }

    override suspend fun listDrafts(): List<DocumentDraft> {
        return withContext(Dispatchers.IO) {
            draftsDir.listFiles { f -> f.extension == "json" }
                .orEmpty()
                .mapNotNull { meta ->
                    val json = runCatching { meta.readText() }.getOrNull()
                    val draft = json?.let(DocumentDraftSerializer::deserialize)
                    if (draft == null || payloadFile(draft.documentKey) == null) {
                        // Corrupted or orphaned metadata: remove it and any
                        // leftover payload so it cannot resurface.
                        meta.delete()
                        deletePayloadFilesByStem(meta.nameWithoutExtension)
                        null
                    } else {
                        draft
                    }
                }
                .sortedByDescending { it.modifiedAt }
        }
    }

    override suspend fun deleteDraft(documentKey: String) {
        withContext(Dispatchers.IO) {
            metaFile(documentKey).delete()
            deletePayloadFiles(documentKey)
        }
    }

    override suspend fun deleteAllDrafts() {
        withContext(Dispatchers.IO) { draftsDir.deleteRecursively() }
    }

    override suspend fun cleanupOldDrafts(maxAgeMs: Long): Int {
        return withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            listDrafts().count { draft ->
                val expired = DraftRecoveryPolicy.shouldCleanupDraft(
                    draft.modifiedAt, now, maxAgeMs
                )
                if (expired) deleteDraft(draft.documentKey)
                expired
            }
        }
    }

    private fun draftMetadata(documentKey: String, document: ParsedDocument): DocumentDraft {
        val uri = runCatching { android.net.Uri.parse(documentKey) }.getOrNull()
        return DocumentDraft(
            id = documentKey,
            documentKey = documentKey,
            sourceUri = documentKey.takeIf { it.startsWith("content://") || it.startsWith("file://") },
            fileName = uri?.lastPathSegment?.substringAfterLast('/')?.ifBlank { null }
                ?: "draft-${fileStem(documentKey).take(8)}",
            mimeType = mimeTypeFor(document),
            sourceFormat = document.sourceFormat,
            modifiedAt = System.currentTimeMillis()
        )
    }

    private fun writeMeta(file: File, draft: DocumentDraft) {
        file.writeText(DocumentDraftSerializer.serialize(draft))
    }

    private fun metaFile(documentKey: String): File =
        File(draftsDir, "${fileStem(documentKey)}.json")

    private fun payloadFile(documentKey: String): File? {
        val stem = fileStem(documentKey)
        return draftsDir.listFiles()
            ?.firstOrNull { it.nameWithoutExtension == stem && it.extension != "json" }
    }

    private fun deletePayloadFiles(documentKey: String, keep: File? = null) {
        deletePayloadFilesByStem(fileStem(documentKey), keep)
    }

    private fun deletePayloadFilesByStem(stem: String, keep: File? = null) {
        draftsDir.listFiles()
            ?.filter {
                it.nameWithoutExtension == stem &&
                    it.extension != "json" &&
                    it != keep
            }
            ?.forEach { it.delete() }
    }

    private fun draftFile(documentKey: String, extension: String): File =
        File(draftsDir, "${fileStem(documentKey)}.$extension")

    private fun fileStem(documentKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(documentKey.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun mimeTypeFor(document: ParsedDocument): String = when (document.sourceFormat) {
        SourceFormat.ODT -> MimeTypes.ODT
        SourceFormat.RTF -> MimeTypes.RTF
        SourceFormat.HTML -> MimeTypes.HTML
        SourceFormat.TXT -> MimeTypes.PLAIN_TEXT
        // DOC has no writer; PDF is read-only and never autosaves. Everything
        // else (DOCX, UNKNOWN) round-trips best as DOCX.
        else -> MimeTypes.DOCX
    }

    private fun extensionFor(mimeType: String): String = when (mimeType) {
        MimeTypes.ODT -> "odt"
        MimeTypes.RTF -> "rtf"
        MimeTypes.HTML -> "html"
        MimeTypes.PLAIN_TEXT -> "txt"
        else -> "docx"
    }

    private fun plainText(document: ParsedDocument): String =
        document.blocks.joinToString("\n") { block ->
            when (block) {
                is com.tosin.docprocessor.domain.document.model.BlockNode.Paragraph ->
                    block.inlines.joinToString("") { inline ->
                        when (inline) {
                            is com.tosin.docprocessor.domain.document.model.InlineNode.Text -> inline.text
                            else -> ""
                        }
                    }
                is com.tosin.docprocessor.domain.document.model.BlockNode.Heading ->
                    block.inlines.joinToString("") { inline ->
                        when (inline) {
                            is com.tosin.docprocessor.domain.document.model.InlineNode.Text -> inline.text
                            else -> ""
                        }
                    }
                else -> ""
            }
        }
}
