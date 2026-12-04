# DEV shared-library cutover operations

These scripts implement the authorized DEV-only copy and its before/after verification.
They refuse a different AWS account, bucket, source database, or API service. They do not
change production or open database networking. Java compilation/audio decoding use the
operator's macOS tools; the maintenance task uses the deployed Java 21 API image.

## Copy and independent readback

```sh
python3 infra/shared-content/operations/copy-dev-library.py prepare --state /tmp/shared-copy-state.json
python3 infra/shared-content/operations/copy-dev-library.py copy --state /tmp/shared-copy-state.json
python3 infra/shared-content/operations/copy-dev-library.py verify --state /tmp/shared-copy-state.json
python3 infra/shared-content/operations/copy-dev-library.py cleanup --state /tmp/shared-copy-state.json
```

Prepare before activating shared mode. The helper runs with the existing DEV task role
and only the existing DB-password secret, inside the existing DEV network. It loads the
shared-library classes from the deployed API image, uses verified PostgreSQL TLS and a
read-only/repeatable-read transaction, copies the required objects, and verifies all
fields and every media byte. Initialization cannot overwrite an existing catalog.
Readback compares the original cutover snapshot, not later intentional shared edits.

A temporary encrypted private S3 helper and task definition are removed by cleanup.
The source database, shared catalog/media, and audit logs are retained. The state file
is private and should not be committed. Copy/readback receipts contain hashes/counts,
not passwords, access tokens, or signed media URLs.

## Before/after API verification

```sh
python3 infra/shared-content/operations/verify-dev-library.py baseline --state /tmp/shared-qa-state.json
# Activate only DEV, wait for the new task to be healthy and the old task to drain.
python3 infra/shared-content/operations/verify-dev-library.py check --state /tmp/shared-qa-state.json
python3 infra/shared-content/operations/verify-dev-library.py cleanup --state /tmp/shared-qa-state.json
```

The verifier creates one disposable DEV member with invitation messaging suppressed.
Its random credentials stay in a 0600 temporary file. It compares public/member content
and transcript hashes in English, Spanish, and Polish; cover/audio hashes; stable cover
URLs; signed versus unsigned media access; web CORS; HTTP range seeking; and Apple audio
decoding/non-silent PCM output. No application login/profile endpoint is called.
Cleanup deletes only this generated QA member and its private state/live-payload files.

The private live payload was additionally decoded using the unchanged iOS `SleepStory`
model, confirming three playable recordings and three non-playable coming-soon stories.
These are protocol, model, and decoder checks; they are not a manual physical-phone UI test.

## Completed cutover

- Merged API image: `43867bc14af5a12eb10c255798c090c4bc2f5d75`.
- DEV task revision 71 → 72 changed only `SANCTUARY_SHARED_CONTENT_ENABLED` to `true`.
- DEV environment variable is `true`; repository default remains `false` for production.
- 13 entries (10 Scripture, 3 original stories), 13 covers, and 3 uploaded recordings.
- Source records and availability preserved: 3 published, 3 coming soon, 7 drafts.
- Production task revision 37 is unchanged.

The initial activation workflow caught a test-environment leak: the deployment flag was
also inherited by Maven tests before AWS credentials were configured. The already-tested
API image was activated through the normal ECS rolling deployment with its one flag
changed. The accompanying workflow fix pins tests to isolated local storage, with a
regression check, so future pipelines do not contact live S3 during their test stage.

## User-requested fresh start — December 4, 2026

The reset is a separate explicit operator action. It is never an HTTP endpoint or an
application-startup S3 deletion. The scope is all existing sleep content only.

1. `reset-shared-sleep.py plan --state /tmp/sleep-reset.json` checks AWS account,
   dedicated bucket/prefix, versioning, and catalog format; saves catalog/version
   identities in a private operator state file.
2. `reset-sleep-database.py prepare --stage dev --state /tmp/sleep-db-reset.json`,
   then `plan` with the same arguments, inspects the five sleep-only tables inside
   the existing private VPC. A schema without sleep tables returns a no-op.
3. `reset-shared-sleep.py apply --state /tmp/sleep-reset.json` conditionally replaces
   the exact reviewed catalog with an empty one and records the reset event. It
   removes only the previously enumerated active sleep revisions and media. Prior
   S3 versions remain recoverable. Do not run while an editor is saving content.
4. `reset-sleep-database.py apply --stage dev --state /tmp/sleep-db-reset.json`
   deletes only sleep stories, sleep tickets/assets, and legacy sleep release packages
   in one transaction. Foreign keys from unrelated tables cause refusal; no CASCADE.
5. `reset-shared-sleep.py finalize --state /tmp/sleep-reset.json` requires the verified
   empty DEV receipt and updates the cutover fingerprint. Verify public previews and
   old cover/media links no longer expose the retired content.
6. Run the database helper's `cleanup` action to deregister temporary tasks and remove
   private helper artifacts. Keep only non-secret counts/version identities in Git.

Use `--stage prod` only for an explicitly authorized production operation. The
December 4 production plan found no sleep schema, so no production deletion was needed.
V38 provides the future upgrade/fresh-install database reset; shared content requires
this operator procedure and cannot be silently repopulated from a database copy.

A successful apply is not automatically repeatable: plan again only after reviewing
new content. If the procedure is interrupted, inspect the saved state and receipts;
never blindly overwrite a changed catalog or re-delete newly created episodes.
