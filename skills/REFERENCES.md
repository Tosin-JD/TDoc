# Authoritative technical references

- [ECMA-376 Office Open XML](https://ecma-international.org/publications-and-standards/standards/ecma-376/) — normative package, markup, conformance, and compatibility specification. Consult the relevant part and edition; do not infer all behavior from examples.
- [ISO/IEC 29500 catalog](https://www.iso.org/standard/71691.html) — ISO standard record. Full text access may require institutional/purchased access; ECMA editions are a practical public reference, but edition/conformance differences matter.
- [Microsoft Open XML documentation](https://learn.microsoft.com/en-us/office/open-xml/) — implementation guidance and API examples, not a substitute for the normative specification.
- [Microsoft OOXML markup compatibility guidance](https://learn.microsoft.com/en-us/office/open-xml/working-with-markup-compatibility) — compatibility markup practices.
- [Open Packaging Conventions overview](https://learn.microsoft.com/en-us/previous-versions/windows/desktop/opc/open-packaging-conventions-overview) — package parts and relationships overview.
- [Android Canvas graphics](https://developer.android.com/develop/ui/views/graphics) and [Compose graphics](https://developer.android.com/develop/ui/compose/graphics/draw/overview) — platform drawing APIs.
- [Android input and IME](https://developer.android.com/develop/ui/views/touch-and-input) — touch, keyboard, and input guidance.
- [Android adaptive layouts](https://developer.android.com/develop/ui/compose/layouts/adaptive) — window size and adaptive UI.
- [Android accessibility](https://developer.android.com/guide/topics/ui/accessibility) — semantics and accessible interaction.
- [Kotlin documentation](https://kotlinlang.org/docs/home.html) and [coroutines guide](https://kotlinlang.org/docs/coroutines-guide.html) — language and concurrency references.
- [Gradle user manual](https://docs.gradle.org/current/userguide/userguide.html) — build system reference.

## Evidence discipline

When behavior is uncertain, identify the exact OOXML element/attribute and consult the applicable ECMA/ISO clause. Then check Microsoft and LibreOffice behavior with a minimal fixture. State whether the result is a normative requirement, observed producer behavior, or TDoc policy. Google Docs and third-party producers may emit valid but less common markup. Avoid copying substantial specification text; summarize and cite the source.
