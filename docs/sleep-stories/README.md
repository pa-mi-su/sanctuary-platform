# Sleep Stories and Sleep Scripture

Home on iOS, Android, and web contains Discover (Daily Readings, Patronage, Intentions),
Sleep Stories, and Routines (Rosary, Prayers). The horizontal shelves reuse the
Sanctuary editorial artwork and existing feature destinations. Each topic and sleep placeholder has a distinct cover; the generated artwork prompts and native file paths are recorded in `docs/design/home-artwork-v2.json`.

## Add a recording

1. Deploy the API with migration `V34__sleep_stories.sql` and `V35__sleep_scripture_and_transcripts.sql`. They create the catalog, three original-story drafts with English transcripts, and three Scripture drafts with passage references. No recording is published.
2. Sign into the existing admin workspace and select **Sleep Stories**.
3. Edit a draft or create a recording. Choose **Sleep Story** (original devotional fiction) or **Sleep Scripture** (Bible reading). Enter the English title and optional Spanish
   and Polish titles. Empty translated titles fall back to English.
4. For Scripture, enter the passage reference and approved Bible translation; both are required before publication. Store the narration script in the localized **Transcript** field. The three original English scripts are also saved under `docs/sleep-stories/scripts/`. Scripture drafts contain references only until a translation and recording are chosen.
5. Upload the cover using the existing image tool, or enter its HTTPS URL.
6. Enter a stable HTTPS **Audio URL** for the hosted narration. Audio upload and
   hosting are not introduced by this change; recordings must already be hosted.
   Avoid temporary signed URLs that will expire.
7. Set the display order. Save as **Draft** until the recording and cover are ready.
8. Set availability to **Published**, review, and save with a change reason.

Publishing requires both media references. The existing admin authentication,
optimistic concurrency checks, and audit history apply to Sleep Stories. Returning
a record to Draft removes it from the public catalog on the next client refresh.

`GET /content/sleep-stories?lang=en|es|pl&kind=story|scripture` returns only published records, ordered by
display order and ID, with `id`, `slug`, `title`, `imageUrl`, `audioUrl`, `kind`, `scriptureReference`, and `bibleTranslation`. Omitting `kind` defaults to original stories, preserving existing clients. Drafts and narration transcripts are not exposed by this public endpoint. Media
files remain outside PostgreSQL; the database stores their references.

When no published stories load, mobile clients show three local cards marked
**Coming soon**. These cards cannot start playback. Ready stories open native
foreground playback controls. Background playback, offline downloads, sleep
timers, and audio-upload tooling are not part of this implementation.

## Featured saint

The saint appears directly after Welcome in the main carousel, with a localized gold-accented Featured Saint badge. Its static gold label sits below the softly framed image, matching the other slides. A shared bundled
fallback contains 40 real saint records derived from the existing repository
catalog, with localized names and real photo references. The live catalog replaces
the fallback when available. The selected record is cached to preserve the same
choice through a catalog failure or restart; remote photos still need connectivity.
Local-midnight selection, foreground catch-up, DST handling, and repeat avoidance
remain in place.

## Migration and production safety

The old Sleep Stories migration reused V28, a number previously used by a removed feature in DEV. It is now V34, followed by the additive V35 metadata/transcript migration. V1–V27 remain byte-compatible with the audited production history. There are no learning migrations, broad validation ignores, startup history repairs, or live-data cleanup operations in application startup.

The user-approved one-time DEV cleanup is documented in `docs/releases/2026-11-30-sleep-library-migration-audit.md`. It is not part of deployment. Fresh databases and the production V27 baseline migrate directly to V34/V35 without creating learning tables.

The API PR and deployment workflows run the PostgreSQL integration suite, including the V27 upgrade, preservation of accounts/favorites/reminders/novena progress, draft-only seeding, category separation, required Scripture metadata, and rejection of unexpected checksum changes. Do not edit a migration after it has been applied; use the next unused version for future changes.

Actual recordings have not been created or published. Test each approved HTTPS recording on all clients before publishing. Background playback, downloads, and sleep timers remain outside this implementation.
