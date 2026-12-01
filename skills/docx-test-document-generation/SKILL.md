---
name: docx-test-document-generation
description: >
  Controlled DOCX fixture design. Activate for implementation, review, or debugging work in this area.
---

# docx-test-document-generation

## Purpose and activation

Controlled DOCX fixture design. Activate when a task changes, investigates, or reviews this area. This skill is independently usable; inspect the current repository and treat existing implementations as authoritative context.

## Scope and concepts

Separate this responsibility from neighboring stages: package parsing interprets source bytes; the document model carries semantic content; style resolution computes effective properties; layout computes geometry; pagination assigns content to pages; rendering draws geometry; editing changes model state; serialization emits package parts. Never collapse these stages into one class.

For this area, model inputs, outputs, invariants, and failure modes explicitly. Preserve source identity and unsupported data where feasible. Distinguish normative OOXML requirements from common Word/LibreOffice behavior and from this application's chosen behavior. OOXML markup is namespace-qualified: compare namespace URI plus local name, not a chosen prefix. Resolve relationships relative to their source part and validate targets.

## Fixture design

Generate minimal fixtures with deterministic XML and stable metadata for each behavior; keep hand-authored golden fixtures where generator output could repeat the same bug. Cover text and mixed runs, whitespace, styles/themes, numbering/restarts, tables/merges/nesting, images/relationships, headers/footers, sections, fields, links, revisions, Strict namespaces, unknown parts, large inputs, malformed XML/ZIP, and security limits. Record the intended producer/conformance variant and expected semantics. Validate generated packages with ZIP/XML/relationship checks. Keep fixtures small and add a separate stress corpus for scale tests.

## Fixture design

Use deterministic, minimal packages; retain hand-authored fixtures when a generator could reproduce the same defect. Cover mixed runs and whitespace, styles/themes, numbering/restarts, merged and nested tables, media and relationships, headers/footers, sections, fields, hyperlinks, revisions, Strict namespaces, unknown parts, large archives, malformed XML/ZIP, and resource limits. Record producer and conformance variant. Validate generated ZIP entries, XML, content types, and relationships. Keep stress fixtures separate from focused regression fixtures.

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
