# Learn Your Faith: release and validation

**Current sign-off:** steps 1–4 are complete for the DEV starter release, using the user-approved simulated UTC rollover check. Step 5 UAT is complete on the same branch within the named simulator/emulator/live-DEV matrix; step 6 remains on hold. See [step 5 sign-off](qa/uat-step5-2026-11-30.json). The steps 1–4 evidence is in [the completion record](qa/dev-verification-2026-11-29.json) and [the UTC simulation record](qa/dev-utc-rollover-simulation-2026-11-29.json). Earlier sections retain their historical validation scope.

## Delivered on the carousel branch

English onboarding offers Children & family, Exploring Catholicism, and Growing in my faith. Each path supports ordered units, reading, sourced exercises, repeat lessons, flashcards, scheduled review and curated daily challenges. The starting-level recommendation is a self-assessment, not a diagnostic placement test. Users can change their path without deleting saved progress.

Native iOS and Android screens use the existing account, sage palette and navigation. Web uses the existing Home overlay. Admin includes draft editing, source references, explicit review/publish, immutable revisions, retirement, daily scheduling and audited future withdrawal. Existing admin authentication and MFA protections apply.

This is the foundation for a learning library, not a completed year-long course. Three starter lessons and fifteen exercises are seeded as **drafts**. No lesson is automatically published. English is the only learning-content language in this release. No separate child account, public leaderboard, hearts, paid lives, XP economy or streak rewards are introduced.

## API contract

- Registered users only: `GET /content/learn/library`, `/lessons/{id}`, `/cards`, `/daily`; all require the existing verified account JWT.
- Signed in: `GET /me/learn/library`, `GET/PUT /me/learn/profile`, `POST /me/learn/runs`, `GET /me/learn/runs/{id}`, `POST /me/learn/runs/{id}/answers/{questionId}`, `GET/POST /me/learn/review`.
- Existing secured admin: `/admin-api/learning/lessons`, lesson save/publish/retire, and `/admin-api/learning/daily` with future withdrawal.

Audience is `family`, `explore` or `deepen`. Content pagination uses bounded keyset cursors. Starts and reviews carry UUID retry keys; answers are first-write-wins. The server owns score, completion, UTC daily boundaries and review dates. Shared examples in `contracts/learning/v1/examples.json` are checked against Java, Swift and Kotlin models. They are test fixtures, not a public content bundle.

## Initial module validation completed locally (2026-11-29)

| Area | Evidence |
| --- | --- |
| API | Full Maven package: 132 tests, zero failures/errors, one skipped; 17 learning tests including real PostgreSQL transactions and HTTP security/contract checks |
| Web | 91 tests passing, including admin conflicts, account switching, retry identity, and actual Home card wiring; production build |
| Android | 56 unit tests; eight emulator UI tests including learning, Back, calendar gestures and sheet appearance; DEV build and UAT/production compilation |
| iOS | DEV, UAT and production simulator builds; iPhone SE (iOS 18.2) and iPhone 18 Pro (iOS 27.2) UI tests traversing all three paths, reading, flashcard reveal and left-edge Back; sixteen shared fixtures decoded using production models |
| Responsive web | Reader and revealed flashcard inspected; document width stayed within 320, 390, 768 and 1440 pixel viewports |
| Workflow isolation | 13 tests, 212 assertions; contract changes select validation without push deployments |
| Appearance | Shared color contract and contrast checks |

Native UI tests use isolated fixtures and test hosts. Backend tests use disposable local PostgreSQL. These checks do not certify every physical phone, a real production load profile, or successful store deployment. Existing production accounts were not changed to generate test progress.

## Safe rollout

1. Apply API migrations V28 and V29 first. They add tables and draft content without changing prayer/calendar records.
2. Check authenticated account isolation and database performance in DEV with the deployed API. Old APIs display an unavailable/retry state in the new clients.
3. Have a qualified content reviewer verify each lesson, explanation, audience suitability and source. Publish through admin only after review. Confirm daily coverage per audience; unpublished dates remain unavailable rather than recycling invented content.
4. Release web and mobile clients after the API is healthy. Verify real sign-in, resume, cross-device progress and scheduled daily reset in DEV/UAT before production promotion.
5. Expand the reviewed curriculum through admin. Keep operational backups, existing authentication protections and normal release monitoring in place. Retiring content blocks new starts while preserving saved runs; corrections use a new immutable revision.

