# Sleep Stories and Sleep Scripture

Home on iOS, Android, and web contains Discover (Daily Readings, Patronage, Intentions),
Sleep Stories, and Routines (Rosary, Prayers). The horizontal shelves reuse the
Sanctuary editorial artwork and existing feature destinations. Each topic and sleep placeholder has a distinct cover; the generated artwork prompts and native file paths are recorded in `docs/design/home-artwork-v2.json`.

## Ready for your audio

All six entries have distinct Sanctuary artwork, descriptions, full English transcripts,
and detail/player screens on iOS, Android, and web. Three original stories and three
Sleep Scripture readings are initially **Coming soon** for signed-in registered users.
Guests can browse both shelves and open a large cover/summary preview. Each guest preview shows a Play Session button. Tapping it opens an unlock modal with Sign in, Register, and Dismiss. Dismiss closes only the modal and leaves the preview open; The back arrow or a short left-edge swipe on the preview returns to Home. Full transcripts and audio remain member-only.
No recording is invented or published.

The Scripture readings use the public-domain Catholic Douay–Rheims, Challoner revision.
Their annotated and spoken-only scripts, source links, and recording notes are in
`docs/sleep-stories/scripture/`. The Good Shepherd uses Psalm 22:1–6 (23 in modern
numbering); the other readings are Psalm 4:2–10 and Matthew 11:28–30. Original fiction
scripts remain in `docs/sleep-stories/scripts/`.

## Add, edit, publish, or remove content

1. Deploy the API migrations V34, V35, and V36 and matching app/web updates.
2. Sign into the existing admin workspace and choose **Sleep Stories & Scripture**.
3. Open one of the six prepared entries. Its title, description, cover, transcript,
   category, and Scripture attribution are already populated. All remain editable.
4. Upload your **MP3 or M4A recording, up to 64 MB**, using the private audio upload.
   Preview it before publishing. No separate hosting setup or public URL is needed.
5. Select **Published**, review the confirmation, and save with a change reason.
   Publishing requires a cover, English transcript, uploaded audio, and (for Scripture)
   passage reference and translation. Keep **Coming soon** to show a member preview
   without playback, or **Draft** to hide unfinished content.
6. To add content, create an entry in the same collection, choose its category, fill
   its content, choose a supplied cover or upload a JPEG/PNG up to 5 MB, then upload
   audio. Optional Spanish/Polish text falls back to English when empty.
7. **Remove entry** archives it; it disappears on the next client refresh and its
   existing media links are revoked. Restore it by changing Availability and saving.
   No app release is required for catalog changes.

Existing admin authentication, optimistic concurrency, and audit history apply.
Media is stored privately in PostgreSQL, following the platform's existing database
image-storage pattern. Built-in covers are API resources available through the public preview as well as member/admin flows. Member/admin
requests mint opaque media credentials valid for two hours; tokens are hashed in
storage, responses disable caching, and audio supports byte-range seeking with
bounded 256 KiB database reads. These are bearer links: a copied link remains usable
until expiry or withdrawal. They are not permanent public media URLs or DRM.

`GET /content/sleep-previews?lang=en|es|pl&kind=story|scripture` and
`GET /content/sleep-previews/{slug}?lang=...` expose public cover, title, summary,
category, source attribution, and availability for visible entries only. They always
return empty audio/transcript fields, even for published recordings. Archived/draft
entries stay hidden. No new database migration is needed for this preview flow.

`GET /content/sleep-stories?lang=en|es|pl&kind=story|scripture` requires a valid member
session and returns visible Coming soon/Published entries. Omitting kind defaults
to stories. `GET /content/sleep-stories/{slug}?lang=...` is also authenticated and
includes the full transcript. Draft/archived records are hidden. Clients clear
member content on logout and pause/close playback.

Player screens support foreground play/pause and seeking once an approved recording
is uploaded. Your actual recording still needs a listening check on all three clients
before publication. Background playback, offline downloads, and sleep timers are
outside this change.

## Featured saint

The saint appears directly after Welcome in the main carousel, with a localized gold-accented Featured Saint badge. Its static gold label sits below the softly framed image, matching the other slides. A shared bundled
fallback contains 40 real saint records derived from the existing repository
catalog, with localized names and real photo references. The live catalog replaces
the fallback when available. The selected record is cached to preserve the same
choice through a catalog failure or restart; remote photos still need connectivity.
Local-midnight selection, foreground catch-up, DST handling, and repeat avoidance
remain in place.

## Migration and production safety

The old Sleep Stories migration reused V28, a number previously used by a removed feature in DEV. It is now V34, followed by additive V35 metadata/transcript and V36 private member-library migrations. V1–V27 remain byte-compatible with the audited production history. There are no learning migrations, broad validation ignores, startup history repairs, or live-data cleanup operations in application startup.

The user-approved one-time DEV cleanup is documented in `docs/releases/2026-11-30-sleep-library-migration-audit.md`. It is not part of deployment. Fresh databases and the production V27 baseline migrate directly to V34/V35/V36 without creating learning tables.

The API PR and deployment workflows run the PostgreSQL integration suite, including the V27 upgrade, preservation of accounts/favorites/reminders/novena progress, six member previews, private media, category separation, required Scripture metadata, and rejection of unexpected checksum changes. Do not edit a migration after it has been applied; use the next unused version for future changes.
