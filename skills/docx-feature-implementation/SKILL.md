---
name: docx-feature-implementation
description: >
  Feature delivery sequence. Activate for implementation, review, or debugging work in this area.
---

# docx-feature-implementation

## Purpose and activation

Feature delivery sequence. Activate when a task changes, investigates, or reviews this area. This skill is independently usable; inspect the current repository and treat existing implementations as authoritative context.

## Scope and concepts

Separate this responsibility from neighboring stages: package parsing interprets source bytes; the document model carries semantic content; style resolution computes effective properties; layout computes geometry; pagination assigns content to pages; rendering draws geometry; editing changes model state; serialization emits package parts. Never collapse these stages into one class.

For this area, model inputs, outputs, invariants, and failure modes explicitly. Preserve source identity and unsupported data where feasible. Distinguish normative OOXML requirements from common Word/LibreOffice behavior and from this application's chosen behavior. OOXML markup is namespace-qualified: compare namespace URI plus local name, not a chosen prefix. Resolve relationships relative to their source part and validate targets.

## Required workflow

1. Inspect repository instructions, current implementation, interfaces, tests, and user changes.
2. Consult relevant primary specification clauses and related skills; distinguish spec requirements, observed Word/LibreOffice behavior, and product policy.
3. Trace data from package/parser through model, editing, layout/rendering, and writer; identify only affected boundaries.
4. Write a small design note with invariants, units, failure/recovery behavior, compatibility risks, and unsupported cases.
5. Implement incrementally at existing boundaries; preserve opaque data and route UI edits through established view-model/command pathways.
6. Add focused tests including negative/malformed cases and round-trip or visual checks when applicable.
7. Run the narrow tests and relevant project compile/build checks when requested or required by repo instructions; report exact commands/results.
8. Document limitations and compatibility evidence. Never claim spec compliance from one fixture.

## Required workflow

1. Inspect repository instructions, current implementation, interfaces, tests, and user changes.
2. Consult relevant primary specification clauses and related skills; distinguish requirements, observed Word/LibreOffice behavior, and product policy.
3. Trace package, parser, model, editor, layout/rendering, and writer boundaries; identify affected components.
4. Record invariants, units, errors/recovery, compatibility risks, and unsupported cases.
5. Implement incrementally at existing boundaries; preserve opaque data and follow established UI mutation pathways.
6. Add focused positive, negative, malformed-input, round-trip, or visual tests as applicable.
7. Run relevant checks and report exact commands/results. Document limitations; do not claim broad compatibility from one fixture.

## Implementation guidance

- Read the relevant existing interfaces, tests, and neighboring skills before designing changes. Reuse established conventions rather than replacing the architecture.
- Keep the core document technology in Kotlin and independent of Android UI classes. Android-specific APIs belong behind replaceable adapters. Do not use a library to replace the project's core parser, model, layout, renderer, or writer.
- Define units and coordinate spaces at boundaries. Make defaults explicit and sourced from document properties or documented policy; do not hardcode paper, font, or formatting assumptions.
- Represent unsupported structures as diagnostics and retained opaque data when possible. Never silently discard information on a successful save.
- Make malformed-input behavior deterministic and bounded. Return structured errors or recovery diagnostics; do not convert corruption into plausible but misleading content.
- Prefer simple, testable Kotlin types and narrow interfaces. Add abstractions only where they isolate a real change boundary.

## Constraints and common mistakes

Do not conflate specification requirements with application policy. Do not assume all DOCX files are Transitional OOXML, that XML element order is irrelevant, that all content is in `word/document.xml`, or that rendering can be made identical across engines. Avoid global mutable state, UI types in core models, silent fallback, and whole-document recomputation when a proven incremental path exists. Avoid unsupported dependencies; repository policy forbids Apache POI and other document-processing libraries as core engines.

## Testing and expected output

Add focused unit tests for semantics, boundary cases, malformed inputs, and preservation. Where applicable, test package integrity, round trips, Word/LibreOffice fixtures, and performance on large inputs. Report changed boundaries, behavior, known limitations, and exact verification performed. Expected work product: a narrowly scoped implementation/design with tests and explicit unsupported cases.

## Related skills

Use `skills/SKILLS.md` for combinations and sequence. Common companions include `ooxml-architecture`, `document-model-design`, `document-serialization-integrity`, `docx-security`, and the relevant testing skill.

## References

- ECMA-376: https://ecma-international.org/publications-and-standards/standards/ecma-376/
- Microsoft Open XML documentation: https://learn.microsoft.com/en-us/office/open-xml/
- OPC overview: https://learn.microsoft.com/en-us/previous-versions/windows/desktop/opc/open-packaging-conventions-overview
- Android Canvas: https://developer.android.com/develop/ui/views/graphics
- Compose graphics: https://developer.android.com/develop/ui/compose/graphics/draw/overview
- Kotlin: https://kotlinlang.org/docs/home.html
- Gradle: https://docs.gradle.org/current/userguide/userguide.html