Publication is an editorial action. Shipping the code does not constitute content approval. A year's worth of unique daily challenges needs a substantial separately reviewed question bank; the current starter drafts are not represented as that bank.

## Visual evidence

- [iOS onboarding](qa/ios-onboarding.png)
- [Web phone flashcard](qa/web-phone-flashcard.png)

Screenshots show isolated test content, not approved published content.

## Navigation regression found during extended QA

The compact iOS 18.2 regression run exposed a settings/privacy navigation render loop: the main thread repeatedly rebuilt SwiftUI navigation views, making the app unresponsive to automation. Destination builders captured the parent view containing the dismissal environment. Settings now pops through its parent-owned presentation binding, and destination closures capture only their dependencies. The same forms/settings/privacy one-level Back test then passed in 28 seconds. No screen, gesture threshold or account data was removed to make the test pass. This also addresses an older-OS issue outside the learning screens.

The learning UI test explicitly brings a whole target into view before tapping it; a partially visible Home card can otherwise have its center obscured by bottom navigation. CI now retains simulator test results and screenshots for diagnosis rather than losing failure evidence.


## Illustrated member-only update (2026-11-29)

Learning is now included in the looping Home carousel and an illustrated feature below Patronage/Intentions on iOS, Android and web. Four original paintings support the hero and three paths. The experience includes illustrated onboarding, lesson journeys, paragraph-sized reading, animated feedback and revealable cards. Reduced motion is respected. No published content or completion history was fabricated.

Every learning content/progress route now requires sign-in. The existing account flow returns users to learning after authentication. New reading progress is server-validated and monotonic. Admin has a read-only progress dashboard, bounded account search and cursor pagination for attempts, individual saved answers, reading records and spaced-review schedules. Individual account inspection is audited. See `learning-contract.md` for metric definitions and `artwork.json` for original prompts and matching asset hashes.

Deployment order: apply API migrations **V30 and V31** before deploying these clients. No new database extension is required. Admin account search uses indexed name/email prefixes. Older guest learning requests will be rejected by design; normal public prayer/calendar access is unchanged. Draft content still needs explicit editorial review and publication in admin.

Latest local checks:

- API: 133 tests, no failures/errors, one existing skipped test; PostgreSQL migrations, authenticated HTTP boundaries, cross-account isolation, unique completions versus attempts, reading page bounds/monotonicity and escaped indexed account searches.
- Web: production build and 97 passing tests. Includes guest gating, authenticated reading writes, retry identities, account changes, protected admin reports, carousel looping and vertical/horizontal gesture discrimination. Existing bundle-size and qrcode warnings remain; no budget was loosened.
- Android: 56 unit tests and eight emulator interaction tests pass on Android 15, including learning and existing calendar/Back/sheet regressions.
- iOS: the full three-path reading/flashcard/edge-Back journey passes on iPhone 18 Pro (iOS 27.2). The same journey, including the normal fixture sign-in flow, also passes on iPhone SE (3rd generation, iOS 18.2).
- Browser visual check of actual components with isolated shared fixtures at 320, 390, 768 and 1440 CSS pixels: no horizontal overflow; original artwork loaded, reading controls remained contained, path cards stacked on phones and used columns on desktop. Fixture previews are not a claim that draft lessons are publicly published.
- Shared palette, native identity assets, byte-identical learning artwork and 13 workflow-targeting checks (212 assertions) pass. CI now enforces learning artwork parity, and the isolated iOS learning test app is ad-hoc signed so normal Keychain login can be exercised.

These checks cover the named simulators/emulator and responsive widths, not every physical device or OS version.


## Recovery and initial DEV curriculum follow-up (2026-11-29)

