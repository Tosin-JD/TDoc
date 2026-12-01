# TDoc Feature Roadmap — WF-I detailed implementation plan

## 1.22 [WF-I] Images, media, drawings, shapes, and objects — Detailed implementation plan (WF-I10–WF-I23)

> **Scope note:** This section covers `WF-I10` through `WF-I23`.
> Companion per-item implementation plans live in `TODOI5.md` through
> `TODOI23.md` (one `.md` file per WF item), plus `TODOI24.md`, `TODOI25.md`
> for shared architecture, test strategy, and a consolidated test plan.

### External design principles (metastructural, not item-specific)

1. **Model-first.** Every authored picture/drawing/shape state — fill/stroke,
   wrap mode, anchor position, rotation, border, effects, text-box content —
   lives in the domain model (`FrameStyle`, `DocumentElement.Image`,
   `DocumentElement.Drawing`, `BlockNode.TextBox`, plus a new
   `PictureStyle`/`ShapeStyle` data class). Parsing projects to these models;
   writers materialise them; renderers consume them. No formatting state
   exists in UI state.
2. **UI mutates only via `EditorViewModel`.** Image/shape edits go through
   `EditorViewModel` → `documentElements` → `syncDocumentState(hasUnsavedChanges
   = true)`. No composable may mutate `documentElements` directly
   (AGENTS.md).
3. **Render-first, edit-second.** Print/mobile rendering already resolves
   `FrameStyle` (anchor, size, rotation, wrap, fill, stroke) and draws image
   placeholders for drawings. The priority is: (a) export existing parsed
   picture data faithfully, (b) add editing UI for the already-rendered
   properties, (c) add shape creation/edit.
4. **Round-trip fidelity.** Every edit must survive Open → Save → Reopen and
   Open → Export DOCX/ODT → Re-parse. DOCX uses DrawingML; ODT uses drawing
   frames. Writers currently need extension points for wrap, anchor, rotation,
   and style properties.
5. **Typed errors.** `OpaqueNode` is the escape hatch for unrenderable
   constructs (charts, smartart, OLE, equations). New features must reuse it
   rather than silently dropping content.

### Work order (agile, 3-week slot, 2-week overlap with WF-S3/WF-S8 print
### rendering — the two areas are concurrent: shapes need print rendering to
### prove themselves)

1. **Week 1 — Picture model & wrap/position/anchor controls** (WF-I10, I11, I12,
   I13, I14)
   - Extend `FrameStyle` + `DrawingInfo` with explicit wrap/position/rotation
     fields.
   - Add the property-editor controls (no rendering changes yet).
   - Wire alt-text/caption editing (already partly exists: `ImagePropertiesSheet`).
2. **Week 1-2 — Editor + shared picture sheet** (WF-I12, I13, I14)
   - Create a shared `PictureFormatSheet` that replaces the scattered
     `CharacterFormatSheet`/`ParagraphFormatSheet` picture properties.
   - Expose in `EditorToolbar` (`onPictureFormatClick`).
3. **Week 2 — Shape creation** (WF-I15, I16)
   - `ShapeType` enum; `ShapeStyle` model (fill, outline, effects).
   - Insert-shape toolbar on selection; drag-to-create on print canvas.
4. **Week 2-3 — Text boxes & embedded text** (WF-I17, I18)
   - `BlockNode.TextBox` → `DocumentElement.Drawing` with rich-text payload.
   - WordArt: a styled text shape with `TextStyle`.
5. **Week 3 — Charts, SmartArt, icons, OLE, equations** (WF-I19–I23)
   - Charts: data model + chart XML mapping + edit UI.
   - SmartArt: diagram node/connector model.
   - Icons: media library + icon substitution.
   - OLE: `DocumentElement.EmbeddedObject` edit flow.
   - Equations: OMML import/export; text-image fallback.
6. **Week 3-4 — Media & SVG** (WF-I24, I25) — separate, lower priority
   (they are excluded from the main WF-I10-I23 scope and can be done in parallel
   or after).

### Test plan (unified)

