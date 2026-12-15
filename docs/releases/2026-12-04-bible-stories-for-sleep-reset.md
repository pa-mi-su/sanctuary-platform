# Bible Stories for Sleep — December 4, 2026

Branch: `codex/bible-stories-for-sleep`, created directly from refreshed `origin/dev`
commit `34720310` (PR #528). No unrelated untracked files were included.

## Changes

- One Bible Stories for Sleep shelf replaces Sleep Stories and Sleep Scripture on
  iOS, Android, and web. Existing card/player layouts, membership checks, transcript
  screens, and navigation are retained. Passage references remain available.
- Admin keeps the existing collection/editor, filters, draft/live state, uploads,
  previews, archive/restore, and audit controls. Its collection is renamed; the category
  selector and differing card category labels are removed. New entries use the
  backwards-compatible `story` value. Old client API kinds remain accepted.
- V38 resets only the retired database collection and its media/tickets/release
  packages on upgrade, including historical seeds on a fresh database. No migration
  checksums were rewritten. Subsequent startups preserve new entries.

## Live reset completed

- Shared S3: 13 catalog entries removed, 48 active media/revision objects removed;
  only the empty catalog remains active under `sleep/`. A reset event is recorded.
  Versioned recovery objects are retained, not exposed as active app content.
- DEV database: 13 records, 11 media assets, and 84 playback tickets removed in a
  transaction. Both release-package tables were already empty. No CASCADE is used;
  foreign keys from unrelated tables cause refusal.
- Source fingerprint updated to the empty DEV source, retaining the startup guard.
- PROD database: read-only plan verified no sleep schema, so no production data
  deletion was needed. Neither API service deployment was changed.
- Both public catalog kinds return empty lists in English, Spanish, and Polish;
  DEV health remains UP. Representative old S3 cover/audio keys return 404. An old
  detail request exposes no content (live anonymous response 401).
- Temporary maintenance tasks were deregistered and private helper uploads removed.
  Counts, version identities, timestamps, and task IDs are in the reset receipts;
  credentials and signed media URLs are not committed.

## Validation

- API full suite: 149 tests, zero failures/errors, one existing stored-novena DB audit
  skipped. This includes fresh/V27/V37 migrations, preserved accounts/favorites/
  reminders/novena progress, one-time reset, media deletion, and security fixtures.
- Additional shared-library regression passed: warmed caches cannot resurrect old
  entries; a new original Bible story with a source reference and no translation
  attribution can be drafted and published into the empty shared catalog.
- Web: 98 tests and production build passed. Existing stylesheet-budget and qrcode
  CommonJS warnings remain.
- iOS: final unsigned DEV simulator build passed.
- Android: 78 unit tests passed; final app and updated instrumented UI test sources
  compile. Instrumented UI tests were not device-run.
- No store uploads, PR creation, or UI deployment was performed. Code changes remain
  on this branch pending review/release; live data cleanup is already effective.
