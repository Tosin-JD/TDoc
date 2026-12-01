# Conformance corpus sources

All files below are **self-generated** by TDoc's own in-memory
package writers and `DeterministicZip` in test code; no third-party
or downloaded documents are included. Regenerate with
`TDOC_WRITE_CONFORMANCE_FIXTURES=true` (or the equivalent
`-Dtdoc.writeConformanceFixtures=true` system property) and review the
expected JSON diff afterwards.

- Generator version: `tdoc-conformance-generator/1.0`
- License: `GPL-3.0-or-later (project test fixtures)` (same as the project test sources)
- Origin: TDoc unit-test fixture factories (`DocxRoundTripFixtureFactory`, `OdtRoundTripFixtureFactory`)

| File | Category | SHA-256 | Description |
|---|---|---|---|
| `docx/docx-runs.docx` | feature | `da7406be62b19302e8061a252e1dffc805f623b6466e737770e8633be410c476` | DOCX bold/italic/underline/strike, colour, size, hyperlink, field |
| `docx/docx-paragraphs.docx` | feature | `005ab3acc9386361479d84c2fb332091f64d124042552b5977eb30f77b6ef872` | DOCX alignment, indents, spacing, keep-next, outline level |
| `docx/docx-lists.docx` | feature | `bbd98423a3bc7ab513177ef51c3181177b5084f109ba395a2fa3945951174f19` | DOCX multilevel, restart, checkbox |
| `docx/docx-tables.docx` | feature | `fcb3aa92edfe7a1c373bb68477a5fc9f23d796b2d23321cdaba7fbfaf354fe3d` | DOCX spans, borders/shading, header row, nested table |
| `docx/docx-images.docx` | feature | `23f30c560bc4488846844e9e9e1dfab47a45b2db3c738e6f70544d2040e09b6c` | DOCX resource part, alt text, wrap/geometry, caption |
| `docx/docx-sections.docx` | feature | `b59b4bd718630e67670fd7e5b5cab95e9db9b845c38ea17d137f70d206240a14` | DOCX page geometry, columns, first/even headers and footers |
| `docx/docx-review.docx` | feature | `99ba29437b419db50da675de59429daaff25765c1efb56298fdfe54a5035ec2d` | DOCX comments, insertion/deletion, format change |
| `docx/docx-opaque.docx` | feature | `6d911326f5c92b32ae831f6ccc4bc2b12694a8ea891b38a4d323a2efc0bb6048` | DOCX unknown part preserved with a diagnostic |
| `docx/docx-styles.docx` | feature | `1c0928119cd748f7fcbe9b3d63e9d1572024ffa931f3aabc4b9e3ea57aa51ee7` | DOCX named paragraph/character styles |
| `odt/odt-text_nodes.odt` | feature | `56fee8aa708b1123dd2adbbc48125228f3fa43000e40d27d0a21379ccd93d509` | ODT spans, links, spaces/tabs/line breaks |
| `odt/odt-styles.odt` | feature | `7f6ab3db1ce3ccfb3685990e1cacc81bd02f9b9859a7c8c4f3954eaf37788aab` | ODT automatic + named paragraph/character styles |
| `odt/odt-lists.odt` | feature | `06d4b4bb6e2674353c85df89a1efa2f1ea8389f73c4fe50d2672dc16f32ea06c` | ODT ordered/unordered, multilevel, checkbox |
| `odt/odt-tables.odt` | feature | `be062b376bdd67c6ca063a04a15c03df73c5c6a4884d614d9fd9ae025b1d60dd` | ODT cells, spans, header row, nested content |
| `odt/odt-frames.odt` | feature | `b4632b687e166f16cbe0b3b840a26ae597dcfabb5ee9d8c0d86e52e1ee410ea0` | ODT frame/image, alt text, wrap/anchor, caption |
| `odt/odt-fields.odt` | feature | `178814cfee7743e6fb76fdb12f915383870c8fd6ccab3a53d98c45844a18c861` | ODT page number/count fields with cached results |
| `odt/odt-sections.odt` | feature | `ecc06a26a4326098e5d0d1e5e1e79c7a1b2d51bfc494566a6941f25346ef59ae` | ODT page geometry, headers/footers, master page |
| `odt/odt-notes_review.odt` | feature | `52099570623c8f702b4c5f96974ceb2b8940de8266d13179df2965cfb020fa42` | ODT notes/revisions preserved as opaque where unsupported |
| `odt/odt-opaque.odt` | feature | `4a0be5672525b4496bcacbf56592b51e6608ecd6ed437381fd45a2d4419e8c17` | ODT unknown part preserved with a diagnostic |
| `docx/docx-macro-enabled.docx` | variant | `e5a08981622db301d0a9016ccb55c4478720ec4cdc3d848cbacd11dda3a793b1` | Macro marker part; must warn, never execute or re-emit macros |
| `docx/docx-strict-variant.docx` | variant | `8ac4df5dd538725cab6e769e752be19ea66a7fde80a63a8b98d95e0f4fb432fe` | Strict OOXML (purl.oclc.org) namespace variant of the paragraph fixture |

Hostile and edge cases (XXE, ZIP-slip, malformed XML, encrypted ODT,
empty body, Unicode) are built in memory by `ConformanceRunner.inMemoryCases()`
so dangerous payloads are never committed as binaries. Their expected
summaries live in `expected/`.
