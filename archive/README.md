# Archive

This directory contains **historical / reference-only** materials that
are **not part of the current Android runtime, backend runtime, build
infrastructure, CI/CD, Docker deployment or tests**.

These files have been moved here from the project root during the
runtime-safe cleanup performed on 2026-05-17 (see
`FINAL_PROJECT_RUNTIME_AUDIT.md`, §11 «Что оставить, что удалить, что
перенести в архив»).

## Subdirectories

### `historical-audits/`
Stale audit documents from March–April 2026 that describe outdated
assumptions (Firebase SDK presence, debug-fallback signing, multi-module
architecture as current) which contradict the actual runtime described
in `FINAL_PROJECT_RUNTIME_AUDIT.md`.

- `ANDROID_RELEASE_AUDIT.md` (2026-03-23) — claims Firebase BOM/SDK
  are included; contradicts `app/build.gradle.kts`.
- `DEVICE_COMPATIBILITY_AUDIT.md` (2026-04-08) — claims active Firebase
  SDKs.
- `CODE_REVIEW.md` (2026-04-08) — historically described `architecture/
  skeleton/` as the full codebase.

### `historical-plans/`
Outdated planning documents, superseded by
`WORK_COMPLETION_REPORT.md` (May 2026).

- `PLAN.md` (2026-04-21)
- `PLAN нужный ТОЧНО.md` (2026-04-27)

### `historical-specs/`
- `technical_specification.json` — original diploma technical
  specification with Firebase / Firestore / FCM assumptions; does not
  reflect the actual Ktor + PostgreSQL + Room runtime.

### `migration-firestore-to-pg/`
Scripts and runbook for the Firestore → PostgreSQL data migration
(`RUNBOOK.md`, `etl_firestore_to_pg.py`, `firestore_export.js`,
`firestore_cleanup.js`, `verify_migration.py`). The migration has been
completed; these scripts are kept only as historical record.

## Restoring

To restore any file back to the project root:

```bash
git mv archive/<subdir>/<file> .
```

Restoration should always be paired with an explicit update to
`FINAL_PROJECT_RUNTIME_AUDIT.md` and, if relevant, to the thesis text
(`Дипл_АКТУАЛИЗИРОВАН.docx`).
