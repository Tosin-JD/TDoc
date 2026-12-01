# File operations, home, templates, security

## Repository & SAF

- `DocumentRepository` (`data/repository/DocumentRepository.kt`) is the file I/O
  boundary: `readDocumentFromUri`, `saveDocumentToUri`, `getFileName`,
  `getMimeType`, `getFileSize`, `createNewDocument`,
  `createDocumentFromTemplate`, plus SAF ops `renameDocument` (WF-A21),
  `moveDocument` (WF-A23), `createDocumentInTree` (WF-A24), `copyDocument`
  (WF-A22/A24). Impl: `DocumentRepositoryImpl`; browser listing:
  `DocumentBrowserRepositoryImpl`.
- `data/local` — `DocumentTreePermissionStore` (persisted SAF tree grants),
  `EditorPreferences`, `HomePreferences`, `ThemePreferences`, `dao/` +
  `entities/` for recents. [TODO: verify database class name — no `Room`
  references found under `data/local` by quick grep.]

## Screens & view models

- `ui/home/` — `HomeScreen`, `HomeViewModel`, `HomeScreenState`, filters/sort/
  search, star/unstar, `HomeFileLaunchers`, `TemplateGalleryScreen` +
  `TemplateGalleryViewModel`, `AssetThumbnailLoader`,
  `RecentFileMetadataResolver`, `CreateDocumentFormat`.
- `ui/browser/` — `BrowserScreen`/`BrowserViewModel`: SAF document-tree browser
  (WF-A20).
- `ui/draft/` — `DraftRecoveryDialog`, `DraftRecoveryViewModel`.
- `domain/usecase` — `LoadDraftsUseCase`, `RestoreDraftUseCase`,
  `SaveDraftUseCase`, `DiscardDraftUseCase`.
- `data/draft/DraftRepository(Impl)` — autosave snapshot storage.
- `data/templates/` — bundled templates in `app/src/main/assets/templates`;
  `TemplateCatalogLoader`, `TemplatePackageCopier`, `TemplateProvider`.
- `ui/settings/` — settings, diagnostics (`DiagnosticsSettingsViewModel`,
  `CrashRecoveryViewModel`); `data/diagnostics` — `LocalFileCrashReporter`,
  `CrashReportingParseDiagnosticsReporter`, `DiagnosticRedactor`,
  `TDocCrashHandler`, `ParseDiagnosticsReporter`.

## Security model

- `domain/security/activecontent` — `ActiveContentPolicy`,
  `ActiveContentAssessment`, `MacroOpenPolicy`/`MacroOpenResult`/
  `MacroOpenDecision`: documents with macros are gated behind an open-mode
  decision in `DocumentOpenFlow` (`PendingMacroOpen`).
- Other security subpackages: `encryption`, `signature`, `irm`, `restriction`,
  `inspection` — mostly policy/model layer; enforcement depth
  [TODO: verify per feature].
- `domain/export` — `FidelityContract`, `ExportFormatCapabilityPolicy`,
  `PageSelectionPolicy`, `PageRangeParser`; Save-As/copy/move/rename policies in
  `domain/document` (`SaveAsDocumentPolicy`, `CopyDocumentPolicy`,
  `MoveDocumentPolicy`, `RenameDocumentPolicy`, `ExportDocumentPolicy`,
  `DiagnosticsPolicy`).

## Document lifecycle actions

`EditorViewModel` file actions cover open, save, save-as, rename, copy, move,
export, share — see `EditorViewModelFileActionsTest` and `zz_plan` WF-A items.
