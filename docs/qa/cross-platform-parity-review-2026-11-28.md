# Cross-platform appearance and behavior review — November 28, 2026

## Sign-off status

The shared appearance contract and the automated checks below pass. **This is not a complete live-account or every-physical-device sign-off.** An authorized DEV account was used for the live checks listed below. Native UI automation could not attach to the simulator/emulator apps; native evidence therefore combines production-component runtime harnesses, production API/repository integration checks, source review and builds. Do not interpret a source review or a simulated repository response as a live authenticated test.

Reference branches were refreshed: `main` at `0fefd19`, `dev` at `267e199`. Work remains on `codex/home-feature-carousel` and PR #497. No release, environment promotion, or store upload is performed by this review.

## Corrections made in this pass

- Replaced remaining custom iOS switch/destructive RGB values with shared semantic colors. Notification card borders and account initials now use sage/teal roles instead of white overlays.
- Aligned native primary/secondary pill shapes and their border colors. Disabled account actions use raised sage and muted text. Busy actions retain their existing submission guards.
- Removed the Android calendar search button's second white outline and internal fill layer. Its height now grows with content; the Material button owns its surface and outline.
- Replaced the Android readings background literal and decorative brand RGB values with shared roles.
- Matched calendar weekday labels for English, Spanish, and Polish. Web formerly remained English; Android Polish abbreviations formerly differed from iOS.
- Removed web Rosary search to match the native catalog behavior, retaining search for ordinary prayers.
- Removed Support/Home explanatory copy claiming the retired liturgical calendar was available, in all three languages.

## Screen/state inventory

Every active screen family is represented below. “Source” means review of routing, callbacks, shared components and theme usage; it does not mean every live state was opened on a device.

| Screen/state family | iOS source | Android source | Web source | Evidence and remaining coverage |
| --- | --- | --- | --- | --- |
| Home, shortcuts, native carousel, logo | `HomeView`, `AppShellView` | `HomeLanding`, `AuthenticatedShell` | `HomePageComponent`, header | Shared role/asset checks; native builds. Browser Home bounds checked. Native looping/pause/reduced-motion code retained. Desktop Home retains its earlier composition; the carousel was originally scoped to iOS/Android. |
| Saints date calendar | `SaintsCalendarView`, grid/cell/card | `SaintsCalendarScreen`, shared grids/cells | `SaintsPageComponent` | Day/week/month, labels, date-query checks, calendar layout harnesses and rendered navigation tests. |
| Novenas date calendar | `NovenasCalendarView`, shared calendar UI | `NovenasCalendarScreen`, shared grids/cells | `NovenasPageComponent` | Same calendar coverage; search and return navigation tested. |
| Saint/novena search | `SearchViews`, list views | `SearchListSheet`, `ContentCard` | Saints/Novenas list modes | Source, compilation, rendered web transitions. Live native result/detail interaction remains a manual check. |
| Prayers and Rosary catalogs | `PrayersSearchView` | prayer/Rosary search sheets | `PrayersPageComponent` | Source and web navigation/search-mode regression. Browser empty/error layouts checked; not live-content certification. |
| Intentions and patronage | `TermSearchView` | `TermSearchSheet` | `TermSearchPageComponent` | Source, common results/cards, web language/render coverage and patronage browser bounds. Native multi-result selection not live-tested in this pass. |
| Saint detail | `SaintDetailView` | `SaintDetailSheet` | content detail modal | Source and web detail tests. Favorite/share/reminder callbacks retained. Live web favorite mutation checked; native button interaction remains unverified. |
| Novena detail/progress | `NovenaDetailView`, `UserProgressStore` | `NovenaDetailSheet`, `MainViewModel` | detail modal/facade | Restart/duplicate-save/error-state regressions pass; live persistence and independent native decoding checked; complete native UI flow remains unverified. |
| Prayer/Rosary detail and expanded image | `PrayerDetailView`, expanded image | `PrayerDetailSheet`, expanded image dialog | content detail modal | Source, builds and web detail tests. External share sheet differs by OS. |
| Me, favorites and active novenas | `MeView` | `MeScreen` | `MePageComponent` | Source; completed-novena section remains removed. Live web favorite persistence, sign-out and native collection decoding checked; native favorite button flows remain unverified. |
| Authentication: landing/login/register/confirmation/forgot/reset | `AccountAccessView` | `AccountAccessScreen/Content` | `AuthPageComponent` | Source, web lifecycle/validation tests, native keyboard harness and Android busy-action runtime checks. No account creation, password change or deletion performed. |
| Settings/account/general/language | `MeView`, language picker | settings shell and picker | app settings overlay | Source, localized render tests, browser Settings bounds. Native OS permission screens intentionally use OS controls. |
| Notifications and reminder management | reminder scheduler, Me | notification/reminder components | account reminders | Consent/clock/receipt tests and web reminder tests. Actual scheduled delivery, permission recovery and cross-device sync pending. Web does not expose native push permission controls. |
| Announcement inbox/detail and clear/undo states | `AnnouncementInboxView`, inbox state | `AnnouncementInboxSheet` | announcements page/service | Source and native/web state tests. Live logged-in paging/receipt persistence pending. |
| Daily Readings and external viewer | `DailyReadingsView` | `DailyReadingsSheet/WebView` | external reading destination | Native reading scripts match exactly; fallback tested; publisher/OS content is outside pixel-parity scope. |
| About/Support/Privacy/version | `AboutView`, documents | About/document sheets | About/legal components | Source, public web language/render/bounds checks, shared native sheet runtime test. |
| Loading/empty/error/retry/dialog states | shared cards/backdrop/styles | shared cards/sheet/styles | page/component states | Palette/contrast checks, compilation and existing failure-state tests; not every network error reproduced live. |
| Admin | no native counterpart | no native counterpart | admin components | Full web build/tests and semantic stylesheet checks. Live admin mutations deliberately not exercised. |
| Launch/icon | launch storyboard/catalogs | native splash/adaptive assets | web brand assets | Native icon dimensions/opacity and exact native Home/brand byte equality. |

