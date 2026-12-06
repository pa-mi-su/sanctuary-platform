# Shared sleep content

One private, encrypted, versioned S3 bucket holds the sleep catalog, immutable editorial
revisions, covers, and narration. DEV and PROD APIs point to that same bucket. No user
information or application database credentials are stored there. Other content types
(saints, ordinary prayers, novenas) keep their existing storage. The four guided
Rosary narrations use the same shared-library publishing pattern, described below.

## Guided Rosaries: upload once

In Admin → Prayers & rosary, open a mystery set, select English, Spanish, or
Polish, edit its transcript, and upload or preview an MP3/M4A. **Save shared
draft** makes this edition visible to editors in both connected environments.
**Publish [language] edition** changes what listeners in both see; uploading or
saving a draft alone never replaces a live recording. Remove the recording and
publish a text-only edition to withdraw playback. Other languages, card artwork,
titles, tags, and unrelated prayers are unaffected.

API/Admin must be deployed in each environment. Both API workflows pass the same
`SHARED_SLEEP_CONTENT_BUCKET` and enable the Rosary library when it is configured;
`SHARED_ROSARY_ENABLED=false` explicitly disables it for an environment. This does
not enable the Sleep Stories catalog or move any user data. No mobile contract
change, manual production import, or second upload is required for compatible clients.

Each mystery/language has an ETag-protected draft/live pointer, immutable revisions
with actor/reason/history, and private audio under `sleep/rosary/`, separate from
member-only sleep recordings. Until the first shared publication, existing local
editions stay visible. A previously attached recording can be adopted on explicit
save; unavailable legacy assets must be reconciled first. A shared storage error
fails the request instead of substituting stale local audio. Disabling sharing
restores the local baseline, not the most recently published shared edition.


`catalog.json` is a small shared index. Each item points to a draft revision and an
optional approved live revision. Editing/saving a draft never changes the live pointer.
Publishing advances it atomically; archiving withdraws it. S3 conditional writes prevent
lost changes across environments; immutable revisions plus bucket versioning retain history.

## Prepare storage (does not activate or replace either API)

```sh
aws cloudformation deploy --region us-east-1 \
  --stack-name sanctuary-shared-sleep-content \
  --template-file infra/shared-content/template.yml \
  --capabilities CAPABILITY_NAMED_IAM
```

This creates a new dedicated bucket and adds a policy to the existing DEV/PROD task
roles granting only content-object read/write and bucket listing. It grants no public
access, delete permission, database access, or access to other buckets. CloudFormation
retains the bucket if the stack is deleted. Existing API task roles retain their other policies.

## DEV cutover completed

DEV now serves the shared S3 library. The repository default remains disabled and only
the DEV environment override is enabled. Production has not switched. See
[copy](dev-copy-receipt.json), [readback](dev-readback-receipt.json),
[API verification](dev-api-verification.json), and [activation](dev-activation-receipt.json).

## One-time cutover procedure (audit reference)

1. Set repository variable `SHARED_SLEEP_CONTENT_BUCKET` to the bucket output. Leave
   `SHARED_SLEEP_CONTENT_ENABLED` false. Deploy this API/Admin branch to DEV.
2. In DEV Admin > Shared library, select **Copy existing library**. This reads a consistent
   snapshot of the current DEV sleep records and copies every referenced media file,
   verifying bytes on readback. All existing IDs, slugs, transcripts, status, and audio are
   retained. Built-in covers are copied too. No source database or user tables are written.
   The shared index is created only after every object has been verified. Repeating
   initialization cannot replace an existing shared library.
3. Verify the 13-entry collection (10 Scripture, 3 original stories) and current recordings.
   Avoid editing sleep content between this snapshot and activation. The new shared
   library is not active until the next step; changes to the old DEV database after the
   copy would not be synchronized. DEV startup checks the copied source fingerprint
   and refuses activation if those source records changed, so no edits are silently lost.
   If source edits are necessary, complete them before initialization instead. A changed
   source after copying requires a reviewed reconciliation before activation.
4. Set `SHARED_SLEEP_CONTENT_ENABLED=true` in the **DEV environment only**, keeping the
   repository/production default false, then deploy DEV. API catalog reads and
   Admin sleep edits now use S3. Check covers, protected narration/seek, public previews,
   drafts, and publishing. Empty/unreachable shared storage fails closed; it never
   silently substitutes different DEV/PROD content.
5. After a separate production approval, release the compatible API and enable the
   **production environment** flag. Its deployment uses the same repository bucket. No content import, ZIP transfer, or mobile build
   is required. Production users retain their own accounts, favorites, and progress.

Before step 5, compare any production-only sleep entries/recordings with the chosen DEV
source. This copy does not merge a second database or silently discard production edits.

New entries: Content library > Bible Stories for Sleep > Add content. Upload a cover
and MP3/M4A, save a draft, preview in Admin, then explicitly choose Published. Edits to
approved content open as drafts. Shared changes are listed in Admin > Shared library.

## Access, caching, and rollback

Public previews contain discovery metadata and covers only. Full transcripts/audio still
require the existing member-authenticated endpoint; it issues a two-hour signed S3 GET
URL. The bucket remains private. Cover-only API URLs are stable and cacheable, preserving
native image caches. Audio URLs remain private and do not share cover-cache behavior.
Existing database-backed media tickets continue to work during the rolling deployment.

Turning the shared feature off restores access to the preserved local database copy;
it does not bring later shared edits back into that copy. Prefer restoring a reviewed
prior immutable revision/catalog version for editorial rollback. No automatic S3 deletion
or catalog rollback is provided by the Admin UI in this change.

The old content-release endpoints reject transfers once shared mode is active. The new
Admin screen replaces that transfer UI. Existing release audit tables remain for history.

## December 4 reset

The original 13-entry library has been retired at the user's request. The active
shared catalog starts empty, with a reset audit event; active revisions/media and
the old DEV database content are cleared by the scoped operator procedure. S3
recovery versions are retained. See `sleep-reset-*.json` receipts and the
[reset procedure](operations/README.md). The prior 13-entry counts above describe
the historical cutover, not the current collection.
