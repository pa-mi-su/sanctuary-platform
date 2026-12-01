# Sleep library migration audit — November 30, 2026

## Finding before code changes

The failed DEV API workflow was run 46570969144 at merged commit ee16be07. Revision 67 exited during Spring startup because its V28 Sleep Stories checksum (2006217307) differed from DEV's already-applied V28 checksum (-1474407539). The ECS rollout never replaced the healthy revision 66.

Read-only queries of both live databases established:

| Before cleanup | DEV | PROD |
| --- | --- | --- |
| Applied history | V1–V33 | V1–V27 |
| V28–V33 | Retired learning migrations | Absent |
| Learning tables | 10 | 0 |
| Sleep Stories table | Absent | Absent |

All V1–V27 checksums match production and the retained source. The recent production-to-DEV refresh did not leave the databases with identical migration histories: DEV still contained the retired feature's records. This audit does not establish exactly when those records were added relative to the refresh.

The cost-saving shutdown did not cause the failure. Its enabled schedule is 03:23 America/New_York; the failed rollout was earlier in the evening with desired count 1 and an available database.

## Approved DEV-only remediation completed

The user explicitly approved deletion of the ten retired learning tables and the six matching V28–V33 history records after review of the scope and recovery snapshot.

- Created recovery snapshot `sanctuary-dev-before-learning-cleanup-20261130`; verified it was available before cleanup.
- Rehearsed the exact guarded transaction locally, preserving all 48 unrelated tables and an account fixture.
- Returned DEV ECS to its already-running healthy task definition revision 66, preventing failed revision 67 from racing the cleanup.
- In one transaction, checked the exact six migration versions/scripts/checksums, rejected non-learning foreign-key dependencies, dropped only the ten approved tables with RESTRICT (no CASCADE), and removed only their six history rows.
- Compared fingerprints of every unrelated public table before and after the live cleanup, inside the transaction. The preservation guard passed before commit.
- Verified DEV now has V1–V27 and zero learning tables/retired history rows. Its API returned HTTP 200 with UP and ECS revision 66 completed with one running task.
- Re-read PROD metadata: still V1–V27, no learning table, no sleep table. No production data, schema, ECS service, or deployment was changed.

The snapshot is a recovery option, not an automatic or instant rollback. No DEV cleanup SQL runs as part of application startup or deployment.

## Branch implementation and production upgrade

- Rename the never-successfully-deployed Sleep Stories migration from V28 to V34, preserving its contents.
- Add V35 for original story versus Scripture categories, passage/translation metadata, editable localized transcripts, and draft content.
- Do not restore any retired learning migration or feature.
- Do not suppress Flyway missing/checksum validation, run repair, or rewrite history automatically.
- Production starts at V27 and applies only V34/V35. Missing version numbers do not require placeholder migrations.
- Existing clients keep receiving original stories when the kind parameter is omitted. Both categories remain drafts until an editor supplies approved media and publishes them. Scripture publication additionally requires a passage reference and translation attribution.

## Regression gates

`PublishedMigrationChecksumTest` pins every observed production V1–V27 checksum and verifies the six retired migration files are absent.

`SleepMigrationUpgradeTest` covers a clean database, production V27 upgrade with preserved accounts/favorites/reminders/novena progress, failure with unreconciled retired DEV history, and failure on an unexpected retained-migration checksum change. New drafts remain unpublished and no learning tables are created.

`SleepStoryIntegrationTest` covers draft/publish/withdraw, language fallback, safe media URLs, category separation, invalid category rejection, and Scripture source requirements. Native model checks and web tests cover disabled placeholders and Scripture metadata.

Both API PR and production workflow test jobs already provide PostgreSQL 17 and run these tests. Local execution uses isolated PostgreSQL 15; it never uses the live database for migrations or test fixtures. The actual production rollout and real-recording playback remain future verification steps, not outcomes claimed by local tests.

## Final checks passed

- API: 120 tests passed, one existing stored-novena database audit skipped because its separate local content database is unavailable; zero failures/errors. All new migration and sleep integration tests executed.
- Packaged API startup: prepared an isolated database with the actual PROD V1–V27 migration identities/checksums and schema, then started the packaged application with the prod profile and local-only external-service overrides. Flyway applied exactly V34/V35; health returned 200/UP, both published catalogs returned 200 with drafts hidden, invalid kind returned 400, and zero learning tables were present. No live user data was copied.
- Android: DEV APK build, 70 unit tests, and instrumented test compilation passed. Instrumented UI tests were not device-executed.
- iOS: unsigned DEV simulator build passed. Executable model checks verified legacy story decoding, Scripture metadata, playback readiness, and disabled placeholders. Existing daily-saint regression checks also passed.
- Web: 85 tests and production build passed. Existing bundle/style-budget and qrcode CommonJS warnings remain. Browser checks showed both shelves at desktop and 320px widths, no horizontal page overflow, and six non-playable placeholders.
- Artwork audit passed; workflow isolation passed 12 tests / 204 assertions; git diff whitespace check passed.
- Versions: iOS 1.0.40, Android 1.0.43, web 1.0.40. Upload pipelines still assign store build numbers.

These checks establish the observed V27 production upgrade path. They are not a claim that a live production deployment has occurred. Before promotion, require the PR and deployment checks to pass and confirm the production schema history has not independently changed. No recordings were invented or published; real-media playback and native device visual verification remain outstanding.

## Member-library completion follow-up

The checks above describe the earlier draft-only implementation. The completed
follow-up adds **V36** after immutable V34/V35. It provides six distinct private
covers, all six full transcripts, member-only Coming soon entries, private cover/audio
uploads, byte-range streaming, and editable/archive/restore admin workflows. Public
sleep catalog access is intentionally replaced by authenticated member access on
all three clients; other public content routes keep their existing policy.

V36 creates only sleep media tables and extends sleep_stories. It neither touches
learning tables nor changes retained migration history. The V27 upgrade regression
now applies V34/V35/V36 and checks preserved account/favorite/reminder/novena data,
zero learning tables, and six coming-soon entries. Fresh schema and mismatch-failure
checks also run. No additional live DEV or PROD database changes were made for this
follow-up. Generated cover provenance is in docs/design/sleep-library-covers-v1.json.

Final follow-up results are recorded in the PR. Media access uses two-hour opaque
bearer credentials minted only after member/admin authentication; copied links remain
usable until expiry or withdrawal. Real user-recorded audio and device listening
checks remain pending. Native instrumented UI tests are compiled, not device-run.

### Completion checks

- API: 127 tests executed, 126 passed, one pre-existing separate stored-novena DB audit skipped; zero failures/errors.
- Packaged prod-profile startup against a fresh isolated V27 schema/checksum fixture: V34/V35/V36 applied, health 200, both anonymous sleep catalogs/detail and unknown media 401, six Coming soon records, zero learning tables.
- Web: 90 tests and production build passed. Browser checks with a synthetic local member verified all six distinct covers, detail/transcript screens, guest gating, and a 320px layout without horizontal overflow.
- iOS: unsigned Dev simulator build and executable catalog/model regression checks passed.
- Android: DEV APK, 70 unit tests, and instrumented test compilation passed. UI tests were not device-executed.
- Artwork: all six private cover SHA-256 digests match provenance, existing home artwork audit passed. Workflow isolation: 12 tests / 204 assertions passed.

See docs/sleep-stories/README.md for the exact admin recording-upload/publish workflow.