Branch: `codex/learning-recovery-and-dev-readiness`, based on DEV `33667e5d`.

- Web now invalidates abandoned activities and discards their pending writes. Late responses cannot reopen practice after Back or leak a prior deck's retry into another activity.
- All three clients retain the failed operation for retry. Next-card pagination has independent pending state so a saved review is never resubmitted just to reload the following page. Answer retry retains the original selection.
- Migration V32 records request-to-run aliases when a start resumes another device's run. Replaying the same request still returns that run after it completes; ownership, payload checks and account-deletion cascades remain enforced.
- Migration V33 adds three further lessons as drafts. Together with V29 there are two lessons and ten exercises per path. Neither migration publishes content.
- All clients explicitly show the daily 00:00 UTC reset when a challenge is available.

`content/learning/initial-curriculum.en.json` is the six-lesson, thirty-exercise publication bundle. `initial-curriculum-review.json` records exact content hashes, source checks and the limits of that review. Codex checked the official Vatican Catechism/Compendium references, questions, correct options, explanations and audience wording. This is source verification, not an ecclesiastical imprimatur or a claim of a separate human theological review. The existing Sanctuary owner is responsible for publication and for designating a qualified ongoing reviewer before curriculum expansion. Family lessons remain parent-guided and collect no child identities.

The initial seven-day schedule deliberately reuses ten reviewed exercises per audience. It contains 21 five-question sets across the three paths, not 105 distinct exercises or a year-long curriculum. `scripts/learning/publish-dev.py --start YYYY-MM-DD` produces a reviewable plan without writes. `--apply --reason '...'` requires an existing normal MFA-authenticated owner session via `SANCTUARY_ADMIN_TOKEN`; it never manufactures sessions, weakens MFA or writes to production. It rejects source-hash drift, mismatched existing content and conflicting immutable daily sets. Prefer the normal admin UI when the owner is already signed in there.

`scripts/learning/verify-dev.py --create-test-accounts --output /tmp/learning-dev-check.json` checks real DEV password sign-in, account isolation and durable learning using two disposable members. Cognito messages are suppressed. Only the created fixtures are removed, using normal account deletion, and cleanup status is recorded. When no published content exists, the report marks dependent checks blocked rather than inventing results. No credentials or tokens are written to the report.

Local verification: 136 API tests with zero failures/errors and one existing skip, including V32/V33 PostgreSQL migrations and exact draft-content parity; 101 web tests and production build; 61 Android unit tests and DEV APK build; iOS DEV simulator build and the production LearningStore recovery harness; five publication-tool tests; 14 workflow-isolation tests/218 assertions; shared palette, contrast and learning-artwork checks. New regressions cover abandoned activity responses, failed reviews, next-page recovery without duplicate writes, answer identity, account switching and durable resumed-start request aliases. Full UAT device journeys (step 5) have not been started.


### DEV completion evidence for steps 1–4

