# Public sleep previews and protected listening

Branch: codex/sleep-public-previews, based on DEV merge 052bb7cd.

Guests now browse the real Sleep Stories and Sleep Scripture shelves. A card opens
a full-screen mobile detail with larger cover, title, category, description and
Scripture source. Sign in and Register open the corresponding existing account
forms; Dismiss closes the detail and returns to Home. Sanctuary colors and the six
existing covers are retained. Signed-in users keep the existing transcript/audio
experience. Admin additions, edits and archive/restore affect previews dynamically.

New public /content/sleep-previews list/detail endpoints deliberately return only
discovery fields, with empty transcript/audio values for both Coming soon and
Published entries. The existing /content/sleep-stories endpoints remain authenticated.
No database migrations, Flyway history changes or live data edits are involved.

Validation: API 128 executed, 127 passed and one pre-existing separate stored-novena
audit skipped; web 90 tests and production build passed; Android DEV APK, 70 unit
tests and instrumented test compilation passed; unsigned iOS DEV simulator build
passed. Browser verification used the real API and isolated local DB: all six guest
cards, larger story/Scripture summaries, Sign in/Register destinations, and Dismiss
to Home. Native instrumented UI tests were compiled, not device-executed.

Versions: iOS 1.0.41, Android 1.0.44, web 1.0.41. No recording was added or published.