The legacy iOS parish source, standalone liturgical view implementations, and unused web mobile-nav component are not mounted as active product routes. The standalone liturgical calendar, its seasonal dots/borders, and legends remain retired. Saints/Novenas retain neutral outlines and teal selection/today treatment.

## Repeatable checks and lock-in

- Added `Shared appearance contract` CI workflow for native, web, token and guard changes, on pull requests and dev/UAT/main pushes. It verifies palette adapters, defined web/admin semantic styles, reader-script parity, contrast and native identity assets.
- Expanded native scanning to all Swift sources except the palette adapter and all Kotlin sources except theme declarations. Screen-specific RGB/hex literals now fail the contract check. This is an appearance guard, not proof of every UI state.
- Added exact native Home/brand artwork equality checks so one platform cannot silently change its art alone.
- Added iOS keyboard geometry checks to the existing iOS pipeline, alongside its existing reminder/consent/inbox/progress checks.
- Expanded web tests to render ten public screen families plus Support/Privacy in all three languages, exercise calendar view/search/return wiring, and prevent Rosary search from returning.
- Expanded Android instrumentation to verify busy/disabled account actions, real taps, large-text search/action bounds, shared sheet bars/buttons, and calendar long-name containment.
- Expanded iOS layout harness to include primary/secondary pill bounds, in addition to date tiles and day cards.

## Latest validation

- Shared palette: 27 adapter roles, 24 contrast pairs, 18 web/admin stylesheets and three inline style blocks; all pass. All 67 inspected native non-palette source files pass the raw-color check. Three Home illustrations and the native logo match byte-for-byte.
- iOS DEV, UAT and production-configuration simulator builds pass. These are local builds, not releases.
- iOS: 180 calendar/card/pill size measurements across 320/360/390/430/768-point proposals and three Dynamic Type settings pass; 54 civil-date/time-zone request cases pass; keyboard interaction harness passes all nine checks when run alone. An initial concurrent harness run lost foreground keyboard presentation; it was rerun in isolation and passed.
- Android: DEV build, 55 unit tests, UAT/production Kotlin compilation and four API-35 runtime tests pass. Runtime bounds include 320/360/400 dp calendar widths and 100%/160% text scale. This does not certify every Android OS version.
- Web: production build and all 79 tests pass. Workflow path isolation also passes: 12 checks/204 assertions. Browser inspection covered 92 screen/viewport combinations at 320/390/768/1440 px with no page-width overflow. The first 64 cases covered public empty/error/form states. Another 28 checked loaded DEV Saints/Novenas views and authenticated novena detail after a temporary DEV proxy resolved the preview-origin restriction. DEV API health independently returned HTTP 200.

## Live DEV account checks

The current web branch signed into the supplied DEV test account through a temporary local DEV-only proxy (no production API). The session restored after browser reload; sign-out also remained effective after reload. An initially unsaved prayer was saved as a favorite, confirmed saved after reload, and removed again. A nine-day St Ambrose novena completed through all nine rendered actions, displayed completion, and restarted at day one with zero checked days.

The production iOS API client independently signed in and decoded the same account profile, favorites, reminders, and active day-one novena with no completed days. Android's production SessionRepository independently checked the same restarted record (instrumentation status code 0: pass). Its reminder fixture selected an unused prayer, saved and read back 12:34, deleted only that fixture, and confirmed the original reminder set was unchanged. The account’s existing reminders were never overwritten. An earlier optional run skipped the write check because the first prayer already had a reminder; this was treated as a skip, not a pass. The corrected fixture selected an unused prayer and passed.

Credentials are not included in the repository, screenshots or report. Temporary credential fixtures were removed after the checks. The temporary novena cycle was stopped and its absence confirmed after reload; the added favorite was removed. The integration checks are opt-in and must not run against production or a real user's non-disposable progress.

