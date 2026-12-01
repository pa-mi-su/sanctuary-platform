# Sleep Stories catalog and mobile shelves

Home on iOS and Android contains Discover (Daily Readings, Patronage, Intentions),
Sleep Stories, and Routines (Rosary, Prayers). The horizontal shelves reuse the
Sanctuary editorial artwork and existing feature destinations. Each topic and sleep placeholder has a distinct cover; the generated artwork prompts and native file paths are recorded in `docs/design/home-artwork-v2.json`.

## Add a recording

1. Deploy the API with migration `V28__sleep_stories.sql`. It creates the catalog
   and three draft editorial placeholders; it does not publish recordings.
2. Sign into the existing admin workspace and select **Sleep Stories**.
3. Edit a draft or create a story. Enter the English title and optional Spanish
   and Polish titles. Empty translated titles fall back to English.
4. Upload the cover using the existing image tool, or enter its HTTPS URL.
5. Enter a stable HTTPS **Audio URL** for the hosted narration. Audio upload and
   hosting are not introduced by this change; recordings must already be hosted.
   Avoid temporary signed URLs that will expire.
6. Set the display order. Save as **Draft** until the recording and cover are ready.
7. Set availability to **Published**, review, and save with a change reason.

Publishing requires both media references. The existing admin authentication,
optimistic concurrency checks, and audit history apply to Sleep Stories. Returning
a record to Draft removes it from the public catalog on the next client refresh.

`GET /content/sleep-stories?lang=en|es|pl` returns only published records, ordered by
display order and ID, with `id`, `slug`, `title`, `imageUrl`, and `audioUrl`. Media
files remain outside PostgreSQL; the database stores their references.

When no published stories load, mobile clients show three local cards marked
**Coming soon**. These cards cannot start playback. Ready stories open native
foreground playback controls. Background playback, offline downloads, sleep
timers, and audio-upload tooling are not part of this implementation.

## Featured saint

The saint appears directly after Welcome in the main carousel, with a localized gold-accented Featured Saint badge. Its gentle floating motion respects reduced-motion/system animation settings. A shared bundled
fallback contains 40 real saint records derived from the existing repository
catalog, with localized names and real photo references. The live catalog replaces
the fallback when available. The selected record is cached to preserve the same
choice through a catalog failure or restart; remote photos still need connectivity.
Local-midnight selection, foreground catch-up, DST handling, and repeat avoidance
remain in place.

## Validation

- iOS DEV simulator build passed; executable saint checks decode all 40 fallback
  records and verify daily persistence, rollover, local date, and DST boundaries.
- Android DEV build and 67 unit tests passed. Shelf routing, placeholder, carousel,
  and navigation instrumented tests compile; they were not run on a device.
- Web: 78 tests and production build passed (existing budget/CommonJS warnings).
- API: clean test run against an isolated local PostgreSQL database: 114 passed,
  one skipped. The new integration checks cover draft creation, required media,
  publication, title fallback, withdrawal, URL constraints, and audit history.
- Workflow isolation: 12 tests, 204 assertions passed.

Interactive device/screenshot parity and real-recording playback remain to be
verified with actual published media. No live database or deployment was changed
during local validation.
