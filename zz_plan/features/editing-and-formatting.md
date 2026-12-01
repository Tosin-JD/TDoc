# TDoc Feature Roadmap — Editing and formatting (WF-C..F)

## 1.3 [WF-C] Text editing and selection

- [x] **WF-C1** Type text into paragraph blocks
- [x] **WF-C2** Type text into heading blocks
- [x] **WF-C3** Basic caret placement and dragging (caret drags and arrow keys cross block boundaries through `SelectionDragController` + `TextFlowSelectionPolicy`)
- [x] **WF-C4** Basic text selection inside editable fields
- [x] **WF-C5** Custom thumb-friendly selection handles (**partial**: paragraph/heading fields use `ThumbTextField` handles with no platform toolbar/duplicate handles; table/object text is not yet covered)
- [x] **WF-C6** Editing paragraph fragments across page breaks
- [x] **WF-C7** Create a new paragraph on Enter
- [x] **WF-C8** Distinguish soft line breaks from paragraph breaks
- [x] **WF-C9** Insert explicit page/section/column breaks from the editor (**partial**: column break UI gated on multi-column sections)
- [x] **WF-C10** Backspace/delete across block boundaries (**partial**: print fragments only merge at logical block boundaries)
- [x] **WF-C11** Long-press word selection
- [x] **WF-C12** Select word, sentence, paragraph, page, or entire document (`expandSelectionTo` granularities + select-all)
- [x] **WF-C13** Cross-page and cross-element selection (**partial**: mobile cross-element selection is complete via `CrossSelectionPolicy` + `SelectionSurfaceRegistry`; print fragments share the policy, but read-only cross-page selection in `PrintSelectionEngine` is still limited to one page)
- [x] **WF-C14** Copy rich formatted text
- [x] **WF-C15** Cut rich formatted text
- [x] **WF-C16** Paste rich formatted text (`PasteMode.KEEP_SOURCE` + HTML/TDoc payloads)
- [x] **WF-C17** Paste plain text (`PasteMode.PLAIN_TEXT` / `pastePlainText`)
- [x] **WF-C18** Paste options: keep source formatting / merge formatting / plain text (`PasteOptionsSheet` + `PasteMode`)
- [x] **WF-C19** Undo (`undo()` via `EditHistory`)
- [x] **WF-C20** Redo (`redo()` via `EditHistory`)
- [x] **WF-C21** Multi-step undo history (`EditHistory` + `HistoryCoalescePolicy`)
- [x] **WF-C22** Autosave during editing (`AutosaveCoordinator`)
- [x] **WF-C23** Edit text inside table cells (`updateTableCell` + editable `TableWidget` cells)
- [x] **WF-C24** Edit headers and footers (`HeadersFootersSheet` + `updateHeaderFooterSpans`)
- [x] **WF-C25** Edit image captions and alt text (`updateImageMetadata` + `ImagePropertiesSheet`/`PictureFormatSheet`)
- [x] **WF-C26** Edit text boxes and drawing text (**partial**: `updateObjectText` covers shapes/text boxes/WordArt via `ObjectDataSheet`; arbitrary DrawingML text not covered)
- [ ] **WF-C27** Edit footnote/endnote bodies
- [ ] **WF-C28** Edit comment bodies
- [ ] **WF-C29** Edit field results directly
- [ ] **WF-C30** Track-changes-aware editing
- [ ] **WF-C31** Suggesting mode (**partial**: UI state exists only)
- [x] **WF-C32** Read-only document selection/copy in preview (mobile preview keeps `SelectionContainer`; print preview uses `PrintSelectionEngine` long-press/drag selection, currently single-page)
- [x] **WF-C33** Drag and drop text blocks (`BlockDragController` + `moveDraftBlock`/`moveElementById`)
- [ ] **WF-C34** Non-contiguous/multi-range selection
- [ ] **WF-C35** Text-to-speech
- [ ] **WF-C36** Voice dictation

## 1.4 [WF-D] Character formatting

Current state: many character properties are parsed/rendered/exported, but there is no formatting toolbar implementation for applying them to selections.

