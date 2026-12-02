> Superseded by the [shared S3 library](../../infra/shared-content/README.md).
> This document describes the legacy transfer API retained for pre-cutover compatibility.
> The transfer UI has been removed; transfers are rejected when shared mode is active.

# Sleep library content releases

Content releases move selected **Sleep Stories and Scripture** records between separate
Admin environments, including their linked private covers and audio. They never export
or import accounts, favorites, progress, reminders, sessions, or notification settings.
This workflow is implemented in the API and Angular Admin; deploy both before using it.
Migration V37 creates the release review/snapshot tables. No live environment is changed
merely by downloading or staging a package.

## DEV to production

1. Finish editing and uploading recordings in DEV. Open **Content releases** in DEV Admin.
2. Name the release and select the intended records (currently 10 Scripture + 3 stories).
   The list identifies which entries have recordings and which are still pending.
3. Download the release ZIP. It contains the selected fields, a versioned manifest, and
   every referenced cover/audio file, verified with SHA-256. Built-in covers are included
   as private assets, so destination content does not rely on a particular app's resources.
4. Open **Content releases** in the **production Admin**. Check the displayed current API
   address, then upload the ZIP. Review the expanded before/after fields for each entry.
5. Enter a reason and explicitly confirm the reviewed changes, then apply. This is one
   transaction: a conflict or invalid record rolls back the whole release.
6. Open the content library in the destination. Preview images, listen to recordings,
   check transcripts and references, and publish the new drafts when ready.

New records always arrive as **drafts**. Existing records retain their destination
availability while their reviewed fields/media are updated. The source status is shown
for reference; importing a source `published` record does not publish a new destination
record automatically. Incoming media replacements/removals appear in the review.
External/public image/audio URLs are excluded; linked private media is the portable source.
Deploy compatible API/schema versions on both sides; schema mismatches are rejected.

## Conflicts and rollback

A preview saves destination versions and a before snapshot. If content changes after the
preview, apply stops: discard the stale preview, re-upload, and review current differences.
A media UUID with different bytes/type/kind is also rejected rather than overwritten.

After apply, open the release in history to roll it back with a reason and confirmation.
Prior fields and media references are restored. Entries first created by the release are
archived, not deleted, preserving any later user references. Linked media is retained for
restoration and auditing. If any affected entry has been edited since apply, rollback
stops rather than overwrite that edit. Content edits use row locks and version checks.

**Discard preview** removes the staged media for an unapplied release; the library is
unchanged. Applying also clears its staging bytes. Review metadata, snapshots, and audit
history remain. Unapplied previews retain their staged media until discarded.

## Limits and access

Owner-only MFA sessions and the existing Admin custom-header/CORS protections apply to
all release endpoints. No cross-environment credentials are shared or stored by the UI.
Packages contain private recordings: retain approved release ZIPs securely.

Each release supports up to 100 entries, 200 media files, 512 MB total uncompressed media,
and a 4 MB manifest. Covers remain limited to 5 MB; audio to 64 MB per recording. Upload
ZIPs are limited to 512 MB. Split a larger library into multiple named packages. ZIP paths,
duplicate entries, file hashes, schema fields, and referenced assets are checked; files
are never extracted using supplied paths. Temporary ZIP files are deleted after use.
All mutations are audited, including preview, apply, discard, rollback, and record edits.

Local verification uses a dedicated PostgreSQL database, never DEV or PROD:

```sh
ADMIN_TEST_DB_URL=jdbc:postgresql://127.0.0.1:55439/sanctuary_release_test \
  mvn -f apps/api/pom.xml test -Dtest=AdminContentReleasesIntegrationTest
```
