# Calendar, legend, and layout report — November 28, 2026

## Decision: retire the liturgical calendar and season indicators

The standalone liturgical calendar, season-colored borders/dots, and seasonal legends are removed from the user interface on iOS, Android, and web. Saints and Novenas still have their normal day/week/month date calendars, names, details, search, date selection, and reminders. Daily Readings remains available directly. Date tiles retain neutral outlines and a teal indication for today/selection.

This follows the request to remove the calendar and legend if its complete correctness could not be established. The existing engine is not an authoritative, jurisdiction-aware liturgical calendar: transferred feasts and regional observance rules need a verified source before the feature can return. The changes do not claim universal calendar accuracy.

## What the audit found

1. **Today was visually confused with Christmas.** The gold today outline and the Christmas legend marker were both gold. For the date in the screenshots, November 28, 2026, the live DEV API actually returned `ORDINARY`, not Christmas. The live November 27–January 15 range changed to Advent on November 29, Christmas on December 25, and Ordinary Time on January 11. These boundaries agree with the [USCCB 2026 calendar](https://www.usccb.org/resources/2026cal.pdf) and [2027 calendar](https://www.usccb.org/resources/2027cal.pdf).
2. **The legend was a color key, but its columns could be read as a sequence.** In the iOS screenshot, Advent and Easter occupied the first column. That arrangement did not prove the API put Easter after Advent, but it was misleading. The key is now removed rather than rearranged into another potentially confusing layout.
3. **A real backend season bug existed.** A transferred Annunciation was hard-coded to Lent even when celebrated during Easter. The public day result now obtains its season from the date resolver, independently of the observance/rank. Added regressions cover April 8, 2024 and April 5, 2027 and compare public-day seasons with the resolver for every date from 2020 through 2040. This fixes that defect; it does not certify the broader regional observance engine.
4. **iOS could request a different civil date.** The UI selected a local Gregorian date, but the API serialized that selection in UTC. In eastern time zones this could request the previous day. Query formatting now uses the calendar time zone and refreshes it for a long-lived client. Actual request/response checks cover six zones, DST dates, Advent/Christmas, and year boundaries.
5. **Missing or stale data could be painted as a season.** Native lookups fell back to Ordinary Time or the selected day's color. The season fetches and paints have been removed from the active Saints/Novenas calendars; an absent response no longer invents a seasonal indicator.
6. **A fallback could reopen the retired web calendar.** Daily Readings now falls back directly to the USCCB date URL. The web calendar component is no longer mounted, and an old Liturgical selection on Android is redirected to Home.

## Other requested fixes

| Reported issue | Change |
| --- | --- |
| Android gray status bar on About, Support, Privacy and related pages | Shared full-screen dialogs paint the sage canvas behind system insets, use transparent system bars, disable contrast scrims/dimming, and apply light-surface system-bar styling to both the dialog and its activity, restoring the previous activity appearance on dismissal. Content retains status/navigation/keyboard padding. |
| Android oval button outlines outside the fill | Removed separate background/border/shadow layers around the shared primary/secondary sheet buttons. Material Button now owns one fill, one outline, and one capsule shape. |
| iOS/Android legend constraints | The unreliable legend is removed on both platforms, along with web. No fixed-width legend remains to wrap into misleading columns or overflow. |
| Saint/novena names touching or escaping tiles | Android tiles have inner padding, bounded two-line labels and font-aware reserved text space. iOS labels reserve two lines and grow with Dynamic Type instead of relying on a fixed height. Day cards constrain long names to three lines. Web labels wrap/ellipsize within their grid cells; long words cannot widen the page. Full names remain available in details/accessibility. |

## Verification and its limits

- iOS native development simulator build passed.
- Android development build and 55 unit tests passed.
- Web production build and 75 tests passed, including retired-calendar navigation and legend absence.
- API suite: 60 tests passed; 55 database/integration cases were skipped by their environment conditions. The ten calendar service tests passed, including the 2020–2040 consistency sweep. Skipped cases are not claimed as tested.
- iOS civil-date request harness: 54 date/time-zone combinations passed for day and range requests, including UTC+14 and DST boundaries.
- iOS production-cell layout harness: 90 measurements passed across widths 320, 360, 390, 430 and 768 points, normal/large/accessibility text sizes, multilingual names and unbroken names. It compiles the current production cell/card implementations into an isolated simulator app.
- Android API 35 runtime tests: system-bar configuration, capsule fill/corner pixels, primary/secondary taps, and long-name bounds passed. Name cases covered 320/360/400 dp widths at 100% and 160% font scale. The API 37 run was blocked by an Espresso/InputManager compatibility error and is not counted as a pass.
- Browser QA with explicitly synthetic names: Saints and Novenas in day/week/month at 320, 390, 768 and 1440 px — 24 cases, no label escaping its card, no page-width overflow, and no legends rendered. Temporary local fixtures/proxy settings were not committed; normal API configuration was restored.
- Shared color contract, contrast checks, native theme checks, and diff checks passed.

These checks establish the listed behavior and bounds. They are not a claim that every physical handset, OS build, jurisdictional calendar, or authenticated multi-device workflow has been tested. No production deployment or store release was performed.

## QA artifacts

The images below are isolated test fixtures using the production components, not live account data.

- [Android sheet/system-bar and capsule fixture](calendar-2026-11-28/android-sheet-qa.png)
- [Android long-name fixture at enlarged text](calendar-2026-11-28/android-calendar-names-qa.png)

Repeatable checks: `scripts/verify-ios-calendar-query-dates.sh`, `scripts/verify-ios-calendar-layout.sh <booted-simulator-UDID>`, and Android instrumentation class `app.sanctuary.android.SheetAppearanceTest`.
