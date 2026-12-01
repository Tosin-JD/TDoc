# Features

Feature docs map user-facing capabilities to the code that implements them.
The authoritative checklist of intended features is `zz_plan/features.md`
(WF-xxx work items, audited 2026-11-19); these docs describe what exists in code
today.

## Feature map

| Area | Doc | Key code |
|---|---|---|
| Format detection, parsing, writers | [parsing-and-formats.md](parsing-and-formats.md) | `data/parser`, `data/writer`, `ParserFactory`, `WriterFactory`, `DocumentFormatResolver` |
| Editor UI, editing ops, rendering | [editor-and-rendering.md](editor-and-rendering.md) | `ui/editor`, `EditorViewModel`, `EditorSession`, `ThumbTextField`, `domain/editor` |
| Page layout / pagination | [pagination.md](pagination.md) | `domain/pagination`, `ui/editor/layouts`, `core/rendering` |
| Open/save/SAF, recents, templates, drafts, security gates | [file-operations.md](file-operations.md) | `DocumentRepository`, `ui/home`, `ui/browser`, `data/draft`, `data/templates`, `domain/security` |

## Reading `zz_plan/features.md`

- `[x]` = implemented enough to be usable; `[ ]` = missing/stubbed/partial.
- "**partial**" notes mean some layer exists but the feature isn't complete
  end-to-end — check the doc for which layer is missing.
- Known MVP gaps called out in the plan: find/replace, word count, hyperlink
  insertion, horizontal-line insert, footnote/endnote & comment editing UI,
  track-changes accept/reject, style management UI, mail-merge execution,
  open-with intents, cloud providers, atomic file writes.