## Remaining gate before claiming ALL behavior is verified

Actual reminder delivery, native permission recovery, all native navigation/form/detail screens rendered end-to-end, live inbox clear/undo/logout/account-isolation behavior, and a full phone/tablet visual comparison remain unverified by this pass. Destructive account/reset actions were not performed; their test-double/validation coverage is not represented as a live destructive test.

A screenshot comparison of every native destination on a phone and tablet is still needed for a full visual sign-off. No claim is made that every screen on every physical device is identical. Platform-owned pickers, keyboards, permission dialogs, share sheets and the desktop Home composition intentionally differ.

See [the liturgical removal report](liturgical-and-layout-report-2026-11-28.md) for the calendar defects, evidence and removal decision.

Browser evidence: [loaded DEV Saints month view](calendar-2026-11-28/web-live-saints-month.png).

## Follow-up: saint date badge and calendar swipes

- iOS saint detail keeps the localized numeric feast-date badge and removes the second spelled-out `feastLabel` badge. Android detail now uses the API’s canonical feast month/day for a single localized badge; it does not assume every saint being viewed has today’s feast date.
- The iOS gesture had been narrowed from the calendar container in main to only its inner content. Restored it to the complete calendar container, including viewport-height empty space, while retaining simultaneous recognition for vertical scrolling and taps.
- Android’s detector was enabled only for Day mode and only around inner content. It now covers the calendar surface in Day, Week and Month modes. Stable pointer handling reads updated callbacks rather than restarting when lambdas change. Both platforms use a 48-point/dp horizontal threshold.
- Left/right swipes reuse the existing arrow callbacks: one day, one week or one month according to the selected mode. Date rollover remains in the existing date navigation code.
- Real Android input regression passed: both swipe directions in all three modes across the December/January boundary, no accidental day tap, a working tap, and vertical scrolling without date advancement. Together with the shared-sheet checks, four runtime tests passed. iOS’s ten directional/vertical/threshold policy checks and native builds passed; actual finger input on iOS is not represented as automated test coverage.

## Follow-up: native left-edge Back and real iOS input

The mobile interaction contract is:

- A rightward swipe starting at the left edge goes back through one active screen or dialog, following the same action as its Back control. It does not jump to Home or dismiss both a child and parent.
- With a docked software keyboard open, the first Back gesture dismisses the keyboard while keeping the form. A subsequent gesture returns one screen.
- Horizontal calendar swipes away from the edge use the existing date-arrow actions in Day, Week and Month. Vertical scrolling does not change the date; ordinary taps still open Search.
- Android uses the OS Back dispatcher and opts into its gesture callback. iOS uses one native edge recognizer per window and chooses the deepest visible enabled route. OS-owned permission/share/picker gestures remain platform-owned.

Changes: added missing iOS edge-back coverage on account steps, Settings sections, announcements, documents, language/date pickers and readings. Saint, prayer and novena detail now call either their provided close action or the native dismiss action, never both. Busy account forms retain ownership of Back on Android. iOS captures keyboard visibility when the swipe begins, preventing interactive keyboard dismissal from also navigating out of the form.

Real iOS testing uncovered a separate calendar touch conflict: a horizontal drag could both advance the date and activate the Search button underneath. The calendar now uses a directional native pan that cancels button touches after horizontal recognition; vertical gestures stay with scrolling. This supersedes the earlier SwiftUI simultaneous-drag implementation described above.

Repeatable iOS input suite: `apps/ios/Scripts/GestureUITests.swift`, prepared with `apps/ios/Scripts/prepare-gesture-ui-tests.py`. The generator creates an isolated simulator bundle and seeds only that QA app's announcement opt-out. It does not use the real app's account or change production consent. Android regression: `BackNavigationTest`, `CalendarGestureTest`, `SheetAppearanceTest`.

Validation for this follow-up: the isolated iPhone 18 Pro / iOS 27.2 XCTest suite passed both real-input tests (86 seconds). It exercised keyboard-first Back, account-step Back, General/Support/Privacy nested Back, both swipe directions in Saints/Novenas Day/Week/Month compared with arrow results, vertical scrolling without date changes, and Search tap/edge return. Android API 35 passed all five Back/calendar/sheet runtime tests, 55 unit tests, DEV builds and UAT/production Kotlin compilation. Nine edge policy, ten calendar policy and eight keyboard geometry cases passed. The iOS pipeline now runs the native gesture suite for app-level iOS changes, in addition to its policy checks. This is simulator evidence for the listed routes, not certification of every physical device or every OS-owned gesture.

Final configuration checks: DEV XCTest build and UAT/production-scheme simulator builds pass with the final shared gesture sources. An initial production build used a nonexistent `Debug-Prod` configuration and failed copying package bundles; rerunning the actual production `Debug` configuration passed. Shared appearance/artwork guards and whitespace checks also pass.