- [x] **WF-D1** Render/import bold text
- [x] **WF-D2** Render/import italic text
- [x] **WF-D3** Render/import basic underline
- [ ] **WF-D4** Render/import underline styles and colors (**partial**: `UnderlineKind` styles applied via `CharacterFormatSheet`; underline colour not exposed)
- [x] **WF-D5** Render/import strikethrough
- [x] **WF-D6** Render/import superscript and subscript
- [x] **WF-D7** Render/import font size
- [x] **WF-D8** Render/import exact font family selection (**partial**: font picker in `CharacterFormatSheet` + `FontFamilyResolver`; system families only, no bundled/custom font assets)
- [x] **WF-D9** Render/import text color
- [x] **WF-D10** Render/import highlight color
- [ ] **WF-D11** Render/import character shading
- [ ] **WF-D12** Render/import small caps
- [ ] **WF-D13** Render/import all caps correctly (**partial**: model/parser fields exist; renderer path has known inconsistencies)
- [x] **WF-D14** Render/import letter spacing in print path (**partial**: letter-spacing presets in `CharacterFormatSheet`; not consistently exposed in mobile editing)
- [ ] **WF-D15** Render/import kerning
- [x] **WF-D16** Render/import hidden text display control (`toggleShowHiddenText` + `HiddenTextPolicy` in style mapper)
- [ ] **WF-D17** Render/import language tagging and complex-script shaping
- [x] **WF-D18** Render/import RTL/bidi character handling (**partial**: `BidiPolicy` + paragraph Direction section; complex-script shaping limited)
- [ ] **WF-D19** Render/import text effects: shadow, outline, emboss, engrave, glow
- [x] **WF-D20** Render/import hyperlink appearance (**partial**: `LinkAppearancePolicy` + renderer styling; no click/navigation or editing)
- [x] **WF-D21** Apply character formatting from the editor (`CharacterFormatSheet` → `applyCharacterFormat`)
- [x] **WF-D22** Font picker (`CharacterFormatSheet` font family row)
- [x] **WF-D23** Font size picker (`CharacterFormatSheet` size presets)
- [x] **WF-D24** Text color picker (`CharacterFormatSheet` colour row)
- [x] **WF-D25** Highlight color picker (`CharacterFormatSheet` highlight swatches)
- [ ] **WF-D26** Underline style/color picker (**partial**: underline-kind picker exists; no underline colour picker)
- [x] **WF-D27** Clear character formatting (`clearCharacterFormatting`)
- [x] **WF-D28** Format painter (`activateFormatPainter`/`applyFormatPainter`)
- [x] **WF-D29** Change case: UPPER, lower, Title Case, Sentence case, tOGGLE (`changeCase` + `CaseTransformPolicy`)
- [x] **WF-D30** Character style gallery and application (`characterStyleEntries`/`applyCharacterStyle`)
- [x] **WF-D31** Character spacing dialog (**partial**: letter-spacing presets in `CharacterFormatSheet`; no full dialog)
- [ ] **WF-D32** Embedded/bundled document fonts
- [ ] **WF-D33** Font fallback for CJK and symbol fonts

## 1.5 [WF-E] Paragraph formatting

- [x] **WF-E1** Render/import paragraph alignment: left, center, right, justified, distributed
- [x] **WF-E2** Render/import left/right indentation
- [x] **WF-E3** Render/import first-line and hanging indentation
- [x] **WF-E4** Render/import space before/after
- [x] **WF-E5** Render/import line spacing: single, 1.5, double, exact, at least
- [x] **WF-E6** Render/import keep-with-next, keep-lines, page-break-before in model/pagination (**partial**: model support exists; verify all rules in paginator)
- [x] **WF-E7** Render/import widow/orphan control (**partial**: paginator implements a basic two-line rule)
- [x] **WF-E8** Render/import outline level for headings/navigation
- [ ] **WF-E9** Custom tab stops and tab leaders
- [ ] **WF-E10** Paragraph borders and shading
- [ ] **WF-E11** Contextual spacing and mirror indents
- [ ] **WF-E12** Hyphenation control
- [x] **WF-E13** Paragraph direction RTL/LTR (`DirectionSection` in `ParagraphFormatSheet` + `BidiPolicy`)
- [x] **WF-E14** Apply paragraph formatting from the editor (`ParagraphFormatSheet` → `applyParagraphFormat`)
- [x] **WF-E15** Paragraph formatting dialog/sheet (`ParagraphFormatSheet`)
- [x] **WF-E16** Paragraph style gallery (`paragraphStyleEntries`/`applyParagraphStyle`/`clearParagraphStyle`)
- [x] **WF-E17** Increase/decrease indent controls (`increaseIndent`/`decreaseIndent` + sheet steppers)
- [x] **WF-E18** Paragraph spacing controls (space before/after + line-spacing presets in `ParagraphFormatSheet`)

## 1.6 [WF-F] Lists and numbering

- [x] **WF-F1** Import/render unordered bullet lists
- [x] **WF-F2** Import/render ordered numbered lists
- [x] **WF-F3** Import/render nested/multilevel lists
- [x] **WF-F4** Import/render list markers with decimal, letter, roman, and bullet formats
- [x] **WF-F5** Import/render per-list numbering state and start overrides
- [x] **WF-F6** Create lists from the editor (`createList` + `ListFormatSheet`)
- [x] **WF-F7** Change bullet symbol/font/size (`ListFormatSheet` custom bullet/size controls)
- [x] **WF-F8** Change numbering format: decimal, lowerLetter, upperLetter, lowerRoman, upperRoman, ordinal text, custom (`ListFormatSheet` format chips + custom template)
- [x] **WF-F9** Multilevel list template editor (`ListFormatSheet` per-level text/bullet/start)
- [x] **WF-F10** Restart numbering at selected item (`restartListNumbering`)
- [x] **WF-F11** Continue numbering from previous list (`continueListFromPrevious`)
- [x] **WF-F12** Set starting number/value (`setListStartValue` + "Start at" field)
- [x] **WF-F13** Legal numbering style (1, 1.1, 1.1.1) (`ListTemplate.LEGAL`)
- [x] **WF-F14** Checkbox/content-control lists (`ListTemplate.CHECKBOXES` + `toggleListCheckbox`)
- [x] **WF-F15** List indentation controls (`changeListIndent` + promote/demote)
- [x] **WF-F16** Promote/demote list items (`promoteListItems`/`demoteListItems`)
- [x] **WF-F17** Remove list formatting while preserving text (`removeListFormatting`)