- **Unit tests** (JVM): all pure domain logic — `FrameStyle` equality, wrap
  parsing, anchor resolution, shape insertion policy, picture style diffs.
- **Parser unit tests** (JVM): `DocxDrawingMapper`, `OdtFrameMapper`,
  `OdtImageParser` with XML fixtures; `DocxPictureStyleParser` — fixture
  OOXML files under `src/test/resources`.
- **Instrumented tests**: image/shape rendering in `DocumentElementRenderer`,
  `PrintElementRenderer` (draws the picture), drag-to-resize behavior,
  text-box content editing, chart editing.
- **Round-trip tests**: create a picture → save DOCX → re-open → assert
  `FrameStyle` unchanged; same for ODT.
- **Golden tests**: snapshot render of images with all wrap modes on a real
  device; compare pixel diffs on the same device (not across versions of the
  Compose rendering engine).

### Cross-cutting persistence & export surfaces to modify

| Surface | Change needed |
|---|---|
| `FrameStyle` / `DrawingInfo` | Add `wrapStyle`, `rotationDegrees`, `positionX/Y`, `fillColor`, `strokeColor`, `border`, `effects` |
| `DocxDrawingMapper` | Write `wrapStyle`, `rotation`, anchor type (`inline`/`anchor`), extent, fill, stroke into DrawingML (`wp:anchor` vs `wp:inline`, `a:prstGeom`, `a:solidFill`, `a:ln`, `a:effectLst`) |
| `OdtFrameMapper` | Write frame XML (`draw:frame`, `draw:text-box`, `style`) |
| `DocxPictureStyleParser` (new) | Parse picture style → `PictureStyle` |
| `OdtPictureStyleParser` (new) | Parse style → `PictureStyle` |
| `DocxPictureStyleWriter` (new) | Write `PictureStyle` back |
| `DocxDrawingWriter` (extend) | Write shapes/images with wrap/anchor/stroke/fills |
| `OdtFrameWriter` (extend) | Write frames with geometry/fill/border |
| `ImagePropertiesSheet` | Reuse for all `DocumentElement.Image` + `DocumentElement.Drawing` |
| `ShapeStyleSheet` (new) | Property UI for shapes (fill/stroke/effects) |
| `PrintElementRenderer.renderImage`/`renderDrawing` | Apply wrap/anchor/rotation to placement (format `canvas` transform, not just the image itself) |
| `MobileContentPolicy` | Route `TextBox` and `Drawing` to the correct editable surface |
| `DocumentElement.Template`/`LegacyElementAdapter` | Add `Drawing`/`EmbeddedObject` to the projection |

### Risks & mitigations

| Risk | Mitigation |
|---|---|
| `FrameStyle` grows too large | Split into `FrameGeometry`, `FrameWrap`, `FrameAnchor`, `ShapePaint`, `ShapeEffects` |
| Wrap-mode export differs between DOCX and ODT | Write per-format attributes independently; test with a golden DOCX/ODT pair |
| DrawingML anchor vs inline complexity | Use `wp:inline` for all new shapes (simplest); anchor only where the imported document already has it |
| Text-box edit UI in print layout | Turn `ActivePrintElementEditor` into a generic `EditableArea` that handles any `BlockNode` inside a `TextBox` |
| Charts/SmartArt render as opaque placeholders | Keep opaque as fallback; show a placeholder with an edit button that opens the chart/smart-art sheet |

### Dependencies

- Shared picture contract: `FrameStyle`, `DrawingInfo`, `PictureStyle`,
  `ShapeType`, `ShapeEffects`, `PictureWrapKind`.
- Editing contract: `EditorViewModel` handlers, `EditorToolbar` callbacks,
  `PictureFormatSheet`, `ShapeStyleSheet`.
- Rendering: `PrintElementRenderer`, `MobileContentPolicy`, `DocumentElementRenderer`.
- Export: `LegacyDocumentExportAdapter`, `DocxDrawingMapper`, `OdtFrameMapper`,
  `DocxPictureStyleParser`/`OdtPictureStyleParser`, writer extensions.
