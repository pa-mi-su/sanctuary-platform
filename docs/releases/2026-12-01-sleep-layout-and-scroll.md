# Sleep detail sizing, Play Session unlock, and Home scrolling

Based on DEV 771b9eb5 (merged PR #508).

## Changes

- iOS story detail content is explicitly bounded to the available viewport (760pt maximum). The full cover is fitted into a 3:2 region, capped at 360pt high. It cannot propose its intrinsic image width to enlarge the scroll content. Titles and summaries wrap inside that width.
- Android and web also fit the complete cover, cap it at 360dp/px, and constrain detail width on phone and tablet layouts. Sanctuary artwork/colors are preserved.
- Guests see a summary and Play Session button. Play Session opens a separate unlock modal explaining member access with Sign in, Register, and Dismiss. Dismiss closes only the unlock modal; the story stays open. The story Close action returns to Home. Existing member playback/transcript access remains protected.
- Replace iOS Page TabView plus its unrestricted drag recognizer with a native horizontal pager that rejects vertical pans before recognition. Home's parent scroll view can handle swipes starting on slides. Page dots, looping sentinel pages, automatic rotation, and pause behavior remain.
- Keep Android's native horizontal pager and add a parent vertical-scroll regression. Web retains touch-action: pan-y and clears cancelled pointer gestures.
- Versions: iOS/web 1.0.42; Android 1.0.45. No API/schema/deployment changes.

## Validation

- Web: 91 tests and production build passed; regressions cover modal-only dismissal, auth actions, and vertical/cancelled gestures.
- Browser QA with the actual API and isolated local database: 320, 390, 768 and 1024px detail widths, no horizontal overflow, object-fit: contain, cover height capped at 360px. Play Session opened unlock choices; Dismiss returned to the same Bethlehem summary without revealing audio/transcripts.
- iOS unsigned DEV simulator build passed. Simulator Home launched/rendered. Interactive native touch checks were unavailable because native UI access was locked; no claim of device-executed gesture verification is made.
- Android DEV APK, 70 unit tests and instrumented test compilation passed. Added Play Session/modal-dismiss/auth and vertical-swipe-over-carousel regressions; instrumented tests were compiled, not device-run.
- Artwork audit passed; workflow isolation 12 tests / 204 assertions passed; whitespace check passed.

No recordings were added or published. Real-recording listening and native device gesture checks remain release verification steps.
