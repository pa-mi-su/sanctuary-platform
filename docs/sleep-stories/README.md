# Bible Stories for Sleep

One Home shelf on iOS, Android, and web replaces **Sleep Stories** and **Sleep Scripture**.
Subtitle: **Peaceful stories rooted in Scripture**. Spanish and Polish labels follow
the same single-collection structure. Story previews, member-only transcripts/audio,
playback controls, guest sign-in prompts, and navigation retain their existing behavior.

## Fresh start — December 4, 2026

The user requested removal of all existing sleep recordings, drafts, and placeholders.
The guarded operator reset withdraws every entry from the shared S3 catalog, removes
active sleep revisions/covers/audio, and clears the retained DEV database copy and its
media tickets/assets/release packages. S3 version history is retained for recovery;
old recordings are not available through the application. No unrelated content,
accounts, favorites, novena progress, admin identities, or audit history is deleted.
Production currently has no sleep tables; its read-only plan is a verified no-op.

V38 applies the same one-time database cleanup during future upgrades, including fresh
installations after the immutable historical seed migrations. It does not run on each
startup and does not clear the shared S3 catalog or subsequently created shared entries.
No previously deployed migration has been edited. The shared source fingerprint is
updated to match the empty DEV source, preserving startup validation.

See [reset operations](../../infra/shared-content/operations/README.md) and the receipts
in `infra/shared-content/sleep-reset-*.json` for the live results. Historical scripts and
recording documents are retained as audit references, not an import queue.

## Add and publish new episodes

1. In Admin > Content library, select **Bible Stories for Sleep** and **Add content**.
2. Enter the title, description, and original spoken transcript. The collection no
   longer has a category selector. New entries retain the internal `story` wire value
   for compatibility with existing clients.
3. Upload a JPEG/PNG cover (up to 5 MB) and MP3/M4A audio (up to 64 MB).
4. Optionally document the biblical foundation in the Scripture-reference field.
   Translation attribution is available where actual translated Scripture is quoted.
5. Save a draft with a change reason, preview, then explicitly publish. Publishing
   still requires an English title/transcript, cover, and uploaded audio. Coming soon
   allows a preview without playback; Draft and Archived remain hidden.
6. Existing edit, archive, restore, pagination, filter badges, private uploads, and
   publication history controls remain intact. Optional Spanish/Polish falls back to English.

DEV edits use the private shared bucket. Production uses that bucket only after its
separate compatible deployment and shared-storage activation. See the
[shared library guide](../../infra/shared-content/README.md).

Legacy `kind=story|scripture` API queries remain compatible; clients combine their
results into a single shelf during the transition. Both contain zero old entries
after the reset. New content uses `story`. Removing old kinds from the wire protocol
would break previously installed clients and is intentionally unnecessary here.

On iOS and Android, the speed control at the top right of a playable story
starts at 1× and offers 0.75×, 1×, 1.25×, 1.5×, and 2×. Changing speed
keeps your place and does not start a paused recording.

Once started on iOS or Android, a story keeps playing when the phone locks
or the app goes into the background. Use the system media controls to pause
or resume at the selected speed. Closing the reader or signing out ends playback. Recordings still
require a connection; this does not add offline downloads or a sleep timer.
