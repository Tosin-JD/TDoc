# Shared architecture principles

These apply across the skill collection and describe the target direction, not a claim that every layer is already platform-neutral.

1. Kotlin is the primary implementation language.
2. Keep core document processing independent of Android UI classes; isolate platform facilities behind adapters.
3. Do not delegate core DOCX parsing, document modelling, layout, rendering, editing, or serialization to an existing document-processing library. Supporting infrastructure is acceptable when its purpose and limits are understood. Repository AGENTS.md additionally prohibits Apache POI and other document-processing dependencies.
4. Keep package/XML parsing, semantic modelling, style resolution, layout, pagination, drawing, editing, and serialization as distinct responsibilities.
5. Give interfaces clear inputs, outputs, units, invariants, and failure behavior.
6. Avoid unnecessary abstractions and premature optimization; build features incrementally.
7. Make complex features independently testable.
8. Preserve information wherever possible, including unknown parts and unsupported XML.
9. Prioritize correctness before speed; measure before optimizing.
10. Derive page dimensions, fonts, and formatting from document properties and explicit fallback policies.
11. Test important behavior with unit, package, round-trip, compatibility, and rendering tests as appropriate.
12. Bound resource use for large and hostile documents.
13. Make platform-specific functionality replaceable where practical.
14. Understand each dependency's role before adding it; do not introduce document-engine dependencies.

## Current repository context

The repository currently uses Kotlin 2.2.10, Android Gradle Plugin 9.1.1, Gradle Kotlin DSL, and modules `:app` and `:benchmark`. The app uses Jetpack Compose. Existing code includes pure-domain document models and editing policies, DOCX and other format parsers under `data/parser`, DOCX writers under `data/writer`, pagination/layout and rendering code, and Android text/canvas adapters. This is a mature Android-first codebase, not a blank-slate architecture. Evolve existing boundaries after inspecting them; do not migrate modules or introduce Kotlin Multiplatform without a concrete need.

Project-specific editing constraints: editable text must use `ui/editor/renderer/ThumbTextField`; all mutations route through `EditorViewModel` into `documentElements` and `syncDocumentState(hasUnsavedChanges = true)`; `TextSpan.text` newline is a soft break, block boundaries are paragraph breaks. Check repository `AGENTS.md` before editing.