The API and web from commit `fd14f45831c967516de9416099de1fdc5630963a` were deployed to DEV from this feature branch without merging DEV/main or changing production. Both workflows succeeded: [API rollout](https://github.com/pa-mi-su/sanctuary-platform/actions/runs/46340472925), [web rollout](https://github.com/pa-mi-su/sanctuary-platform/actions/runs/46340926894). DEV has successful migrations V28–V33 and a healthy API.

All six lessons were explicitly reviewed and published through the owner's existing normal MFA session in Firefox. Each audit reason accurately records Codex source verification at the owner's request. All 21 daily sets were curated and published through the same UI for **2026-11-30 through 2026-12-06 inclusive, UTC**, with five questions per path/day. A separate read-only database check verified every lesson body, every ordered question, every selected daily question ID and all 27 owner publication audit records against the checked bundle and seven-day plan. Editorial publication responsibility remains with the Sanctuary owner; appoint a qualified continuing curriculum reviewer before expansion.

Two disposable DEV members signed in through the real password API. Independent sign-ins verified profile persistence/isolation, monotonic reading, server grading/completion, first-answer-wins, request-to-run identity after completion, review-event idempotency, cross-account run denial, ordinary-member denial of admin reports, and one daily run per account/path/date. The owner admin UI showed the expected three unique completed lessons, three completed attempts, 15 saved answers (eight correct), three reading records, 15 saved cards and three review events; individual saved prompts, choices and explanations were inspected. Individual inspection was audited. Both disposable accounts were then removed through normal account deletion; cleanup passed. Existing members' progress was not used as a fixture.

This establishes live DEV server/session behavior. The full UAT/physical-device journeys remain **step 5**, which has not been started. No production promotion or mobile store release was performed. Existing web budget/CommonJS warnings remain.

Evidence: [machine-readable verification](qa/dev-verification-2026-11-29.json), [actual DEV admin publication screenshot](qa/dev-publication-2026-11-29.png). The screenshot contains the published lessons and the real seven-day schedule, not synthetic content presented as published.

Future recheck commands:

```bash
python3 scripts/learning/verify-dev-publication.py --start 2026-11-30 --output /tmp/learning-publication-check.json
python3 scripts/learning/verify-dev.py --create-test-accounts --output /tmp/learning-member-check.json
```

The second command checks the current UTC day's challenge, so it will correctly report missing daily coverage after December 6 unless further reviewed sets are scheduled. It creates and removes only its own ordinary-member DEV fixtures, with messages suppressed. `--hold-for-admin` optionally pauses fixture cleanup for normal owner-admin inspection; press Enter afterward to complete cleanup.


### Step 3 follow-up: real browser verification and actual midnight observation

The earlier completion flag was broader than the evidence: API password sessions did not exercise the browser's cookie path matching, and controlled-clock tests did not constitute an observed real UTC midnight. The browser journey and rollover behavior required separate evidence. The user subsequently approved simulated UTC rollover for the final check; see the completion sign-off below.

The Firefox journey exposed a real additional defect. `sanctuary_id` was issued only at `/me`, so the browser could save a profile but could not authenticate `/content/learn/**`. The existing refresh interceptor could not repair that path mismatch. The cookie service now issues the identity cookie separately at `/me` and `/content/learn`, and clears both at logout; Secure, HttpOnly and SameSite settings remain in force. Public prayers/calendar and admin routes do not receive the member identity cookie. Three regression tests use real cookie-jar path selection; the learning-content case failed before the fix. The full API package passes 139 tests, with zero failures/errors and one existing skip.

The fix was deployed only to DEV from API commit `27fe111c89850cf5724fd53d461885d86c8b6bf1`: [successful rollout](https://github.com/pa-mi-su/sanctuary-platform/actions/runs/46342956332). The actual Firefox flow then passed: guest learning prompt, normal account login, automatic return to the loaded family library with both lessons and the daily challenge, and opening a real lesson. An existing pre-fix browser session also recovered through normal refresh. A separate standard cookie jar verified login, private content/progress access without bearer headers, removal of all session-cookie paths on logout, and subsequent guest denial. The disposable member was deleted through normal account deletion, its old token was rejected, temporary credentials were removed, and only the created test tab was closed. The owner's admin session remained intact.

Evidence: [browser/cookie check record](qa/dev-browser-step3-2026-11-29.json), [actual returned library screenshot](qa/dev-browser-learning-return-2026-11-29.png).

The real UTC rollover observer was started for 2026-12-01 00:00 UTC, then **cancelled at the user's request** before any midnight fixture was created or any future DEV start workflow was dispatched. No observer is running and no delayed DEV action remains scheduled. The manual-only observer utility remains available in the repository, but it is not the verification used for this sign-off. See [the cancellation record](qa/real-midnight-observer-cancellation-2026-11-29.json).

The observer's output at `/private/tmp/sanctuary-learning-real-midnight.json` records cancellation, not a real-midnight pass. The simulated verification below replaces that waiting requirement by explicit user instruction.


### Final sign-off through step 4: simulated UTC rollover verified

The user explicitly requested simulation instead of waiting for real midnight. `LearningUtcRolloverHttpIntegrationTest` uses a mutable clock only in its isolated Spring test context and the real learning controllers, security filters, transaction proxies and PostgreSQL persistence. It adds no clock override endpoint or flag to the deployed API. Neither the DEV nor production clock was changed, and no production deployment was needed for this test-only follow-up.

Three parameterized scenarios advance from 23:59:59 UTC to exactly midnight, then one second after: November 30 to December 1, December 31 to January 1, and February 28 to February 29 in leap year 2028. Each scenario exercises **family, explore and deepen**, for nine path journeys. The test clock advertises the Los Angeles zone, so the assertions also establish that the daily boundary follows UTC even while the local civil date is still the previous day.

All nine journeys verify the exact curated next-day question order and next reset timestamp; HTTP 409 for new answers to an expired run; first-answer-wins and saved scores after expiry; readable immutable old snapshots; stable resumed-start request aliases; idempotent review stage/due dates; monotonic reading progress; distinct new-day runs shared across two sessions; full five-answer grading and durable completion; old-run preservation after new-day completion; and isolation from another account. The learning profiles also remain unchanged across the boundary.

The full Maven package now passes **142 tests, zero failures/errors, one existing skip**. All three HTTP rollover scenarios passed with no skips. Cleanup queries confirmed zero remaining rollover test users, lessons, daily sets or audit rows. The real browser sign-in/return and cookie-only checks remain passed in DEV, and a fresh readback reconfirmed all six published lessons, 30 exercises, 21 daily sets, migrations V28–V33 and 27 owner publication audits.

**Steps 1–4 are complete under the revised verification scope. Step 5 has not started.** Physical-device/UAT journeys, broader curriculum growth and production promotion remain outside this sign-off. The existing content-review limits still apply: source verification by Codex is recorded honestly, with publication responsibility assigned to the Sanctuary owner; no separate human theological approval is claimed.

Evidence: [final completion record](qa/dev-verification-2026-11-29.json), [simulated rollover details](qa/dev-utc-rollover-simulation-2026-11-29.json), [live browser verification](qa/dev-browser-step3-2026-11-29.json).


## Step 5 UAT · 2026-11-30 UTC

Branch: `codex/learning-recovery-and-dev-readiness`. This acceptance run uses live DEV for real authentication/content/progress and isolated native fixture transports for controlled failures. UAT-flavor builds point at the production API by configuration, so those variants are compiled without being launched. No production requests, promotions, merges or store submissions are part of this run. All final device checks below passed. Step 6 has not started.

### Bugs found and fixed

1. **Android learning content authentication:** `AuthHeaderInterceptor` attached the member token only to `/me/**`. A real DEV learner could load saved progress but received 401 for lesson details/cards/daily content, including after refresh. The interceptor now authenticates exactly `/content/learn` and its descendants as well. Real HTTP regression tests check protected routes, public/auth routes, look-alike paths and missing-token behavior. The real native repository subsequently passed against all three web-completed paths.
2. **iOS password reveal focus:** replacing a secure field with its revealed field could let a delayed blur remove focus and dismiss the keyboard. Reveal now releases the old field and restores focus after its replacement mounts, with cancellation/pending-field guards. A nine-assertion keyboard geometry harness and repeated reveal/hide/edit journeys in the actual account form verify the behavior.
3. **iOS tablet learning card hit areas:** clipped, scaled artwork could enlarge a path card’s accessibility/tap bounds over adjacent content on iPad. Decorative artwork now ignores hits and accessibility, and the card uses its rendered rounded rectangle as its hit shape. The previously failing iPad family selection and both complete tablet learning journeys now pass.

### Acceptance coverage

- **Web:** 101 tests across 14 files, production build, and normal Firefox sign-in against published DEV content. All three audiences completed a five-question lesson and a five-question daily challenge, displayed server scores, revealed/reviewed cards, and returned to the library. Reload preserved the selected path, completed practice and completed daily score. Logout restored the guest gate. Responsive visual/control checks used actual 320, 390, 768 and 1440 CSS-pixel widths. The owner admin session remained intact in its original tab.
- **Android:** 63 unit tests, DEV/test APK builds and UAT compilation. Ten learning/navigation/calendar/sheet interaction tests pass at normal density and at 320dp with 150% text. Five learning UI cases cover the account gate, server feedback/Back, uncertain review identity, saved-review page recovery and all five practice and daily questions for all three audiences, including the rendered daily entry button. Four session-outage/rejection tests and two reminder-mutation tests pass with the required local HTTP fixture. Native alarm checks cover denied/granted access, queued-occurrence preservation, stale/duplicate/foreign-account broadcasts, clock/boot/update reconstruction, and actual prayer/novena delivery during forced idle. Notification-channel Settings recovery passes.
- **Native/live DEV interoperability:** both production API clients used the same disposable learner whose progress was written through Firefox. Each read completed lessons, resumed all three completed five-answer daily runs, decoded lesson/daily/card content, and saved native card reviews. A separate live DEV run verifies isolation, monotonic reading, grading, completion, independent-session resume and start/answer/review idempotency for every audience. All three disposable DEV learners were deleted; restricted browser/native credential files were removed.
- **iOS regression checks:** compact iPhone SE (iOS 18.2), modern iPhone 18 Pro (iOS 27.2) and iPad Pro 11-inch M4 (iOS 18.2) are the target simulator matrix. Learning fixtures drive the real store, DTO decoder, sign-in UI, reading, practice, daily, flashcards and native Back. Controlled failures verify a saved answer with a lost acknowledgement, resumption at question two, repeat practice, page retry without a duplicate review, and retired-library empty states. Both learning UI tests pass on every named device (six passed tests total, zero failures or skips). The password regression passes separately on both iOS versions. Separate real-app Back/settings/legal/calendar gesture journeys pass. The production calendar layout harness passes 180 size/type cases; date transport passes 54 civil-date/time-zone cases; the learning recovery harness passes.
- **Shared/CI:** artwork matches across all clients. Workflow isolation passes 14 tests/218 assertions. Simulator UI runs use ad-hoc signing so normal Keychain behavior is exercised.

### Test setup corrections and limits

Initial failures were retained and diagnosed: unsigned simulator login lacked Keychain entitlement; reminder outage tests were initially pointed at DEV instead of their required local fixture; mutation/alarm tests require explicit emulator permissions; iOS 27 presents password saving as a sheet; a large-font screenshot assertion originally sampled label glyphs instead of button background; and a compact-phone input had to be scrolled clear of bottom navigation before XCTest tapped it. These are corrected test setup/assertions, distinct from the three product fixes above.

The available Android device is the dedicated API 35 emulator. No physical iOS or Android devices are attached. This record certifies the named simulator/emulator and live DEV matrix; it does not claim physical-device push delivery, store signing/upload, or production readiness beyond that matrix. Existing web bundle/style budget and qrcode CommonJS warnings remain, and no budget was increased. The API and UTC rollover implementation were unchanged in step 5; their steps 1–4 results remain the applicable server evidence.

Screenshots: [iPad path selection after the fix](qa/uat-ipad-path-selection.png), [320px saved completion](qa/uat-web-320-completion.png), [390px revealed card](qa/uat-web-390-card.png), [768px library](qa/uat-web-768-library.png), [1440px saved daily result](qa/uat-web-1440-results.png). Live server results: [DEV acceptance](qa/uat-live-dev-2026-11-30.json).

**Step 5 sign-off:** complete within the recorded test matrix. Three product bugs were fixed and all required checks passed. The final evidence is [the aggregate UAT record](qa/uat-step5-2026-11-30.json), with individual [iPhone SE](qa/uat-ios-se-2026-11-30.json), [modern iPhone](qa/uat-ios-modern-2026-11-30.json), [iPad](qa/uat-ios-tablet-2026-11-30.json), [Android](qa/uat-android-2026-11-30.json), and [web](qa/uat-web-2026-11-30.json) records. **Step 6 remains on hold.**
