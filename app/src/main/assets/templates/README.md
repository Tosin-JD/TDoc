# Bundled document templates

Original template content created for TDoc — no third-party assets.

Each logical template (Business letter, Resume, Meeting notes) ships as both
`.docx` and `.odt` packages. `manifest.json` is the catalog consumed by
`AssetTemplateProvider`; the `file` paths are asset paths relative to this
directory's parent (`assets/`).

## Regenerating

The base packages are produced by the app's own writers from
`ParsedDocument` definitions in
`app/src/test/java/com/tosin/docprocessor/data/writer/TemplateAssetGeneratorTest.kt`
(run it once via `GENERATE_TEMPLATES=true ./gradlew :app:testDebugUnitTest --tests "*TemplateAssetGeneratorTest*"`).
Headers/footers are then injected by `scripts/add_template_headers.py` from
the repo root, because the package builders do not emit header/footer parts.

## Preview thumbnails

`previews/*.png` are gallery thumbnails referenced by each manifest entry's
`thumbnail` field (shared per logical template across the .docx/.odt
variants). They are stylized page mockups, not rendered document output.
Regenerate with `python3 scripts/generate_template_previews.py` from the repo
root (pure stdlib, no dependencies).
