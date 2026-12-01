# Parsing & formats

## Supported formats

| Format | Parser | Writer | Notes |
|---|---|---|---|
| DOCX (+ `.docm`, `.dotx`, `.dotm`) | `DocxDocumentParser` / `DocxParser` (`data/parser/docx`) | `DocxDocumentWriter` (`data/writer/docx`) | Pure Kotlin; OPC/ZIP package handling under `docx/opc`, `docx/resolve`, `docx/mapper`. Strict OOXML variants [TODO: verify]. |
| ODT | `OdtDocumentParser` / `OdtParser` (`data/parser/odt`) | `OdtDocumentWriter` (`data/writer/odt`) | ODF `mimetype` entry is authoritative for text vs. other ODF types. |
| DOC (legacy binary) | `DocDocumentParser` (`data/parser/doc`) | — | CFB container + FIB piece-table parser. |
| PDF | `PdfDocumentParser` (`data/parser/pdf`) | — (export via `ui/print`/`domain/export/pdf`) | `AndroidPdfPageRenderer` renders pages to images; result is read-only. |
| RTF | `RtfDocumentParser` (`data/parser/rtf`) | `RtfDocumentWriter` (`data/writer/rtf`) | Tokenizer + parity corpus tests exist. |
| HTML | `HtmlDocumentParser` (`data/parser/html`) | `HtmlDocumentWriter` (`data/writer/html`) | Sniffed by `DocumentFormatResolver`. |
| TXT / Markdown | `PlainTextDocumentParser` (`data/parser/text`) | `TxtDocumentWriter` (`data/writer/txt`) | `PlainTextDecoder`: per-line paragraphs, BOM/UTF-16/cp1252 detection, binary rejection. |

## Key classes

- `DocumentParser` (`data/parser/DocumentParser.kt`) — interface with two entry
  points: `parse()` → `List<DocumentElement>` (legacy projection) and
  `parseWithReport()` → `ParseResult` (rich model + diagnostics).
- `ParserFactory.createRichParser(bytes, mimeType)` / `createLegacyParser(mimeType)`
  — Hilt-injected selection by MIME type.
- `DocumentFormatResolver` — resolves real format from MIME + extension + magic
  bytes + package internals (see `architecture/document-pipeline.md` §1).
- `ParseResult` / `ParsedDocument` (`domain/document`) — rich root aggregate:
  `blocks: List<BlockNode>`, `styles`, `sections`, `headerFooters`, `notes`,
  `comments`, `bookmarks`, `settings`, `diagnostics`, `compatibility`,
  `opaqueParts`, `outline`.
- Writer side: `DocumentWriter` (`data/writer/DocumentWriter.kt`) exposes
  `warnings` for non-fatal fidelity loss; `WriterFactory` maps MIME → writer;
  `DocumentOutputFormatResolver` resolves Save-As targets.

## Cross-cutting

- `data/parser/recovery`, `data/parser/validation`, `data/parser/exception` —
  degraded-parse and error-surface support.
- `data/parser/internal/models` — shared intermediate models used across formats.
- `data/parser/util/OfficePackageSafety` — package-read hardening (zip bombs etc.).
- Opaque parts round-trip: `OpaquePartPolicy` (`domain/packaging`) +
  `DocxOpaquePartRoundTripTest` — policy-gated, partial coverage.
- No Apache POI or external doc libraries (AGENTS.md rule); all parsing is
  in-house Kotlin.
