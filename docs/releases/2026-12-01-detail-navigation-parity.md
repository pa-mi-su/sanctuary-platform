# Detail headers, Android backdrop, and short edge-back navigation

Branch: codex/consistent-detail-back-navigation, based on DEV 6d7c7da0.

## Behavior

- Story and Scripture detail headers now use a circular Back arrow on the left and
  the gold lock / Members only label on the right on iOS, Android and web.
- Android full-screen pages draw the Sanctuary backdrop behind transparent status
  and navigation bars while content keeps safe insets. A scoped non-floating
  ComponentDialog host avoids the old Compose floating dialog's top strip/height
  restriction. Parent secure-window flags, composition context, lifecycle cleanup,
  system Back, nested prompts, and ordinary alert/picker presentation are preserved.
- Shared edge-back accepts an inward swipe beginning in the first 24 logical units
  and moving at least 48 units, with predominantly horizontal movement. Interior,
  reverse and vertical gestures do not navigate. Root tabs do not acquire a fake
  previous page.
- iOS extends the existing simultaneous edge-back modifier in screen coordinates to
  sleep detail, settings/sections, inbox, legal documents and account form steps;
  existing saint/novena/prayer/search/parish/image/shared-link screens inherit the
  shorter policy. Enabled state prevents a story swipe dismissing an open auth flow.
- Android adds the handler to shared full-screen detail/search/About/legal/readings
  pages, settings/inbox slide pages, account form steps, expanded images and the
  sleep unlock prompt. System Back continues to close one presentation at a time.
- Web adds a shared edge directive to detail and unlock dialogs, account forms,
  settings/inbox/legal/secondary pages. Events stop at the innermost successful
  handler. Desktop mouse drags and cancelled pointers do not navigate.
- iOS unlock popovers explicitly retain Sign in, Register and Dismiss; Dismiss
  closes the prompt and leaves the reading open.

## Validation

- Android: 71 unit tests, DEV APK and 14 device-run UI regressions on a disposable
  API 35 emulator: header back, short edge-back, vertical scrolling, carousel,
  search, tabs, unlock dismissal, and actual full-screen system Back. Screenshot
  regression checks that the status-area backdrop has no sharp solid-strip colour
  jump. Nested system Back dismisses unlock first, then the reading. Source API 37
  UI tooling currently fails before test interactions due to its changed InputManager
  API, so device-run results here are explicitly API 35.
- iOS: unsigned DEV simulator build; executable edge policy tests; actual simulator
  touch verification of the header, vertical Home scroll, a short edge swipe back
  from Scripture to Home, and all three unlock actions with modal-only Dismiss.
  Edge policy executable is added to the existing iOS pipeline verification step.
- Web: 94 tests and production build, including shared edge policy, cancellation,
  disabled state, header layout bindings, and closing only the topmost unlock layer.
- Existing artwork audit, workflow isolation (12 tests/204 assertions), and whitespace
  checks pass. No API or database changes, deployments, recordings or live content edits.

Versions: iOS/web 1.0.43; Android 1.0.46.
