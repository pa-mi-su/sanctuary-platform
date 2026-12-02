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
